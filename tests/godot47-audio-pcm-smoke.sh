#!/usr/bin/env bash
set -euo pipefail
engine="$(realpath "$1")"; work="$(realpath -m "$2")"
mkdir -p "$work"
trap 'pulseaudio --kill >/dev/null 2>&1 || true; rm -rf "$work"' EXIT
export XDG_RUNTIME_DIR="$work/pulse-runtime"
mkdir -m700 "$XDG_RUNTIME_DIR"
export PULSE_RUNTIME_PATH="$XDG_RUNTIME_DIR/pulse"
pulseaudio --start --exit-idle-time=-1 --log-target=stderr
pactl load-module module-null-sink sink_name=yuri_qa rate=44100 channels=2 >/dev/null
pactl set-default-sink yuri_qa
export PULSE_SINK=yuri_qa
export PULSE_LATENCY_MSEC=20
mkdir -p "$work/project"
cat > "$work/project/project.godot" <<'GODOT'
config_version=5
[application]
config/name="Yuri Synthetic Audio QA"
[audio]
driver/enable_input=false
[rendering]
renderer/rendering_method="gl_compatibility"
GODOT
cat > "$work/project/build.gd" <<'GDSCRIPT'
extends SceneTree
func _initialize():
    for spec in [[440, "one"], [660, "two"]]:
        var sound := AudioStreamWAV.new()
        sound.format = AudioStreamWAV.FORMAT_16_BITS
        sound.mix_rate = 44100
        sound.stereo = false
        sound.loop_mode = AudioStreamWAV.LOOP_FORWARD
        sound.loop_begin = 0
        sound.loop_end = 44100
        var bytes := PackedByteArray()
        bytes.resize(88200)
        for i in range(44100):
            bytes.encode_s16(i*2, int(5000.0*sin(TAU*float(spec[0])*float(i)/44100.0)))
        sound.data = bytes
        if ResourceSaver.save(sound, "res://"+spec[1]+".res") != OK:
            quit(2)
            return
    var packer := PCKPacker.new()
    if packer.pck_start(OS.get_cmdline_user_args()[0]) != OK:
        quit(3)
        return
    for f in ["project.godot", "play.gd", "one.res", "two.res"]:
        if packer.add_file("res://"+f, "res://"+f) != OK:
            quit(4)
            return
    quit(0 if packer.flush() == OK else 5)
GDSCRIPT
cat > "$work/project/play.gd" <<'GDSCRIPT'
extends SceneTree
func _initialize():
    call_deferred("_run")
func _run():
    if AudioServer.get_driver_name() != "PulseAudio":
        print("AUDIO_DRIVER_NOT_PULSE")
        quit(6)
        return
    var a := AudioStreamPlayer.new()
    var b := AudioStreamPlayer.new()
    root.add_child(a)
    root.add_child(b)
    a.stream = load("res://one.res")
    b.stream = load("res://two.res")
    if not a.stream or not b.stream:
        quit(7)
        return
    # Allow real PulseAudio stream and null-sink monitor to finish startup.
    await create_timer(2.5, true).timeout
    print("AUDIO_PREROLL_DONE")
    a.play()
    b.play()
    print("AUDIO_PLAY")
    await create_timer(1.6, true).timeout
    paused = true
    print("AUDIO_PAUSE")
    await create_timer(1.6, true).timeout
    paused = false
    print("AUDIO_RESUME")
    await create_timer(1.6, true).timeout
    print("AUDIO_DONE")
    a.stop()
    b.stop()
    a.queue_free()
    b.queue_free()
    await process_frame
    quit()
GDSCRIPT
"$engine" --headless --path "$work/project" --script res://build.gd -- "$work/audio.pck"
rm -rf "$work/project"
python3 - "$engine" "$work/audio.pck" <<'PY'
import sys,subprocess,os,time,math,array,threading
pcm=bytearray()
rec=subprocess.Popen(["parec","--raw","--device=yuri_qa.monitor","--format=s16le","--rate=44100","--channels=2","--latency-msec=20","--process-time-msec=10"],stdout=subprocess.PIPE,stderr=subprocess.PIPE)
start=time.monotonic()
def drain():
 while True:
  chunk=rec.stdout.read(4096)
  if not chunk:return
  pcm.extend(chunk)
t=threading.Thread(target=drain);t.start()
time.sleep(.4)
markers={}
try:
 p=subprocess.Popen([sys.argv[1],"--display-driver","headless","--audio-driver","PulseAudio","--main-pack",sys.argv[2],"--script","res://play.gd"],stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True,bufsize=1)
 def collect():
  for line in p.stdout:
   s=line.strip()
   print(s,flush=True)
   if s in ("AUDIO_PLAY","AUDIO_PAUSE","AUDIO_RESUME","AUDIO_DONE"):markers[s]=len(pcm)//4
 th=threading.Thread(target=collect);th.start()
 try: assert p.wait(timeout=30)==0
 finally:
  if p.poll() is None:p.kill()
  th.join(timeout=5)
 time.sleep(.75)
finally:
 rec.terminate();rec.wait(timeout=5);t.join(timeout=5)
assert len(markers)==4,markers
assert markers["AUDIO_PLAY"]>=22050,("monitor not warmed up",markers)
print("PCM_CAPTURE_FRAMES",len(pcm)//4,"MARKER_FRAMES",markers)
samples=array.array("h");samples.frombytes(bytes(pcm[:len(pcm)//4*4]))
if sys.byteorder!="little":samples.byteswap()
left=samples[0::2]
def metrics(marker):
 # Ignore startup/queue/transitions: half a second well inside each phase.
 begin=markers[marker]+int(.35*44100); length=17640;x=left[begin:begin+length];assert len(x)==length,(marker,begin,length,len(left),markers)
 rms=(sum(v*v for v in x)/length)**.5
 def tone(f):
  w=math.tau*f/44100
  re=sum(v*math.cos(w*i) for i,v in enumerate(x))
  im=sum(v*math.sin(w*i) for i,v in enumerate(x))
  return 2*math.hypot(re,im)/length
 return rms,tone(440),tone(660)
play,pause,resume=map(metrics,("AUDIO_PLAY","AUDIO_PAUSE","AUDIO_RESUME"))
print("AUDIO_PCM_PLAY_PAUSE_RESUME",play,pause,resume)
assert play[0]>1000 and resume[0]>1000 and pause[0]<100, (play,pause,resume)
assert min(play[1:])>900 and min(resume[1:])>900, (play,resume)
print("AUDIO_PACKED_PCM_MIX_PAUSE_RESUME_OK")
PY
