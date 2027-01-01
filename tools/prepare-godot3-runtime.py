#!/usr/bin/env python3
"""Narrow patch for the isolated Godot companion. No game code/assets copied."""
import pathlib, re, sys, subprocess, shutil
root=pathlib.Path(sys.argv[1]); notices=pathlib.Path(sys.argv[2])
assert subprocess.check_output(["git","rev-parse","HEAD"],cwd=root,text=True).strip()=="a3378686f7196db78d7b3cc7947f72a13bc4864c"
p=root/"platform/android/os_android.cpp"; h=root/"platform/android/os_android.h"
s=p.read_text()
def body(name, contents):
    global s
    pat=r"((?:Error|String|Dictionary) OS_Android::"+name+r"\([^\n]*\)(?: const)? \{)\n.*?\n\}"
    s,n=re.subn(pat,lambda m:m.group(1)+"\n"+contents+"\n}",s,flags=re.S)
    assert n==1,name
body("get_executable_path", "\treturn yuri_exec_hint.empty() ? OS::get_executable_path() : yuri_exec_hint;")
needle="String OS_Android::get_user_data_dir() const {"
assert s.count(needle)==1
s=s.replace(needle,needle+"\n\tif (!yuri_user_dir.empty()) {\n\t\treturn yuri_user_dir;\n\t}")
needle="OS_Android::OS_Android(GodotJavaWrapper *p_godot_java, GodotIOJavaWrapper *p_godot_io_java, bool p_use_apk_expansion) {"
assert s.count(needle)==1
s=s.replace(needle,needle+"""
\tconst char *hint = getenv("YURI_GODOT_EXECUTABLE_HINT");
\tconst char *dir = getenv("YURI_GODOT_USER_DIR");
\tyuri_exec_hint = hint ? String::utf8(hint) : String();
\tyuri_user_dir = dir ? String::utf8(dir) : String();
""")
for name in ("execute","create_instance","shell_open","kill"):
    body(name,"\treturn ERR_UNAVAILABLE;")
body("open_dynamic_library","\tp_library_handle = nullptr;\n\treturn ERR_UNAVAILABLE;")
p.write_text(s)
s=h.read_text()
needle="\tGodotJavaWrapper *godot_java;"
assert s.count(needle)==1
h.write_text(s.replace(needle,needle+"\n\tString yuri_exec_hint, yuri_user_dir;"))

# Godot 3.6.3 PCK get_buffer() previously ignored the underlying read count,
# advanced by the requested length and used signed arithmetic for the boundary.
# Direct filesystem access on Android uses JNI / FileChannel and can short-read.
helper_dir=pathlib.Path(__file__).resolve().parent
shutil.copyfile(helper_dir/"godot/yuri_read_full.h",root/"platform/android/yuri_read_full.h")
shutil.copyfile(helper_dir/"godot3/yuri_pack_read.h",root/"platform/android/yuri_pack_read.h")

def patch_exact(path, changes, header=None):
    f=root/path
    content=f.read_text()
    if header:
        pos=content.index("#include")
        content=content[:pos]+'#include "'+header+'"\n'+content[pos:]
    for old,new in changes:
        assert content.count(old)==1,(str(path),old[:100])
        content=content.replace(old,new)
    f.write_text(content)

patch_exact("core/io/file_access_pack.cpp",[
    ("\tif (p_position > pf.size) {\n\t\teof = true;\n\t} else {\n\t\teof = false;\n\t}\n\n\tf->seek(pf.offset + p_position);",
     "\tif (p_position > pf.size) {\n\t\teof = true;\n\t\tpos = p_position;\n\t\treturn;\n\t}\n\teof = false;\n\tf->seek(pf.offset + p_position);"),
    ("""\tif (pos >= pf.size) {
\t\teof = true;
\t\treturn 0;
\t}

\tpos++;
\treturn f->get_8();""","""\tuint8_t byte = 0;
\tget_buffer(&byte, 1);
\treturn byte;"""),
    ("""\tif (eof) {
\t\treturn 0;
\t}

\tint64_t to_read = p_length;
\tif (to_read + pos > pf.size) {
\t\teof = true;
\t\tto_read = (int64_t)pf.size - (int64_t)pos;
\t}

\tpos += p_length;

\tif (to_read <= 0) {
\t\treturn 0;
\t}
\tf->get_buffer(p_dst, to_read);

\treturn to_read;""","""\treturn yuri_pack_read3(p_dst, p_length, pf.size, pos, eof,
\t\t\t[&](uint8_t *dst, uint64_t amount) { return f->get_buffer(dst, amount); });""")
], "platform/android/yuri_pack_read.h")

