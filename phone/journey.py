"""Uses Mabele on a phone like a person would, and checks the numbers on the way.

    python3 phone/journey.py new.apk [old.apk]

With an old APK, it sets up a budget in that one first and then updates it.
"""
import json, sys, traceback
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


def close_keyboard():
    """It opens by itself and can be late. Back before that closes the sheet."""
    stop = time.time() + 8
    while "mInputShown=true" not in shell("dumpsys input_method"):
        if time.time() > stop:
            return
        time.sleep(0.4)
    back()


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


# ---------------------------------------------------------------- the journey

def version_code():
    return int(re.search(r"versionCode=(\d+)", shell(f"dumpsys package {APP}")).group(1))


def news_since(code):
    """Whether there's something to tell. A version that only fixes something has no news."""
    path = "app/src/main/java/com/danilkinkin/buckwheat/whatsnew/WhatsNew.kt"
    return any(code < int(n) <= version_code() for n in re.findall(r"News\((\d+),", open(path).read()))


if old:
    before = 0

    @step
    def old_version():
        global before
        install(old)
        before = version_code()
        open_app()
        set_up()
        equal("300", today())

    @step
    def update():
        install(new)
        open_app()
        print("UPDATED from", before, "to", version_code(), "news:", news_since(before))
        # Only said once, after an update
        if news_since(before):
            find("Mabele can do more now")
            shot("whats_new_message")
            tap("Show me")
            time.sleep(1)
            shot("whats_new")
            print("SCREEN whats new", texts())
            find("What's new", exact=True)
            open_app()
        equal("300", today())
        assert not is_there("Show me"), "It says it again"
else:
    install(new)
    open_app()
    step(set_up)

@step
def cannot_go_online():
    wanted = re.findall(r"android\.permission\.\w+", shell(f"dumpsys package {APP}").split("requested permissions:")[1].split("install permissions:")[0])
    print("PERMISSIONS", wanted)
    assert "android.permission.USE_BIOMETRIC" in wanted
    assert "android.permission.INTERNET" not in wanted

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
def what_it_cost_last_time():
    keys("5")
    tap("Lunch", exact=True)
    find("Last time 30, on")
    shot("last_time")
    open_app()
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
    # It's gone after ten seconds
    tap(find("Undo"))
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
    # It starts from the whole 30
    tap("Delete", exact=True)
    tap("Delete", exact=True)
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
def share_a_message():
    message = "R25.00 paid at Lunch Place, card *1234. Avail R1 234.56"
    shell(f"am start -W -n {ACTIVITY} -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '{message}'")
    time.sleep(1)
    shot("shared")
    find("25", exact=True, where=lambda n: n.kind == "EditText")
    find("Lunch")
    save()
    settled("185")

@step
def share_something_else():
    shell(f"am start -n {ACTIVITY} -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'See you at 12:30'")
    find("no clear amount")
    equal("185", today())

@step
def share_a_list():
    """What an AI makes of a bank statement."""
    rows = [f"{now():%Y-%m-%d},45,Snacks,spend", f"{now():%Y-%m-%d},15.50,Coffee,spend", f"{now():%Y-%m-%d},900,Salary,money in"]
    text = "\\n".join(["Here you go:", "", "date,amount,tag,type"] + rows)
    shell(f"am start -W -n {ACTIVITY} -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT $'{text}'")
    find("Check before adding")
    time.sleep(1)
    shot("check_list")
    print("SCREEN check_list", texts())
    # 45 was logged by hand, and a salary starts off
    find("You logged this already")
    find("15.5")
    tap("Add 1", exact=True)
    tap(find("Undo"))
    settled("185")

@step
def work_with_an_ai():
    open_app()
    settings()
    scroll_and_tap("Work with an AI")
    find("Ask about your budget")
    shot("ai")
    tap("Copy the instructions")
    find("Copied")
    tap("Copy", exact=True)
    time.sleep(1)
    # The text about the budget is a list too, and everything in it is logged
    tap("Paste the answer")
    find("Check before adding")
    find("Nothing picked")
    shot("check_own_list")
    back()
    open_app()
    equal("185", today())

@step
def split_it():
    open_app()
    keys("90")
    tap("Split", exact=True)
    time.sleep(1)
    tap("One person more")
    tap("One person more")
    find("30 for you")
    tap("In another currency")
    tap("What one costs")
    time.sleep(1)
    shell("input text 2.5")
    # 90 * 2.5 / 3
    find("75 for you")
    shot("split")
    tap("Use this")
    time.sleep(1)
    shot("split_done")
    # Today has 185, and it's not saved yet
    settled("110")
    open_app()
    settled("185")

@step
def open_a_link():
    shell(f"am start -W -a android.intent.action.VIEW -d 'mabele://spend?amount=12.50&tag=Lunch'")
    find("12.5", where=lambda n: n.kind == "EditText")
    find("Lunch")
    shot("link")
    open_app()
    settled("185")

@step
def can_i_buy_it():
    home()
    shell(f"am start -W -n {ACTIVITY} -a {APP}.BUY")
    tap("What does it cost?")
    time.sleep(1)
    shell("input text 1000")
    # 2975 left, and 185 of it is for today: 2790 over 9 days is 310, and 1975 over 9 is 219.44
    find("from 310 to 219.44")
    tap("What is it?")
    time.sleep(1)
    shell("input text Headphones")
    # Only the keyboard goes away
    back()
    shot("can_i_buy")
    scroll_and_tap("Keep for later")
    # 185 + 3 times 310 is the first time it's enough
    find("if you spend nothing until then")
    shot("wishes")
    open_app()
    equal("185", today())

