#!/usr/bin/env python3
"""Narrow patch for the isolated Godot companion. No game code/assets copied."""
import pathlib, re, sys, subprocess, shutil
root=pathlib.Path(sys.argv[1]); notices=pathlib.Path(sys.argv[2])
assert subprocess.check_output(["git","rev-parse","HEAD"],cwd=root,text=True).strip()=="35e80b3a8822a9df9be390814b62f44c0a9c69e8"
p=root/"platform/android/os_android.cpp"; h=root/"platform/android/os_android.h"
s=p.read_text()
def body(name, contents):
    global s
    pat=r"((?:Error|String|Dictionary) OS_Android::"+name+r"\([^\n]*\)(?: const)? \{)\n.*?\n\}"
    s,n=re.subn(pat,lambda m:m.group(1)+"\n"+contents+"\n}",s,flags=re.S)
    assert n==1,name
body("get_executable_path", """\t// Cache a path hint supplied by the signed local host. No PC executable is run.
\tstatic const String hint = []() {
\t\tconst char *value = getenv("YURI_GODOT_EXECUTABLE_HINT");
\t\treturn value ? String::utf8(value) : String();
\t}();
\treturn hint.is_empty() ? OS::get_executable_path() : hint;""")
needle="String OS_Android::get_user_data_dir(const String &p_user_dir) const {"
assert s.count(needle)==1
s=s.replace(needle,needle+"""
\tstatic const String yuri_dir = []() {
\t\tconst char *value = getenv("YURI_GODOT_USER_DIR");
\t\treturn value ? String::utf8(value) : String();
\t}();
\tif (!yuri_dir.is_empty()) {
\t\treturn yuri_dir;
\t}
""")
for name in ("execute","create_process","create_instance","shell_open"):
    body(name,"\t// The local-only Yuri runtime does not launch child processes or external intents.\n\treturn ERR_UNAVAILABLE;")
needle="Error OS_Android::create_process("
assert s.count(needle)==1
s=s.replace(needle,"Dictionary OS_Android::execute_with_pipe(const String &p_path, const List<String> &p_arguments, bool p_blocking) {\n\treturn Dictionary();\n}\n\n"+needle)
p.write_text(s)
s=h.read_text()
needle="\tvirtual Error create_process("
assert s.count(needle)==1
h.write_text(s.replace(needle,"\tvirtual Dictionary execute_with_pipe(const String &p_path, const List<String> &p_arguments, bool p_blocking) override;\n"+needle))
# Some Android windows have not received root insets when the runtime queries
# the display during setup. Upstream 4.6.3 null-checks the view but not its insets.
p=root/"platform/android/java/lib/src/main/java/org/godotengine/godot/GodotIO.java"
s=p.read_text()
needle="\t\tDisplayCutout cutout = topView.getRootWindowInsets().getDisplayCutout();"
assert s.count(needle)==1
s=s.replace(needle,"\t\tWindowInsets rootInsets = topView.getRootWindowInsets();\n\t\tif (rootInsets == null) {\n\t\t\treturn new int[0];\n\t\t}\n\t\tDisplayCutout cutout = rootInsets.getDisplayCutout();")
p.write_text(s)
# Android FileChannel reads may be partial; the upstream PCK wrapper ignores the
# return count and advances as if all bytes were read. Preserve actual bytes/EOF.
# The helper is also compiled against forced partial-read fixtures in CI.
helper_dir=pathlib.Path(__file__).resolve().parent/"godot"
for name in ("yuri_read_full.h","yuri_pack_diagnostics.h"):
    shutil.copyfile(helper_dir/name,root/"platform/android"/name)

def patch_exact(path, changes, include_diag=False, include_full=False):
    f=root/path
    content=f.read_text()
    if include_diag or include_full:
        pos=content.index("#include")
        headers=""
        if include_diag: headers+='#include "platform/android/yuri_pack_diagnostics.h"\n'
        if include_full: headers+='#include "platform/android/yuri_read_full.h"\n'
        content=content[:pos]+headers+content[pos:]
    for old,new in changes:
        assert content.count(old)==1,(str(path),old[:100])
        content=content.replace(old,new)
    f.write_text(content)

patch_exact("core/io/file_access_pack.cpp",[
    ("""			return OK;
		}
	}

	return ERR_FILE_UNRECOGNIZED;
}

void PackedData::add_path""","""			YuriPackDiagnostics::pack("PACK_MOUNT", p_path, true, files.size());
			return OK;
		}
	}

	YuriPackDiagnostics::pack("PACK_MOUNT", p_path, false, files.size());
	return ERR_FILE_UNRECOGNIZED;
}

void PackedData::add_path"""),
    ("""	int64_t to_read = p_length;
	if (to_read + pos > pf.size) {
		eof = true;
		to_read = (int64_t)pf.size - (int64_t)pos;
	}

	pos += to_read;

	if (to_read <= 0) {
		return 0;
	}
	f->get_buffer(p_dst, to_read);

	return to_read;""","""	if (pos > pf.size) {
		eof = true;
		return 0;
	}
	const uint64_t to_read = MIN(p_length, pf.size - pos);
	if (p_length > to_read) {
		eof = true;
	}
	const uint64_t got = yuri_read_full(p_dst, to_read, [&](uint8_t *dst, uint64_t amount) {
		return f->get_buffer(dst, amount);
	});
	pos += got;
	if (got < to_read) {
		eof = true;
		YuriPackDiagnostics::short_read(pf.pack, to_read, got);
	}
	return got;""")
], include_diag=True, include_full=True)

