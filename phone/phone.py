"""Drives an Android phone over adb, the way a person would. No libraries needed, except Pillow for screenshots."""
import base64, io, re, subprocess, time
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta

APP = "io.github.yushirm.mabele"
ACTIVITY = f"{APP}/com.danilkinkin.buckwheat.MainActivity"


def adb(*args, check=True, binary=False, timeout=120):
    done = subprocess.run(["adb", *args], capture_output=True, timeout=timeout)
    if check and done.returncode:
        raise RuntimeError(f"adb {' '.join(args)}: {done.stderr.decode()[:400]} {done.stdout.decode()[:400]}")
    return done.stdout if binary else done.stdout.decode(errors="replace")


def shell(command, **options):
    return adb("shell", command, **options)


class Node:
    def __init__(self, element):
        get = element.get
        self.text = plain(get("text") or "")
        self.description = plain(get("content-desc") or "")
        self.kind = (get("class") or "").split(".")[-1]
        self.checked = get("checked") == "true"
        self.checkable = get("checkable") == "true"
        self.enabled = get("enabled") == "true"
        self.password = get("password") == "true"
        self.package = get("package")
        self.bounds = left, top, right, bottom = [int(n) for n in re.findall(r"-?\d+", get("bounds"))]
        self.x, self.y = (left + right) // 2, (top + bottom) // 2

    def __repr__(self):
        return f"{self.kind} {self.text or self.description!r} {self.bounds}"


def plain(text):
    """R3 000, R3,000 and 3,000 all become 3000, because old versions had no currency at first."""
    text = re.sub(r"[\u00a0\u202f\u2009]", " ", text).replace("’", "'")
    text = re.sub(r"\bR(?=\d)", "", text)
    return re.sub(r"(?<=\d)[ ,](?=\d{3}(?!\d))", "", text)


fast = None


def screen():
    """What's on the screen, as XML. uiautomator2 is much quicker than asking adb each time."""
    global fast
    try:
        if fast is None:
            import uiautomator2
            fast = uiautomator2.connect()
            fast.settings["wait_timeout"] = 1
        return fast.dump_hierarchy()
    except Exception as problem:
        print(f"Reading the screen the slow way: {str(problem)[:200]}")
        fast = None
        return adb("exec-out", "uiautomator", "dump", "/dev/tty", check=False)


def nodes():
    """Everything on screen right now."""
    for attempt in range(6):
        out = screen()
        start, end = out.find("<"), out.rfind("</hierarchy>")
        if start >= 0 and end > 0:
            found = [Node(e) for e in ET.fromstring(out[start:end + 12]).iter("node")]
            # Without the clock and the battery
            found = [n for n in found if n.package != "com.android.systemui" or n.bounds[3] > 140]
            return [n for n in found if n.bounds[2] > n.bounds[0] and n.bounds[3] > n.bounds[1]]
        time.sleep(1)
    raise RuntimeError(f"Can't read the screen: {out[:300]}")


def texts():
    return [n.text or n.description for n in nodes() if n.text or n.description]


def matches(node, wanted, exact):
    if not wanted:
        return True
    return any(wanted == t if exact else wanted.lower() in t.lower() for t in (node.text, node.description) if t)


def find(wanted, exact=False, timeout=12, last=False, where=lambda n: True):
    """Waits until it's on screen."""
    stop = time.time() + timeout
    while True:
        seen = nodes()
        found = [n for n in seen if matches(n, wanted, exact) and where(n)]
        if found:
            return found[-1 if last else 0]
        if time.time() > stop:
            raise AssertionError(f"No {wanted!r} on screen. There is: {[n.text or n.description for n in seen if n.text or n.description]}")
        time.sleep(0.4)


def is_there(wanted, exact=False, timeout=1.5):
    try:
        return find(wanted, exact, timeout)
    except AssertionError:
        return None


def gone(wanted, exact=False, timeout=8):
    stop = time.time() + timeout
    while is_there(wanted, exact, timeout=0):
        if time.time() > stop:
            raise AssertionError(f"{wanted!r} is still on screen")
        time.sleep(0.4)


def tap(wanted, **options):
    node = wanted
    if not isinstance(wanted, Node):
        node = find(wanted, **options)
        # Things slide around, for example when the keyboard opens
        while True:
            time.sleep(0.4)
            again = find(wanted, **options)
            if again.bounds == node.bounds:
                break
            node = again
    shell(f"input tap {node.x} {node.y}")
    time.sleep(0.6)
    return node


def install(apk):
    # A phone that has just started can say yes and then forget about it
    for attempt in range(6):
        done = adb("install", "-r", apk, check=False)
        time.sleep(3)
        if "Success" in done and "package:" in shell(f"pm path {APP}", check=False):
            return
        print(f"Installing again: {done[:200]}")
        time.sleep(5)
    raise RuntimeError(f"Can't install {apk}")


def scroll_to(wanted, exact=False, tries=8):
    width, height = size()
    for _ in range(tries):
        node = is_there(wanted, exact, timeout=0.5)
        if node and node.bounds[3] < height - 60 and node.bounds[3] - node.bounds[1] > 20:
            return node
        swipe(width // 2, int(height * .72), width // 2, int(height * .42))
    return find(wanted, exact)


def swipe(x1, y1, x2, y2, ms=350):
    shell(f"input swipe {x1} {y1} {x2} {y2} {ms}")
    time.sleep(0.7)


def size():
    return [int(n) for n in re.findall(r"\d+", shell("wm size").strip().split("\n")[-1])]


def back():
    shell("input keyevent BACK")
    time.sleep(0.8)


def home():
    shell("input keyevent HOME")
    time.sleep(1)


def open_app(fresh=True):
    shell("cmd statusbar collapse")
    if fresh:
        shell("am force-stop com.google.android.documentsui")
        shell(f"am force-stop {APP}")
    shell(f"am start -W -n {ACTIVITY}")
    time.sleep(2)


def now():
    return datetime.strptime(shell("date '+%Y-%m-%d %H:%M:%S'").strip(), "%Y-%m-%d %H:%M:%S")


def set_clock(when):
    """Moves the phone's clock, to see another day."""
    shell("settings put global auto_time 0")
    shell(f"su 0 date {when:%m%d%H%M%Y.%S}")
    time.sleep(1.5)


def crashes():
    """Only Mabele's. Android itself sometimes crashes too while a slow phone starts."""
    log = adb("logcat", "-b", "crash", "-d", check=False)
    lines = [l for l in log.split("\n") if "AndroidRuntime" in l]
    starts = [i for i, l in enumerate(lines) if "FATAL EXCEPTION" in l] + [len(lines)]
    each = ["\n".join(lines[a:b]) for a, b in zip(starts, starts[1:])]
    return "\n".join(crash for crash in each if f"Process: {APP}" in crash)


def shot(name):
    """A screenshot in the log, because artifacts can't always be downloaded."""
    from PIL import Image
    picture = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p", binary=True))).convert("RGB")
    picture.thumbnail((540, 1200))
    out = io.BytesIO()
    picture.save(out, "JPEG", quality=62)
    data = base64.b64encode(out.getvalue()).decode()
    for i in range(0, len(data), 6000):
        print(f"SHOT:{name}:{i // 6000}:{data[i:i + 6000]}")