def typed(field, text, **options):
    tap(field, **options)
    time.sleep(1)
    shell(f"input text {text}")
    time.sleep(0.5)

@step
def logged_twice():
    open_app()
    spend("11")
    settled("174")
    spend("11")
    find("the same amount twice")
    shot("logged_twice")
    tap(find("Undo"))
    settled("174")
    # And the first one away too, or every amount after this is different
    history()
    row = find("11", where=lambda n: n.text.strip() == "11")
    swipe(900, row.y, 100, row.y, 300)
    find("Undo")
    open_app()
    settled("185")

@step
def keep_some_back():
    open_app()
    wallet()
    scroll_and_tap("Days and a buffer")
    typed("In every budget", "100")
    tap("Save", exact=True)
    find("100 kept back now")
    typed("Use some of it today", "5")
    tap("Use it", exact=True)
    find("95 kept back now")
    tap(find("Undo"))
    find("100 kept back now")
    shot("buffer")
    print("SCREEN buffer", texts())
    open_app()
    # 100 over 10 days
    settled("175")
    wallet()
    scroll_and_tap("Days and a buffer")
    tap("100", where=lambda n: n.kind == "EditText")
    shell("input keyevent MOVE_END")
    shell("input keyevent " + "DEL " * 4)
    time.sleep(0.5)
    tap("Save", exact=True)
    open_app()
    settled("185")

@step
def details():
    open_app()
    keys("50")
    tap("Details", exact=True)
    time.sleep(1)
    tap("Spread over the days left")
    typed("Note", "Tyres")
    back()
    shot("details")
    print("SCREEN details", texts())
    tap("Done", exact=True)
    save()
    # 50 over 10 days, and not off today
    settled("180")
    history()
    find("Tyres")
    find("Spread over the days left")
    shot("spread")
    row = find("50", where=lambda n: n.text.strip() == "50")
    swipe(900, row.y, 100, row.y, 300)
    find("Undo")
    open_app()
    settled("185")

@step
def several_tags():
    open_app()
    keys("30")
    tap("Lunch", exact=True)
    tap("Details", exact=True)
    time.sleep(1)
    scroll_and_tap("Several tags")
    typed("Amount", "10")
    typed("Tag", "Snacks")
    find("20 stays with: Lunch")
    shot("slip")
    tap("Save", exact=True)
    settled("155")
    tap(find("Undo"))
    settled("185")

@step
def favourites_and_shops():
    open_app()
    settings()
    scroll_and_tap("Logging faster")
    tap("Add a favourite")
    time.sleep(1)
    typed("Amount", "12")
    typed("Tag", "Coffee")
    tap("Save", exact=True)
    find("12 Coffee")
    tap("Add a shop")
    time.sleep(1)
    typed("If it says", "KAUAI")
    typed("Use this tag", "Smoothie")
    tap("Save", exact=True)
    find("KAUAI")
    shot("quick")
    tap("Put it on your home screen")
    time.sleep(2)
    shot("home_icon")
    print("SCREEN home icon", texts())
    # The phone's own question
    find("Add to home screen")
    tap("Cancel", exact=True)
    open_app()
    tap("12 Coffee")
    time.sleep(1)
    find("12", exact=True, where=lambda n: n.kind == "EditText")
    shot("favourite")
    open_app()
    message = "R33.00 paid at KAUAI BEREA. Avail R1 234.56"
    shell(f"am start -W -n {ACTIVITY} -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '{message}'")
    find("33", exact=True, where=lambda n: n.kind == "EditText")
    find("Smoothie")
    open_app()
    equal("185", today())

@step
def hours_of_work():
    open_app()
    wallet()
    scroll_and_tap("Can I buy it?")
    typed("What does it cost?", "225")
    back()
    scroll_and_tap("How long do I work for that?")
    typed("What you take home in an hour", "100")
    tap("Save", exact=True)
    find("2 hours and 15 minutes of work")
    shot("work_time")

@step
def basket():
    open_app()
    wallet()
    scroll_and_tap("Shopping basket")
    typed("Price", "30")
    typed("What is it?", "Milk")
    tap("Add", exact=True)
    tap("One more: Milk")
    typed("Price", "25")
    tap("Add", exact=True)
    # 2 times 30 and 25, out of the 185 for today
    find("3 items, 85")
    back()
    shot("basket")
    print("SCREEN basket", texts())
    # Still there after leaving the app
    open_app()
    wallet()
    scroll_and_tap("Shopping basket")
    find("3 items, 85")
    scroll_and_tap("Which is cheaper?")
    time.sleep(1)
    for index, text in enumerate(("45", "500", "60", "750")):
        fields = [n for n in nodes() if n.kind == "EditText"]
        tap(fields[index])
        time.sleep(0.5)
        shell(f"input text {text}")
    back()
    find("The second is 11% cheaper")
    shot("cheaper")
    back()
    scroll_and_tap("Log it", exact=True)
    time.sleep(1)
    shot("basket_logged")
    # On the keypad, and nothing is saved
    open_app()
    equal("185", today())