patch_exact("platform/android/file_access_filesystem_jandroid.cpp",[
    ("\tuint8_t byte;\n\tget_buffer(&byte, 1);","\tuint8_t byte = 0;\n\tget_buffer(&byte, 1);"),
    ("""\t\tjobject j_buffer = env->NewDirectByteBuffer(p_dst, p_length);
\t\tint length = env->CallIntMethod(file_access_handler, _file_read, id, j_buffer);
\t\tenv->DeleteLocalRef(j_buffer);
\t\treturn length;""","""\t\tERR_FAIL_COND_V(!p_dst, 0);
\t\treturn yuri_read_full(p_dst, p_length, [&](uint8_t *dst, uint64_t amount) -> uint64_t {
\t\t\tjobject j_buffer = env->NewDirectByteBuffer(dst, amount);
\t\t\tif (!j_buffer) {
\t\t\t\tif (env->ExceptionCheck()) env->ExceptionClear();
\t\t\t\treturn 0;
\t\t\t}
\t\t\tint length = env->CallIntMethod(file_access_handler, _file_read, id, j_buffer);
\t\t\tenv->DeleteLocalRef(j_buffer);
\t\t\tif (env->ExceptionCheck()) {
\t\t\t\tenv->ExceptionClear();
\t\t\t\treturn 0;
\t\t\t}
\t\t\treturn length >= 0 && uint64_t(length) <= amount ? uint64_t(length) : 0;
\t\t});""")
], "platform/android/yuri_read_full.h")

patch_exact("platform/android/java/lib/src/org/godotengine/godot/io/file/DataAccess.kt",[
    ("""\tfun read(buffer: ByteBuffer): Int {
\t\treturn try {
\t\t\tval readBytes = fileChannel.read(buffer)
\t\t\tendOfFile = readBytes == -1 || (fileChannel.position() >= fileChannel.size())
\t\t\tif (readBytes == -1) {
\t\t\t\t0
\t\t\t} else {
\t\t\t\treadBytes
\t\t\t}
\t\t} catch (e: IOException) {
\t\t\tLog.w(TAG, "Exception while reading from file $filePath.", e)
\t\t\t0
\t\t}
\t}""","""\tfun read(buffer: ByteBuffer): Int {
\t\tvar total = 0
\t\ttry {
\t\t\twhile (buffer.hasRemaining()) {
\t\t\t\tval count = fileChannel.read(buffer)
\t\t\t\tif (count < 0) {
\t\t\t\t\tendOfFile = true
\t\t\t\t\treturn total
\t\t\t\t}
\t\t\t\tif (count == 0) break
\t\t\t\ttotal += count
\t\t\t}
\t\t\tendOfFile = fileChannel.position() >= fileChannel.size()
\t\t} catch (e: IOException) {
\t\t\tendOfFile = true
\t\t\tLog.w(TAG, "Exception while reading file; returning actual byte count.")
\t\t}
\t\treturn total
\t}""")
])

notices.mkdir(parents=True,exist_ok=True)
for name in ("LICENSE.txt","COPYRIGHT.txt","AUTHORS.md"):
    shutil.copyfile(root/name,notices/name)
(notices/"YURI-NOTICE.txt").write_text("Godot Engine 3.6.3-stable (MIT), exact upstream commit a3378686f7196db78d7b3cc7947f72a13bc4864c. Yuri adaptations: frozen path hint, private user data, external process/URI/library disabled; bounded PCK and Android read accounting; user game not included.\nhttps://github.com/godotengine/godot/tree/3.6.3-stable\n")
