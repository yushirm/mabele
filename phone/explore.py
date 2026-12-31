import sys, traceback
from phone import *

def step(name, do):
    try:
        do(); print(f"PHONE OK {name}")
    except Exception as e:
        print(f"PHONE FAIL {name}: {e}"); traceback.print_exc()
    try: shot(name); print("SCREEN", name, texts())
    except Exception as e: print("no screen", e)

old, broken, new = sys.argv[1:4]
def first():
    adb("install", old); open_app()
def setup():
    tap("Set up a budget", last=True); time.sleep(1); shot("form"); print("NODES form", nodes())
def amount():
    shell("input text 3000"); time.sleep(1); print("NODES amount", nodes())
def date():
    for label in ("No finish date", "finish date", "days"):
        if is_there(label): tap(label); break
    time.sleep(1); print("NODES date", nodes())
step("first", first); step("setup", setup); step("amount", amount); step("date", date)
def crash_now():
    adb("logcat", "-b", "crash", "-c"); adb("install", "-r", broken); open_app()
    print("CRASH broken\n" + crashes()[:2500])
def fixed():
    adb("logcat", "-b", "crash", "-c"); adb("install", "-r", new); open_app(); time.sleep(2)
    assert not crashes(), crashes()[:2500]
step("broken", crash_now); step("fixed", fixed); print("NODES fixed", nodes())
def fresh():
    adb("uninstall", APP); adb("install", new); open_app(); assert not crashes(), crashes()[:2500]
step("fresh", fresh)