@step
def shopping_list():
    open_app()
    wallet()
    scroll_and_tap("Shopping basket")
    typed("What is it?", "Milk")
    # It was bought in the step before this one
    find("Last time 30, on")
    scroll_and_tap("Put it on the list for later")
    back()
    find("To buy")
    shot("list")
    print("SCREEN list", texts())
    tap("Tap when it's in your basket")
    tap("Add", exact=True)
    find("1 item, 30")
    assert not is_there("To buy"), "It's still on the list"
    scroll_and_tap("Empty it")
    open_app()

@step
def goals():
    open_app()
    wallet()
    scroll_and_tap("Savings goals")
    tap("Add a goal")
    time.sleep(1)
    typed("What for?", "Laptop")
    typed("How much?", "2000")
    tap("Save", exact=True)
    find("0 of 2000")
    tap("Put money in")
    typed("Amount", "100")
    tap("Put money in", last=True)
    find("100 of 2000")
    shot("goals")
    print("SCREEN goals", texts())
    open_app()
    # 100 over 10 days, like a bill
    settled("175")
    # It's in the list of what's set aside, so it can go back from there
    wallet()
    scroll_and_tap("Bills and subscriptions")
    find("Put in a goal")
    tap("Not this time")
    open_app()
    settled("185")
    wallet()
    scroll_and_tap("Savings goals")
    find("0 of 2000")
    tap("Every month")
    find("Add a bill")
    shot("goal_every_month")

@step
def owed():
    open_app()
    wallet()
    scroll_and_tap("Who owes whom")
    tap("Add someone")
    time.sleep(1)
    typed("Who?", "Thabo")
    typed("Amount", "100")
    tap("Save", exact=True)
    find("They owe you 100")
    shot("owed")
    tap("Thabo")
    time.sleep(1)
    shot("owed_paid")
    tap("Paid back", exact=True)
    tap(find("Undo"))
    find("They owe you 100")
    open_app()
    equal("185", today())

def left_over():
    """The big amount in the budget, and what it says below it."""
    label = find("Left", exact=True)
    above = [n for n in nodes() if n.kind == "TextView" and n.y < label.y and re.search(r"\d", n.text)]
    return int(re.sub(r"\D", "", plain(max(above, key=lambda n: n.y).text)))


def add_bill(name, amount):
    """Goes off tomorrow and then every month, because that's what the form starts with."""
    wallet()
    scroll_and_tap("Bills and subscriptions")
    tap("Add a bill")
    time.sleep(1)
    tap("What is it?")
    time.sleep(1)
    shell(f"input text {name}")
    tap("Amount", exact=True)
    time.sleep(1)
    shell(f"input text {amount}")
    time.sleep(1)

@step
def bills():
    open_app()
    add_bill("Netflix", 100)
    shot("bill")
    print("SCREEN bill", texts())
    tap("Save", exact=True)
    # It goes off tomorrow
    find("100 set aside")
    shot("bills")
    print("SCREEN bills", texts())
    open_app()
    # 100 over 10 days
    settled("175")
    wallet()
    scroll_and_tap("Bills and subscriptions")
    tap("Not this time")
    tap(find("Undo"))
    find("100 set aside")
    # The last one is in the list of all of them
    tap("Netflix", last=True)
    find("Change this bill")
    shot("bill_change")
    tap("100", where=lambda n: n.kind == "EditText")
    shell("input keyevent MOVE_END")
    shell("input keyevent " + "DEL " * 4 + "KEYCODE_1 KEYCODE_2 KEYCODE_0")
    time.sleep(0.5)
    tap("Save", exact=True)
    find("120 set aside")
    find("Went up by 20 on ")
    shot("bill_went_up")
    open_app()
    per_day = today()
    wallet()
    before = left_over()
    scroll_and_tap("Bills and subscriptions")
    scroll_and_tap("Take bills off on the day")
    time.sleep(1)
    shot("bills_on_the_day")
    open_app()
    # Like the bank: it goes off tomorrow, so it's still there
    equal(per_day, today())
    wallet()
    equal(before + 120, left_over())
    find("120 of it is for bills")
    shot("left_with_bills")
    print("SCREEN left with bills", texts())
    scroll_and_tap("Bills and subscriptions")
    scroll_and_tap("Take bills off on the day")
    open_app()
    wallet()
    equal(before, left_over())
    scroll_and_tap("Bills and subscriptions")
    tap("Netflix", last=True)
    find("Change this bill")
    tap("Delete", exact=True)
    time.sleep(1)
    assert not is_there("Netflix", timeout=2), "It's still there"
    open_app()
    settled("185")

@step
def shortcuts():
    home()
    shell(f"am start -W -n {ACTIVITY} -a {APP}.DAYS")
    find("If you spend nothing more today")
    open_app()
    shell(f"am start -W -n {ACTIVITY} -a {APP}.FIND")
    find("Tag or amount")
    open_app()
    shell(f"am start -W -n {ACTIVITY} -a {APP}.MONEY_IN")
    time.sleep(1)
    assert any(n.checked for n in nodes()), "Money in isn't on"