patch_exact("core/io/file_access.cpp",[
    ("""bool FileAccess::exists(const String &p_name) {
	if (PackedData::get_singleton() && !PackedData::get_singleton()->is_disabled() && PackedData::get_singleton()->has_path(p_name)) {
		return true;
	}

	// Using file_exists because it's faster than trying to open the file.
	Ref<FileAccess> ret = create_for_path(p_name);
	return ret->file_exists(p_name);
}""","""bool FileAccess::exists(const String &p_name) {
	if (PackedData::get_singleton() && !PackedData::get_singleton()->is_disabled() && PackedData::get_singleton()->has_path(p_name)) {
		YuriPackDiagnostics::pack("PACK_EXISTS", p_name, true);
		return true;
	}

	// Using file_exists because it's faster than trying to open the file.
	Ref<FileAccess> ret = create_for_path(p_name);
	const bool exists = ret->file_exists(p_name);
	YuriPackDiagnostics::pack("PACK_EXISTS", p_name, exists);
	return exists;
}""")
], include_diag=True)
patch_exact("core/io/dir_access.cpp",[
    ("""	Error err = da->change_dir(p_path);
	if (r_error) {""","""	Error err = da->change_dir(p_path);
	YuriPackDiagnostics::directory(p_path, err == OK);
	if (r_error) {""")
], include_diag=True)
patch_exact("core/io/resource_loader.cpp",[
    ("""	} else {
		print_verbose(vformat("Failed loading resource: %s", p_path));
	}""","""	} else {
		YuriPackDiagnostics::resource("RESOURCE_FAILED", p_path, r_error ? int(*r_error) : -1);
		print_verbose(vformat("Failed loading resource: %s", p_path));
	}"""),
    ("""	return token.is_valid() ? OK : FAILED;
}

ResourceLoader::LoadToken *ResourceLoader::_load_threaded_request_reuse_user_token""","""	if (token.is_null()) {
		YuriPackDiagnostics::resource("RESOURCE_THREAD_REQUEST_FAILED", p_path, int(FAILED));
	}
	return token.is_valid() ? OK : FAILED;
}

ResourceLoader::LoadToken *ResourceLoader::_load_threaded_request_reuse_user_token"""),
    ("""	return false;
}

void ResourceLoader::add_resource_format_loader""","""	YuriPackDiagnostics::resource("RESOURCE_MISSING", path, int(ERR_FILE_NOT_FOUND));
	return false;
}

void ResourceLoader::add_resource_format_loader""")
], include_diag=True)
patch_exact("platform/android/java/lib/src/main/java/org/godotengine/godot/io/file/DataAccess.kt",[
    ("""		override fun read(buffer: ByteBuffer): Int {
			return try {
				val readBytes = fileChannel.read(buffer)
				if (readBytes == -1) {
					endOfFile = true
					0
				} else {
					readBytes
				}
			} catch (e: IOException) {
				Log.w(TAG, "Exception while reading from file $filePath.", e)
				0
			}
		}""","""		override fun read(buffer: ByteBuffer): Int {
			var total = 0
			try {
				while (buffer.hasRemaining()) {
					val readBytes = fileChannel.read(buffer)
					if (readBytes < 0) {
						endOfFile = true
						break
					}
					// Zero progress must not loop forever.
					if (readBytes == 0) break
					total += readBytes
				}
			} catch (e: IOException) {
				Log.w(TAG, "Exception while reading from file", e)
			}
			return total
		}""")
])
# Observe Godot's built-in CPU texture fallback without altering GPU features or import remaps.
patch_exact("core/io/resource_importer.cpp",[
    ("""				r_path_and_type.path = decomp_path;
			}

			return OK;""","""				r_path_and_type.path = decomp_path;
				YuriPackDiagnostics::resource("RESOURCE_DECOMP_FALLBACK", decomp_path, 0);
			}

			return OK;"""),
    ("""		r_path_and_type.path = decomp_path;
		return OK;
	}""","""		r_path_and_type.path = decomp_path;
		YuriPackDiagnostics::resource("RESOURCE_DECOMP_FALLBACK", decomp_path, 0);
		return OK;
	}""")
], include_diag=True)
notices.mkdir(parents=True,exist_ok=True)
for name in ("LICENSE.txt","COPYRIGHT.txt","AUTHORS.md"):
    shutil.copyfile(root/name,notices/name)
(notices/"YURI-NOTICE.txt").write_text("Godot Engine 4.6.3-stable (MIT), exact upstream commit 35e80b3a8822a9df9be390814b62f44c0a9c69e8. Yuri adaptations: launch path hint, private user data, child process/external URI disabled, null-safe Android display-cutout query, bounded full PCK reads and sanitized pack/resource checkpoints; user game not included.\nhttps://github.com/godotengine/godot/tree/4.6.3-stable\n")
