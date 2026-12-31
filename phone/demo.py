"""Records the swipe demo with animations on, and puts frames in the log."""
import subprocess, sys
sys.argv = ["", *sys.argv[1:]]
from phone import *
import base64, glob
src = open("phone/journey.py").read()
exec(src[src.index("def equal("):src.index("# ---------------------------------------------------------------- the")])
install(sys.argv[1]); open_app(); set_up(); spend("36", "Temu")
for s in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
    shell(f"settings put global {s} 1")
def record(name, n):
    open_app(); time.sleep(3)
    rec = subprocess.Popen(["adb", "shell", "screenrecord", "--time-limit", "10", "--size", "540x1200", "/sdcard/d.mp4"])
    time.sleep(1); shell("input swipe 540 800 540 2200 300"); rec.wait(); time.sleep(1)
    adb("pull", "/sdcard/d.mp4", "d.mp4")
    subprocess.run("rm -f f*.jpg; ffmpeg -loglevel error -i d.mp4 -vf fps=5,scale=270:-1 -q:v 6 f%03d.jpg", shell=True)
    for i, f in enumerate(sorted(glob.glob("f*.jpg"))[:n]):
        d = base64.b64encode(open(f, "rb").read()).decode()
        for k in range(0, len(d), 6000): print(f"SHOT:{name}{i:02d}:{k//6000}:{d[k:k+6000]}")
record("demo", 50)
home(); open_app(); history(); time.sleep(1)
row = find("Temu"); swipe(900, row.y, 100, row.y, 300); print("SCREEN removed", texts())
tap(find("Undo")); time.sleep(1); shot("undone")
record("after", 40)
print("CRASHES", crashes()); print("PHONE DONE")