@step
def rename_a_tag():
    open_app()
    wallet()
    scroll_and_tap("Find a spend")
    tap("Lunch", exact=True)
    tap("Change this tag")
    shot("rename")
    tap("Name", exact=True)
    # The tap puts the cursor in the middle of the word, and it takes a moment
    time.sleep(1.5)
    shell("input keyevent MOVE_END")
    time.sleep(0.5)
    shell("input text Box")
    tap("Save", exact=True)
    find("LunchBox")
    shot("renamed")
    tap(find("Undo"))
    open_app()
    history()
    find("Lunch", exact=True)

@step
def limit_a_tag():
    open_app()
    wallet()
    scroll_and_tap("Find a spend")
    tap("Lunch", exact=True)
    tap("Change this tag")
    tap("Limit for each budget")
    shell("input text 60")
    shot("limit")
    tap("Save", exact=True)
    open_app()
    keys("20")
    tap("Lunch", exact=True)
    # 20 and 25 so far, and 20 more
    find("5 over for Lunch")
    shot("over_the_limit")
    tap("Delete", exact=True)
    # Only a warning
    open_app()
    settled("185")

@step
def nearly_at_a_limit():
    # The limit is 60, and 45 is gone
    open_app()
    # Tags that were used before are ready to tap
    keys("5")
    tap("Lunch", exact=True)
    save()
    find("Nearly at your limit: 10 left for Lunch")
    shot("near_limit")
    settled("180")
    keys("12")
    tap("Lunch", exact=True)
    save()
    find("2 over your limit for Lunch")
    settled("168")

@step
def matches_the_bank():
    open_app()
    wallet()
    scroll_and_tap("Does it match your bank?")
    expected = find("Should be there: ").text.split(": ")[1].replace(",", "").replace(" ", "")
    print("SCREEN bank", texts())
    typed("In your account now", expected)
    find("It matches!")
    tap(expected, where=lambda n: n.kind == "EditText")
    shell("input keyevent MOVE_END")
    shell("input keyevent " + "DEL " * 8)
    shell(f"input text {int(float(expected)) + 30}")
    find("Your bank has 30 more")
    shot("bank")
    tap("Log money in")
    time.sleep(1)
    # It's on the keypad, and nothing is saved yet
    find("Money in")
    shot("bank_log")
    tap("Delete", exact=True)
    open_app()

@step
def change_several():
    open_app()
    wallet()
    scroll_and_tap("Find a spend")
    tap("", where=lambda n: n.kind == "EditText")
    shell("input text lunch")
    find("4 spends")
    back()
    tap("Change several")
    find("0 spends picked")
    # The newest two are the ones of the last step
    for amount in "12", "5":
        tap(amount, where=lambda n: n.text.strip() == amount)
    find("2 spends picked")
    shot("several")
    print("SCREEN several", texts())
    tap("Change tag", exact=True)
    typed("New tag", "Snacks")
    tap("Save", exact=True)
    find("Tag changed")
    find("2 spends")
    tap("", where=lambda n: n.kind == "EditText")
    shell("input keyevent MOVE_END")
    shell("input keyevent " + "DEL " * 8)
    shell("input text snacks")
    find("2 spends")
    back()
    tap("Change several")
    tap("All of them")
    find("2 spends picked")
    tap("Delete", exact=True)
    find("Spends deleted")
    shot("several_deleted")
    open_app()
    settled("185")

@step
def recently_deleted():
    open_app()
    wallet()
    scroll_and_tap("Recently deleted")
    find("Put it back")
    shot("bin")
    print("SCREEN bin", texts())

@step
def tag_the_untagged():
    open_app()
    wallet()
    scroll_and_tap("Find a spend")
    find("Tag or amount")
    close_keyboard()
    tap("Without a tag")
    find("What was this for?")
    shot("untagged")
    print("SCREEN untagged", texts())
    tap("Lunch", exact=True)
    tap(find("Undo"))
    find("What was this for?")

@step
def pay_off_a_debt():
    open_app()
    wallet()
    scroll_and_tap("Pay off a debt")
    typed("What do you still owe?", "1000")
    typed("Interest per year", "12")
    typed("What you pay a month", "500")
    typed("And if you paid this much more?", "600")
    back()
    scroll_to("With 600 more a month")
    shot("pay_off")
    print("SCREEN pay off", texts())
    # 1000 + 10 - 500, + 5.10 - 500, + 0.15. And in one go it's only the first 10.
    find("15.25 of interest")
    find("That saves you 5.25")
    open_app()
    wallet()
    scroll_and_tap("How long it lasts")
    find("bought something three times")

