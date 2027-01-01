#!/usr/bin/env bash
set -euo pipefail
# Synthetic loopback only: upstream Godot HTTPRequest, no game/server/account data.
godot="$1"
out="$2"
mkdir -p "$out/project"
cat > "$out/server.py" <<'PY'
import http.server,pathlib,sys
class Fixture(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path != "/fixture":
            self.send_error(404)
            return
        payload=b"yuri-local-http-fixture"
        self.send_response(200)
        self.send_header("Content-Type","text/plain")
        self.send_header("Content-Length",str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)
    def log_message(self,*args): pass
server=http.server.HTTPServer(("127.0.0.1",0),Fixture)
pathlib.Path(sys.argv[1]).write_text(str(server.server_port))
server.serve_forever()
PY
python3 "$out/server.py" "$out/port" &
server_pid=$!
trap 'kill "$server_pid" 2>/dev/null || true' EXIT
for n in $(seq 1 100); do
  test -s "$out/port" && break
  sleep .1
done
test -s "$out/port"
cat > "$out/project/project.godot" <<'EOF'
config_version=5
[application]
config/name="Yuri local HTTP fixture"
EOF
cat > "$out/project/http.gd" <<'EOF'
extends SceneTree
func _initialize():
    begin.call_deferred()
func begin():
    var request=HTTPRequest.new()
    root.add_child(request)
    request.timeout=10
    var args=OS.get_cmdline_user_args()
    var err=request.request("http://127.0.0.1:" + args[0] + "/fixture")
    if err!=OK:
        quit(2)
        return
    var response=await request.request_completed
    if response[0]!=HTTPRequest.RESULT_SUCCESS or response[1]!=200 or response[3].get_string_from_utf8()!="yuri-local-http-fixture":
        quit(3)
        return
    print("GODOT_LOCAL_HTTP_SUCCESS")
    request.queue_free()
    quit(0)
EOF
timeout 25 "$godot" --headless --path "$out/project" --script "$out/project/http.gd" -- "$(cat "$out/port")" | tee "$out/run.log"
grep -Fq GODOT_LOCAL_HTTP_SUCCESS "$out/run.log"
