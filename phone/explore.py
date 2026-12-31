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
    install(old); open_app()
def setup():
    tap("Set up a budget", last=True); time.sleep(1); shot("form"); print("NODES form", nodes())
def amount():
    shell("input text 3000"); time.sleep(1); print("NODES amount", nodes())
def date():
    tap("finish date"); time.sleep(1); shot("calendar"); print("NODES calendar", nodes())
    day = now() + timedelta(days=9)
    # The calendar goes on down, so the last one with that number is the one ahead
    tap(str(day.day), exact=True, last=True)
    print("SCREEN picked", texts()); tap("Apply", last=True); time.sleep(1)
def apply():
    print("SCREEN filled", texts()); tap("Apply", last=True); time.sleep(2); print("NODES main", nodes())
def spend():
    print(shell(f"ls -R /data/data/{APP}/databases /data/data/{APP}/files", check=False))
    for key in "45": tap(key, exact=True, last=True)
    print("NODES typed", nodes()); shot("typed")
step("first", first); step("setup", setup); step("amount", amount); step("date", date); step("apply", apply); step("spend", spend)
def crash_now():
    adb("logcat", "-b", "crash", "-c"); install(broken); open_app()
    print("CRASH broken\n" + crashes()[:2500])
def fixed():
    adb("logcat", "-b", "crash", "-c"); install(new); open_app(); time.sleep(2)
    assert not crashes(), crashes()[:2500]
step("broken", crash_now); step("fixed", fixed); print("NODES fixed", nodes())
def fresh():
    adb("uninstall", APP); install(new); open_app(); assert not crashes(), crashes()[:2500]
step("fresh", fresh)
