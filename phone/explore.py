import sys, traceback
from phone import *

def step(name, do):
    try:
        do(); print(f"PHONE OK {name}")
    except Exception as e:
        print(f"PHONE FAIL {name}: {e}"); traceback.print_exc()
    try: shot(name); print("SCREEN", name, texts())
    except Exception as e: print("no screen", e)

old, new = sys.argv[1:3]
def first():
    adb("install", old); open_app()
def setup():
    tap("Set up a budget", last=True); time.sleep(1); shot("form"); print("SCREEN form", nodes())
def amount():
    shell("input text 3000"); time.sleep(1)
def date():
    if is_there("No finish date"): tap("No finish date")
    else: tap("finish date")
    time.sleep(1)
step("first", first); step("setup", setup); step("amount", amount); step("date", date)
print("DATE", nodes())
print("CRASH", crashes()[:3000])
