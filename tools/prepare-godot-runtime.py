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
notices.mkdir(parents=True,exist_ok=True)
for name in ("LICENSE.txt","COPYRIGHT.txt","AUTHORS.md"):
    shutil.copyfile(root/name,notices/name)
(notices/"YURI-NOTICE.txt").write_text("Godot Engine 4.6.3-stable (MIT), exact upstream commit 35e80b3a8822a9df9be390814b62f44c0a9c69e8. Yuri adaptations: launch path hint, private user data, child process/external URI disabled, null-safe Android display-cutout query; user game not included.\nhttps://github.com/godotengine/godot/tree/4.6.3-stable\n")
