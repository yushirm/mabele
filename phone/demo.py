import sys, traceback
from datetime import timedelta
from phone import *
new = sys.argv[1]
failed = []


def step(does):
    """Runs straight away. A failure is written down and the rest still runs."""
    name, started = does.__name__, time.time()
    try:
        does()
        print(f"PHONE OK {name} ({time.time() - started:.0f} s)")
    except Exception as problem:
        failed.append(name)
        print(f"PHONE FAIL {name}: {problem}")
        traceback.print_exc(limit=-2)
        shot(f"failed_{name}")
        print("NODES", nodes())
        if name in ("old_version", "update", "set_up"):
            sys.exit("PHONE DONE Can't go on without a budget")
        open_app()
    crashed = crashes()
    if crashed:
        failed.append(f"crash in {name}")
        print(f"CRASH {name}\n{crashed[:4000]}")
        adb("logcat", "-b", "crash", "-c")
        open_app()


def equal(expected, actual):
    assert expected == actual, f"expected {expected!r}, got {actual!r}"


def today():
    """The amount in the pill at the top."""
    label = find("For today", exact=True)
    row = [n for n in nodes() if n.kind == "TextView" and n.bounds[0] >= label.bounds[2] and abs(n.y - label.y) < 40]
    # Before 0.29.2 every digit was a text of its own
    return plain("".join(n.text for n in sorted(row, key=lambda n: n.x)).strip())


def settled(expected, read=today, timeout=8):
    """Numbers roll into place, so give them a moment."""
    stop = time.time() + timeout
    while (got := read()) != expected and time.time() < stop:
        time.sleep(0.5)
    equal(expected, got)


def keys(amount):
    for key in amount:
        tap(key, exact=True, where=lambda n: n.y > 1250)


def save():
    tap("Save", exact=True, where=lambda n: n.y > 1250)
    time.sleep(1)


def spend(amount, tag=None):
    keys(amount)
    if tag:
        tap("Tag", exact=True)
        shell(f"input text {tag}")
        time.sleep(0.5)
        shell("input keyevent ENTER")
        time.sleep(1)
    save()


def wallet():
    tap("For today", exact=True)
    find("Budget", exact=True)


def settings():
    # The only button in the top corner
    tap("", where=lambda n: n.kind == "Button" and n.x > 900 and n.y < 300)
    find("Settings", exact=True)


def scroll_and_tap(wanted, **options):
    scroll_to(wanted, **options)
    tap(wanted, **options)


def history():
    swipe(540, 800, 540, 2200, 300)
    time.sleep(1)


def set_up(amount="3000", days=10):
    scroll_to("Set up a budget")
    tap("Set up a budget", last=True)
    # The sheet slides in, and a tap on the way lands on something else
    time.sleep(4)
    for attempt in range(3):
        tap("", where=lambda n: n.kind == "EditText")
        # The form moves up for the keyboard, and keys pressed meanwhile get lost
        time.sleep(3)
        shell(f"input text {amount}")
        if is_there(amount, exact=True, timeout=3):
            break
        shell("input keyevent " + "DEL " * 9)
    tap("finish date")
    last = now() + timedelta(days=days - 1)
    # The same day can be on screen twice, so take the one under its own month
    month = find(f"{last:%B}", exact=True)
    tap(str(last.day), exact=True, where=lambda n: n.y > month.y)
    find(f"{days} day")
    tap("Apply", last=True)
    find("per day")
    tap("Apply", last=True)
    find("For today", exact=True)



install(new)
open_app()
step(set_up)

@step
def widget():
    open_app()
    settings()
    scroll_and_tap("Home screen widgets")
    time.sleep(1.5)
    shot("widgets")
    tap("Mabele extend")
    time.sleep(2)
    shot("widget_ask")
    print("SCREEN widget_ask", texts())
    tap("Add to home screen")
    home()
    time.sleep(20)
    shot("widget")
    print("NODES widget", nodes())
    print("WM", [l[-200:] for l in adb("logcat", "-d", "-t", "4000").split("\n") if "WM-" in l or "Glance" in l][-8:])


@step
def reminder():
    open_app()
    settings()
    scroll_and_tap("Evening reminder")
    time.sleep(1.5)
    shot("reminder_permission")
    print("SCREEN reminder", texts())
    if is_there("Allow", exact=True):
        tap("Allow", exact=True)
    time.sleep(1.5)
    shot("reminder_on")
    print("SCREEN reminder_on", texts())
    print("ALARM", [l.strip() for l in shell("dumpsys alarm").split("\n") if APP in l][:8])



@step
def reply():
    home()
    shot("before")
    set_clock(now().replace(hour=19, minute=59, second=40))
    time.sleep(3)
    shot("clock_moved")
    time.sleep(42)
    shell("cmd statusbar expand-notifications")
    time.sleep(2)
    tap("Log it", exact=True)
    time.sleep(1)
    shell("input text 35%staxi")
    tap("Send")
    find("for Taxi")
    shell("cmd statusbar collapse")
    home()
    for s in (3, 7, 15, 25):
        time.sleep(s)
        shot(f"after_{s}")
    print("WM", [l[-220:] for l in adb("logcat", "-d", "-t", "6000").split("\n") if "WM-" in l or "lance" in l][-25:])
    open_app()
    home()
    time.sleep(15)
    shot("after_opening")