@step
def what_if():
    open_app()
    wallet()
    scroll_and_tap("What if?")
    time.sleep(1)
    shot("what_if")
    print("SCREEN what if", texts())
    find("left after")
    slider = find("Drag what a day costs", last=True)
    left, top, right, bottom = slider.bounds
    swipe((left + right) // 2, slider.y, right - 40, slider.y)
    shot("what_if_more")
    print("SCREEN what if more", texts())
    find("It runs out on")

@step
def pay_in_parts():
    open_app()
    wallet()
    scroll_and_tap("Can I buy it?")
    typed("What does it cost?", "300")
    typed("What is it?", "Shoes")
    back()
    scroll_and_tap("Pay for it in parts")
    time.sleep(1)
    shot("in_parts")
    print("SCREEN in parts", texts())
    find("300 in all")
    tap("Cancel", exact=True)

@step
def ask_me_first():
    open_app()
    settings()
    scroll_and_tap("Ask me first")
    typed("From this amount", "500")
    tap("Save", exact=True)
    open_app()
    keys("600")
    save()
    find("are you sure?")
    shot("ask_first")
    print("SCREEN ask first", texts())
    tap("Not yet")
    open_app()
    settled("185")

@step
def no_spend_days():
    open_app()
    wallet()
    scroll_and_tap("Days and a buffer")
    scroll_to("How many days")
    typed("How many days", "4", exact=True)
    tap("Save", exact=True, last=True)
    time.sleep(1)
    shot("no_spend")
    open_app()
    wallet()
    scroll_and_tap("View analytics")
    scroll_to("0 of 4")
    shot("no_spend_card")
    print("SCREEN no spend", texts())

@step
def see_wallet():
    open_app()
    wallet()
    scroll_to("What are you looking for?")
    tap("What are you looking for?")
    shell("input text rent")
    find("Bills and subscriptions")
    assert not is_there("Savings goals"), "It doesn't search"
    shot("menu_search")
    tap("Clear", exact=True)
    back()
    swipe(540, 1900, 540, 900)
    shot("menu")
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
    find("2 spends")
    shot("found")

@step
def log_it_again():
    # Still in the search, with two spends of Lunch
    tap("Lunch", exact=True, last=True)
    time.sleep(1)
    shot("again")
    find("For today")
    find("Lunch")
    tap("Delete", exact=True)
    open_app()
    settled("185")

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
def calendar():
    open_app()
    wallet()
    scroll_and_tap("Calendar", exact=True)
    time.sleep(1)
    shot("calendar")
    print("SCREEN calendar", texts())
    find("spent")
    tap("The month after")
    time.sleep(0.5)
    shot("calendar_next")
    print("SCREEN calendar next", texts())
    open_app()
    wallet()
    scroll_and_tap("View analytics")
    time.sleep(1.5)
    # What's in a limit
    scroll_to("Your limits", tries=16)
    tap("Lunch", exact=True)
    time.sleep(1)
    shot("what_is_in_it")
    print("SCREEN in it", texts())
    find("spend")

@step
def pick_the_summary():
    open_app()
    wallet()
    scroll_and_tap("Find a spend")
    tap("Lunch", exact=True)
    tap("Change this tag")
    scroll_to("Colour 3")
    tap("Colour 3")
    shot("tag_look")
    tap("Save", exact=True)
    open_app()
    wallet()
    scroll_and_tap("View analytics")
    time.sleep(1.5)
    scroll_to("Pick what's in the summary", tries=20)
    shot("tag_color")
    tap("Pick what's in the summary")
    time.sleep(1)
    for _ in range(3):
        tap("Move Habits up") if is_there("Move Habits up") else None
    shot("summary_cards")
    print("SCREEN summary cards", texts())
    scroll_and_tap("Put it back as it was")
    time.sleep(1)
    assert not is_there("Put it back as it was"), "It isn't as it was"

@step
def groups_and_a_picture():
    open_app()
    wallet()
    scroll_and_tap("Tag groups")
    tap("Add a group")
    typed("Name of the group", "Food")
    # The keyboard is in the way of the tags
    back()
    tap("Lunch", exact=True)
    shot("group")
    tap("Save", exact=True)
    find("Food", exact=True)
    open_app()
    wallet()
    scroll_and_tap("View analytics")
    time.sleep(1.5)
    scroll_to("Everything else", tries=16)
    shot("groups")
    print("SCREEN groups", texts())
    find("Food", exact=True)
    scroll_to("Share as a picture", tries=20)
    tap("Share as a picture")
    time.sleep(1.5)
    find("of the budget spent")
    shot("picture")
    tap("Show the amounts")
    find("spent of")
    shot("picture_amounts")
    print("SCREEN picture", texts())
    tap("Share", exact=True)
    time.sleep(3)
    shot("picture_shared")
    print("SCREEN picture shared", texts())
    # The phone's own window, with the picture in it
    assert not is_there("Show the amounts"), "Nothing opened to share it with"
    assert not is_there("couldn't be made"), "No picture"
    back()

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
def black_theme():
    open_app()
    settings()
    tap("Theme", exact=True)
    tap("Black", exact=True)
    time.sleep(1)
    shot("black_settings")
    open_app()
    keys("20")
    time.sleep(0.5)
    shot("black")
    open_app()
    wallet()
    time.sleep(1)
    shot("black_wallet")
    open_app()
    settings()
    tap("Theme", exact=True)
    tap("System", exact=True, last=True)

@step
def export_everything():
    open_app()
    settings()
    scroll_and_tap("Export everything to CSV")
    time.sleep(3)
    tap("SAVE", last=True)
    find("Spends exported")
    rows = shell("cat /sdcard/Download/mabele-*.csv /sdcard/Documents/mabele-*.csv", check=False)
    print("EXPORTED", rows[:600])
    assert "budget_start,date,amount" in rows and ",45," in rows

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
    tap("SAVE", last=True)
    find("Backup saved")
    print(shell("ls -la /sdcard/Download /sdcard/Documents", check=False))

@step
def two_phones():
    other = {"app": "mabele", "kind": "swap", "format": 1, "currency": "ZAR", "spends": [{
        "at": int(shell("date +%s").strip()) * 1000, "value": "10", "tag": "Petrol", "note": "", "refunded": "0",
        "isSpread": False,
    }]}
    with open("mabele-other.json", "w") as file:
        json.dump(other, file)
    adb("push", "mabele-other.json", "/sdcard/Download/mabele-other.json")
    open_app()
    wallet()
    scroll_and_tap("Two phones, one budget")
    shot("swap")
    tap("Send my spends")
    time.sleep(3)
    shot("swap_send")
    print("SCREEN swap send", texts())
    # The phone's own window for sending it
    assert not is_there("Send my spends"), "Nothing opened to send it with"
    back()
    tap("Open the other phone's file")
    time.sleep(3)
    shot("swap_pick")
    print("SCREEN swap pick", texts())
    tap("mabele-other", where=lambda n: "Preview" not in n.description)
    find("1 new spend.")
    shot("swap_found")
    print("SCREEN swap found", texts())
    tap("Add", exact=True)
    tap(find("Undo"))
    open_app()
    settled("185")

@step
def locked_backup():
    open_app()
    settings()
    scroll_and_tap("Lock backups with a password")
    typed("Password", "correcthorse", exact=True)
    typed("The same again", "correcthorse")
    shot("lock_backups")
    tap("Save", exact=True)
    time.sleep(1)
    scroll_and_tap("Back up", exact=True)
    time.sleep(3)
    tap("SAVE", last=True)
    find("Backup saved", timeout=30)
    newest = shell("ls -t /sdcard/Download/mabele-backup* /sdcard/Documents/mabele-backup*", check=False).split("\n")[0]
    text = shell(f"cat '{newest}'")
    assert '"locked"' in text and "Lunch" not in text, f"{newest} can be read by anyone"
    # Off again, so the next steps can read theirs
    scroll_and_tap("Lock backups with a password")

@step
def automatic_backups():
    open_app()
    settings()
    scroll_and_tap("Automatic backups")
    time.sleep(3)
    shot("auto_backup")
    tap("Documents", exact=True)
    tap("USE THIS FOLDER")
    tap("ALLOW", exact=True)
    find("Last saved")
    shot("auto_backup")
    saved = shell("ls /sdcard/Documents")
    assert ".json" in saved, f"Documents has {saved!r}"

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
    tap("Mabele extend")
    time.sleep(2)
    shot("widget_ask")
    print("SCREEN widget_ask", texts())
    tap("Add to home screen")
    home()
    try:
        # Android draws it in the background, and a slow phone takes its time
        find("185", timeout=60)
    finally:
        shot("widget")
    print("NODES widget", nodes())
    print("WM", [l[-200:] for l in adb("logcat", "-d", "-t", "4000").split("\n") if "WM-" in l or "Glance" in l][-8:])

def widget_page():
    """Which page is home depends on the launcher, so it looks on the next one and on the one before."""
    home()
    for start, end in ((900, 150), (150, 900), (150, 900)):
        if is_there("For today", timeout=8):
            return
        swipe(start, 1000, end, 1000)

@step
def square_widget():
    open_app()
    settings()
    scroll_and_tap("Home screen widgets")
    time.sleep(1.5)
    scroll_and_tap("Mabele today")
    time.sleep(2)
    tap("Add to home screen")
    home()
    try:
        # There's another one with the same amount, and only this one has real text
        stop = time.time() + 60
        while not [n for n in nodes() if n.kind == "TextView" and "185" in n.text]:
            assert time.time() < stop, f"No small widget: {texts()}"
            time.sleep(2)
    finally:
        shot("square_widget")
        print("SCREEN square widget", texts())

@step
def sideways():
    open_app()
    shell("settings put system accelerometer_rotation 0")
    shell("settings put system user_rotation 1")
    try:
        time.sleep(3)
        shot("sideways")
        print("SCREEN sideways", texts())
        find("185")
        for key in "35":
            tap(key, exact=True, where=lambda n: n.kind == "TextView")
        time.sleep(1)
        shot("sideways_typed")
        find("35", where=lambda n: n.kind == "EditText")
        tap("Save", exact=True)
        find("150")
        tap("All spends")
        time.sleep(1)
        shot("sideways_spends")
        print("SCREEN sideways spends", texts())
        back()
        tap("For today", exact=True)
        time.sleep(1)
        shot("sideways_budget")
        find("Budget", exact=True)
        back()
    finally:
        shell("settings put system user_rotation 0")
        time.sleep(3)
    open_app()
    settled("150")
    # Take it out again, for the steps after this one
    history()
    row = find("35", last=True)
    swipe(900, row.y, 100, row.y, 300)
    time.sleep(1)
    shot("after_sideways")
    open_app()
    settled("185")

@step
def on_a_tablet():
    shell("wm size 1600x2400")
    shell("wm density 320")
    try:
        open_app()
        time.sleep(3)
        shot("tablet")
        print("SCREEN tablet", texts())
        find("185")
        # The list is always there, next to the keypad
        find("Lunch", exact=True)
    finally:
        shell("wm size reset")
        shell("wm density reset")
        time.sleep(3)
    open_app()

@step
def hide_amounts():
    open_app()
    settings()
    scroll_and_tap("Hide amounts outside the app")
    time.sleep(2)
    widget_page()
    try:
        find("•••", timeout=60)
        assert not is_there("185"), "The amount is still on the widget"
    finally:
        shot("hidden_widget")
    shell("cmd statusbar expand-settings")
    time.sleep(3)
    shot("hidden_tile")
    assert not is_there("left today"), "The amount is still on the tile"
    shell("cmd statusbar collapse")
    open_app()
    # The app itself still shows it
    equal("185", today())
    settings()
    scroll_and_tap("Hide amounts outside the app")
    time.sleep(2)
    widget_page()
    find("185", timeout=60)

@step
def second_budget():
    open_app()
    wallet()
    scroll_and_tap("Your budgets")
    tap("Add a budget")
    time.sleep(1)
    typed("Name", "Holiday")
    typed("How much?", "700")
    shot("budget_add")
    tap("Save", exact=True)
    # 7 days, and the pill says which one it is
    find("Holiday", exact=True)
    find("100", exact=False)
    spend("30")
    find("70")
    shot("second_budget")
    print("SCREEN second budget", texts())
    # Still there after a restart
    open_app()
    tap("Holiday", exact=True)
    scroll_and_tap("Your budgets")
    shot("budgets")
    print("SCREEN budgets", texts())
    tap("Everyday", exact=True)
    time.sleep(3)
    find("185")
    # Close the holiday, so the rest goes on with one
    tap("Everyday", exact=True)
    scroll_and_tap("Your budgets")
    # The explanation above the list has a holiday in it too
    tap("Holiday", exact=True)
    # The list closes, and it has the same name in it as the pill
    time.sleep(3)
    tap("Holiday", exact=True)
    time.sleep(1)
    scroll_and_tap("Finish early")
    time.sleep(1)
    shot("budget_finish")
    print("SCREEN finish", texts())
    tap("Finish budget", exact=True)
    # The same again, without typing it
    find("700 for 7 days")
    tap("Close it and go to Everyday")
    settled("185")
    shot("back_to_one")

@step
def coming_up_widget():
    open_app()
    add_bill("Netflix", 100)
    tap("Save", exact=True)
    find("100 set aside")
    open_app()
    settings()
    scroll_and_tap("Home screen widgets")
    time.sleep(1.5)
    scroll_and_tap("Mabele coming up")
    time.sleep(2)
    tap("Add to home screen")
    try:
        home()
        if not is_there("Coming up", timeout=30):
            swipe(900, 1000, 150, 1000)
        find("Coming up", timeout=60)
        find("Netflix")
        find("Tomorrow")
        # Nothing in it yet, from the step with goals
        find("Laptop")
        find("0%")
    finally:
        shot("coming_up")
        print("SCREEN coming up", texts())
    open_app()
    wallet()
    scroll_and_tap("Bills and subscriptions")
    tap("Netflix", last=True)
    tap("Delete", exact=True)
    time.sleep(1)
    open_app()

@step
def lock():
    shell("svc power stayon true")
    shell("locksettings set-pin 1234")
    open_app()
    settings()
    scroll_and_tap("Lock the app")
    time.sleep(2)
    shot("lock_ask")
    shell("input text 1234")
    shell("input keyevent ENTER")
    time.sleep(2)
    shot("lock_on")
    try:
        open_app()
        time.sleep(2)
        shot("locked")
        assert not is_there("For today"), "It opened without asking"
        shell("input text 1234")
        shell("input keyevent ENTER")
        find("For today")
        settings()
        scroll_and_tap("Lock the app")
        time.sleep(2)
        shell("input text 1234")
        shell("input keyevent ENTER")
        time.sleep(1)
        open_app()
        find("For today")
    finally:
        shell("locksettings clear --old 1234")

@step
def new_day():
    set_clock((now() + timedelta(days=1)).replace(hour=9, minute=0))
    open_app()
    time.sleep(1)
    shot("new_day")
    print("SCREEN new_day", texts())
    tap("Split over the days left")
    time.sleep(1)
    shot("new_day_done")
    # 3,100 minus 45, 35, 20 and 25, over 9 days
    settled("331")

@step
def bill_tomorrow():
    add_bill("Rent", 90)
    tap("Save", exact=True)
    tap("Say when a bill goes off")
    time.sleep(1)
    shot("bill_reminder")
    open_app()
    # 90 over 9 days
    settled("321")
    wallet()
    scroll_and_tap("View analytics")
    find("90 set aside")
    time.sleep(1.5)
    shot("bill_in_summary")
    home()
    set_clock(now().replace(hour=17, minute=59, second=40))
    time.sleep(45)
    shell("cmd statusbar expand-notifications")
    try:
        find("Rent goes off tomorrow")
    finally:
        shot("bill_tomorrow")
        shell("cmd statusbar collapse")
    open_app()
    wallet()
    scroll_and_tap("Bills and subscriptions")
    tap("Rent", last=True)
    tap("Delete", exact=True)
    open_app()
    settled("331")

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
    # Straight from the notification, without opening the app
    tap("Log it", exact=True)
    time.sleep(1)
    shell("input text 35%staxi")
    shot("reply")
    tap("Send")
    find("for Taxi")
    # The tile in the same panel: 331 - 35
    find("296 left today")
    shot("replied")
    shell("cmd statusbar collapse")
    widget_page()
    try:
        # The widget was told too, without the app being opened
        find("296", timeout=60)
    finally:
        shot("widget_after_reply")

@step
def next_budget():
    # Closed, or it starts the next budget in the background and nobody sees the message
    shell(f"am force-stop {APP}")
    set_clock((now() + timedelta(days=9)).replace(hour=9, minute=0))
    open_app()
    time.sleep(1.5)
    shot("next_budget")
    print("SCREEN next_budget", texts())
    find("A new budget has started")
    settled("300")

@step
def past_budgets():
    open_app()
    wallet()
    scroll_and_tap("Past budgets")
    time.sleep(1)
    shot("past_budgets")
    find("Spent 160 of 3100")
    tap("Spent 160 of 3100")
    scroll_and_tap("Delete this budget")
    find("Its 5 spends go too")
    tap("Delete", exact=True)
    shot("deleted")
    tap(find("Undo"))
    open_app()
    wallet()
    scroll_and_tap("Past budgets")
    find("Spent 160 of 3100")

@step
def habits():
    open_app()
    spend("50")
    for _ in range(3):
        set_clock(now() + timedelta(days=1))
        open_app()
        time.sleep(1)
        tap("Split over the days left")
        time.sleep(1)
    wallet()
    scroll_and_tap("View analytics")
    time.sleep(1)
    shot("habits")
    # Three days in: 50 now, and 125 + 35 last time
    find("110 less than at this point last time")
    find("2 days without spending")

@step
def your_year():
    open_app()
    wallet()
    scroll_and_tap("Past budgets")
    time.sleep(1)
    tap("Your year")
    find("Where most of it went")
    shot("year")
    print("SCREEN year", texts())

@step
def sort_and_share():
    open_app()
    wallet()
    scroll_and_tap("Find a spend")
    tap("Lunch", exact=True)
    time.sleep(1)
    tap("Biggest first")
    time.sleep(1)
    shot("sorted")
    tap("Share", exact=True)
    time.sleep(2)
    shot("share_found")
    # The phone's own window for picking an app
    find("Lunch, 2 spends")
    back()

@step
def no_way_past_the_welcome():
    home()
    shell(f"pm clear {APP}")
    open_app()
    find("Set up a budget")
    # It isn't new to them
    assert not is_there("Mabele can do more now"), "It tells a new person what's new"
    # Leaves the app. It used to close the welcome, and then a spend was counted nowhere.
    back()
    time.sleep(1)
    open_app(fresh=False)
    find("Hello!")
    shot("welcome_after_back")
    tap("Set up a budget", last=True)
    time.sleep(4)
    find("finish date")
    for attempt in range(2):
        # The first one may only close the keyboard
        back()
        time.sleep(1)
        if is_there("Hello!"):
            break
    find("Hello!")
    shot("welcome_after_back_from_the_budget")
    print("SCREEN welcome", texts())

@step
def just_track():
    home()
    shell(f"pm clear {APP}")
    open_app()
    scroll_and_tap("Just track what I spend")
    time.sleep(3)
    find("Spent today")
    keys("45")
    save()
    find("45", where=lambda n: n.y < 400)
    spend("20", tag="Lunch")
    find("65", where=lambda n: n.y < 400)
    shot("just_track")
    tap("Spent today")
    find("65")
    find("Make it a budget")
    shot("just_track_wallet")
    print("SCREEN just track", texts())
    scroll_and_tap("Day by day")
    time.sleep(1)
    shot("just_track_days")
    print("SCREEN just track days", texts())
    home()
    shell("cmd statusbar expand-settings")
    find("spent today", timeout=30)
    shell("cmd statusbar collapse")

@step
def payday():
    open_app()
    tap("Spent today")
    find("Make it a budget")
    scroll_and_tap("Payday plan")
    # The text above it has the same words
    typed("What came in", "3100", exact=True)
    typed("Keep back for surprises", "100", exact=True)
    back()
    # 3100 - 100
    scroll_to("is for the days")
    shot("payday")
    print("SCREEN payday", texts())
    find("3000 is for the days")
    scroll_and_tap("Start this budget")
    time.sleep(3)
    # It's a real budget now, and what was tracked is in the past budgets
    find("For today", exact=True)
    shot("payday_started")
    print("SCREEN payday started", texts())

@step
def start_over_and_restore():
    home()
    shell(f"pm clear {APP}")
    open_app()
    tap("Restore a backup")
    time.sleep(3)
    shot("restore")
    # The picker opens where the automatic backups go
    tap("mabele-auto-", where=lambda n: "Preview" not in n.description)
    time.sleep(2)
    shot("restored")
    print("SCREEN restored", texts())
    find("Replace everything?")
    tap("Replace", exact=True)
    # It's from the first day, so the next budget starts again
    # Three days of 300 went by without spending, and 7 days are left of the 3000
    find("Get 429")
    tap("Split over the days left")
    settled("429")

@step
def day_ends_later():
    open_app()
    settings()
    scroll_and_tap("The day ends at")
    time.sleep(1)
    shot("day_end")
    print("SCREEN day end", texts())
    tap("3:00")
    # Half past one at night, and it's still the same day
    set_clock((now() + timedelta(days=1)).replace(hour=1, minute=30))
    open_app()
    settled("429")
    spend("29")
    settled("400")
    shot("night")
    print("SCREEN night", texts())
    # And now it isn't
    set_clock(now().replace(hour=3, minute=5))
    open_app()
    tap("Split over the days left")
    # 3000 - 29, over 6 days
    settled("495")
    shot("morning")

print("PHONE DONE", "all good" if not failed else f"failed: {failed}")
sys.exit(1 if failed else 0)
