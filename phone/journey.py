"""Uses Mabele on a phone like a person would, and checks the numbers on the way.

    python3 phone/journey.py NEW.apk [OLD.apk]

With an old APK, it sets up a budget in that one first and then updates it.
"""
import sys, traceback
from datetime import timedelta
from phone import *

new, old = sys.argv[1], (sys.argv[2:] or [None])[0]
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
    return "".join(n.text for n in sorted(row, key=lambda n: n.x)).strip()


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
    tap("Set up a budget", last=True)
    tap("", where=lambda n: n.kind == "EditText")
    shell(f"input text {amount}")
    time.sleep(1)
    tap("finish date")
    last = now() + timedelta(days=days - 1)
    # The calendar goes on downwards, so the last match is the one ahead
    tap(str(last.day), exact=True, last=True)
    find(f"{days} day")
    tap("Apply", last=True)
    find("per day")
    tap("Apply", last=True)
    find("For today", exact=True)


# ---------------------------------------------------------------- the journey

if old:
    @step
    def old_version():
        install(old)
        open_app()
        set_up()
        equal("300", today())

    @step
    def update():
        install(new)
        open_app()
        equal("300", today())
else:
    install(new)
    open_app()
    step(set_up)

@step
def a_spend():
    spend("45")
    settled("255")

@step
def a_sum():
    keys("20+15")
    shot("sum")
    save()
    settled("220")

@step
def a_tag():
    spend("30", "Lunch")
    settled("190")

@step
def still_there_after_a_restart():
    open_app()
    settled("190")

@step
def see_history():
    history()
    shot("history")
    print("SCREEN history", texts())
    find("Lunch")
    back()

@step
def remove_and_undo():
    open_app()
    history()
    row = find("Lunch")
    swipe(900, row.y, 100, row.y, 300)
    find("Undo")
    shot("removed")
    tap("Undo")
    find("Lunch")
    open_app()
    settled("190")

@step
def refund():
    history()
    row = find("Lunch")
    swipe(100, row.y, 900, row.y, 300)
    time.sleep(1)
    shot("editing")
    print("SCREEN editing", texts())
    tap("Refund")
    keys("10")
    shot("refund")
    save()
    settled("200")

@step
def money_in():
    open_app()
    tap("Money in")
    keys("100")
    shot("money_in")
    save()
    # 100 over the 10 days left
    settled("210")

@step
def see_wallet():
    open_app()
    wallet()
    shot("wallet")
    print("SCREEN wallet", texts())

@step
def find_a_spend():
    open_app()
    wallet()
    scroll_and_tap("Find a spend")
    find("Tag or amount")
    shot("find")
    tap("", where=lambda n: n.kind == "EditText")
    shell("input text lun")
    find("1 spend")
    shot("found")

@step
def day_by_day():
    open_app()
    wallet()
    scroll_and_tap("Day by day")
    time.sleep(1)
    shot("day_by_day")
    print("SCREEN day_by_day", texts())

@step
def analytics():
    open_app()
    wallet()
    scroll_and_tap("View analytics")
    time.sleep(1.5)
    shot("analytics")
    print("SCREEN analytics", texts())
    swipe(540, 1900, 540, 600)
    shot("analytics2")

@step
def repeat():
    open_app()
    wallet()
    scroll_and_tap("Repeat", exact=True)
    time.sleep(1)
    shot("repeat")
    print("SCREEN repeat", texts())
    tap("Every 10 days")
    time.sleep(1)
    shot("repeat_on")
    print("SCREEN repeat_on", texts())

@step
def see_settings():
    open_app()
    settings()
    shot("settings")
    print("SCREEN settings", texts())

@step
def calories():
    open_app()
    settings()
    scroll_and_tap("Calories", exact=True)
    time.sleep(1)
    shot("calories_ask")
    print("SCREEN calories_ask", texts())
    tap("", where=lambda n: n.kind == "EditText")
    shell("input text 2000")
    shot("calories_typed")
    tap("Apply", last=True) if is_there("Apply") else tap("Save", last=True)
    open_app()
    shot("calories_main")
    print("SCREEN calories_main", texts())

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
def back_up():
    open_app()
    settings()
    scroll_and_tap("Back up", exact=True)
    time.sleep(3)
    shot("back_up")
    print("NODES back_up", nodes())
    tap("SAVE", last=True)
    find("Backup saved")
    print(shell("ls -la /sdcard/Download /sdcard/Documents", check=False))

@step
def automatic_backups():
    open_app()
    settings()
    scroll_and_tap("Automatic backups")
    time.sleep(3)
    shot("auto_backup")
    print("NODES auto_backup", nodes())

@step
def tile():
    home()
    shell(f"cmd statusbar add-tile {APP}/com.danilkinkin.buckwheat.tile.TodayTile")
    shell("cmd statusbar expand-settings")
    time.sleep(3)
    shot("tile")
    print("SCREEN tile", texts())
    shell("cmd statusbar collapse")

@step
def widget():
    open_app()
    settings()
    scroll_and_tap("Home screen widgets")
    time.sleep(1.5)
    shot("widgets")
    print("SCREEN widgets", texts())

@step
def new_day():
    set_clock((now() + timedelta(days=1)).replace(hour=9, minute=0))
    open_app()
    time.sleep(1)
    shot("new_day")
    print("SCREEN new_day", texts())
    tap("Split by remaining days")
    time.sleep(1)
    shot("new_day_done")
    print("TODAY", today())

@step
def reminder_comes():
    home()
    set_clock(now().replace(hour=19, minute=59, second=40))
    time.sleep(45)
    noted = shell("dumpsys notification --noredact")
    print("NOTED", [l.strip() for l in noted.split("\n") if "Did you spend" in l][:3])
    shell("cmd statusbar expand-notifications")
    time.sleep(2)
    shot("notification")
    find("Did you spend anything today?")
    shell("cmd statusbar collapse")

@step
def next_budget():
    set_clock((now() + timedelta(days=9)).replace(hour=9, minute=0))
    open_app()
    time.sleep(1.5)
    shot("next_budget")
    print("SCREEN next_budget", texts())

@step
def past_budgets():
    open_app()
    wallet()
    scroll_and_tap("Past budgets")
    time.sleep(1)
    shot("past_budgets")
    print("SCREEN past_budgets", texts())

@step
def start_over_and_restore():
    shell(f"pm clear {APP}")
    open_app()
    tap("Restore a backup")
    time.sleep(3)
    shot("restore")
    print("NODES restore", nodes())

print("PHONE DONE", "all good" if not failed else f"failed: {failed}")
sys.exit(1 if failed else 0)
