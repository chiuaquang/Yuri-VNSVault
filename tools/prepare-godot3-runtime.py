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
notices.mkdir(parents=True,exist_ok=True)
for name in ("LICENSE.txt","COPYRIGHT.txt","AUTHORS.md"):
    shutil.copyfile(root/name,notices/name)
(notices/"YURI-NOTICE.txt").write_text("Godot Engine 3.6.3-stable (MIT), exact upstream commit a3378686f7196db78d7b3cc7947f72a13bc4864c. Yuri adaptations: frozen path hint, private user data, external process/URI/library disabled; user game not included.\nhttps://github.com/godotengine/godot/tree/3.6.3-stable\n")
