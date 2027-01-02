"""Makes the pictures for the README and the releases page.

    python3 docs/images/make.py <folder with the screenshots from the phone job>

Needs Pillow and Playwright with Chrome. The screenshots are 540 by 1200, and are named after the
steps in phone/journey.py.
"""
import base64
import io
import random
import sys
from pathlib import Path

from PIL import Image
from playwright.sync_api import sync_playwright

HERE = Path(__file__).parent
SHOTS = Path(sys.argv[1])
FONT = HERE.parent.parent / "app/src/main/assets/font/manrope_variable.ttf"

# Brick and grain are the icon's. The others are what the app itself turns when you use it.
BRICK, GRAIN = "#A63D1E", "#FFF1DC"
LIME, PINK, GREEN, BLUE = "#D5E841", "#FFD3F8", "#0B4A30", "#BFCBFF"


def data(path, kind):
    return f"data:{kind};base64,{base64.b64encode(Path(path).read_bytes()).decode()}"


def phone(name, x, y, width, turn=0):
    return f"""<div class="phone" style="left:{x}px;top:{y}px;width:{width}px;transform:rotate({turn}deg);
      border-radius:{width * .125}px;padding:{width * .026}px">
      <img src="{data(SHOTS / (name + '.jpg'), 'image/jpeg')}" style="border-radius:{width * .1}px"></div>"""


# Grains in every row of a head of sorghum, like in the icon
ROWS = [1, 2, 3, 4, 3, 4, 3, 4, 3, 2]
GRAINS = sum(ROWS)


def stalk(x, ground, height, size, left, colour, eaten, lean=0):
    """One day. [left] is how many of its grains are still there, and the top ones go first."""
    step, rise = size * 1.14, size * .98
    top = ground - height
    parts, count = [], 0
    for row, grains in enumerate(ROWS):
        for i in range(grains):
            gone = count < GRAINS - left
            cx, cy = x + (i - (grains - 1) / 2) * step, top + row * rise
            parts.append(
                f'<circle cx="{cx:.1f}" cy="{cy:.1f}" r="{size * (.5 if not gone else .4):.1f}" '
                + (f'fill="none" stroke="{eaten}" stroke-width="{size * .1:.1f}"/>' if gone else f'fill="{colour}"/>')
            )
            count += 1
    base = top + len(ROWS) * rise
    w = size * .3
    parts.append(f'<path d="M{x - w} {base - size * .2}L{x + w} {base - size * .2}L{x + w} {ground + 9}L{x - w} {ground + 9}z" fill="{colour}"/>')
    for side, at in ((1, .5), (-1, .68)):
        y = base + (ground - base) * at
        r = size * 4.1 * side
        parts.append(
            f'<path d="M{x} {y}C{x + r * .12} {y - size * 2.6} {x + r * .5} {y - size * 3.4} {x + r} {y - size * 2.3}'
            f'C{x + r * .62} {y - size * 2.1} {x + r * .3} {y - size * 1.1} {x} {y}z" fill="{colour}"/>'
        )
    return f'<g transform="rotate({lean} {x} {ground})">{"".join(parts)}</g>'


def field(width, ground, size, first, gap, days, today):
    """The days of a budget. What isn't eaten today goes to the days after, so those stand a bit taller."""
    random.seed(4)
    eaten = [GRAINS, GRAINS - 9, GRAINS - 4]
    out = []
    for day in range(days):
        past = day < today
        gone = eaten[day % 3] if past else (11 if day == today else 0)
        out.append(stalk(
            first + day * gap, ground, size * (15.5 + random.random() * 2.4 + (1.4 if day > today else 0)), size,
            GRAINS - gone,
            LIME if day == today else GRAIN,
            "#D98B6C" if past else (LIME if day == today else GRAIN),
            lean=random.uniform(-2.2, 2.2),
        ))
    return "".join(out)


def page(width, height, colour, body, radius=44):
    return width, height, f"""<style>
      @font-face {{ font-family: Manrope; src: url({data(FONT, 'font/ttf')}); font-weight: 200 800 }}
      * {{ box-sizing: border-box; margin: 0 }}
      body {{ width: {width}px; height: {height}px; background: transparent; font-family: Manrope }}
      main {{ position: relative; width: 100%; height: 100%; overflow: hidden; border-radius: {radius}px; background: {colour} }}
      svg {{ position: absolute; inset: 0 }}
      .phone {{ position: absolute; background: #0c0a10 }}
      .phone img {{ display: block; width: 100% }}
      h1 {{ position: absolute; font-weight: 800; letter-spacing: -.045em; line-height: .98; color: {GRAIN} }}
      p {{ position: absolute; font-weight: 600; letter-spacing: -.02em; color: {GRAIN} }}
    </style><main>{body}</main>"""


def pair(colour, left, right, height=920, width=590):
    """Two screens, big enough to read on a phone. Each is (name, top): a negative top shows its lower half."""
    gap = (1600 - 2 * width) / 3
    return page(1600, height, colour, "".join(
        phone(name, gap + i * (width + gap), top, width) for i, (name, top) in enumerate((left, right))
    ))


def svg(width, height, inside):
    return f'<svg width="{width}" height="{height}" viewBox="0 0 {width} {height}">{inside}</svg>'


PICTURES = {
    "hero": page(1600, 1000, BRICK, svg(1600, 1000, field(1600, 1000, 25, 62, 148, 11, 3))
        + '<h1 style="left:84px;top:92px;font-size:136px">Can I spend<br>this money<br>today?</h1>'
        + phone("last_time", 1056, 88, 430)),
    "today": pair(LIME, ("can_i_buy", 84), ("new_day", -236)),
    "aside": pair(PINK, ("bills", 84), ("goals", 84)),
    "shop": pair(BRICK, ("basket", 84), ("cheaper", -420)),
    "back": pair(GREEN, ("analytics", 84), ("year", 84)),
    "outside": pair(BLUE, ("coming_up", 84), ("tile", 84)),
    "budgets": pair(PINK, ("second_budget", 84), ("budgets", 84)),
    "check": pair(GREEN, ("bank", 84), ("several", 84)),
    "details": pair(LIME, ("details", 84), ("slip", 84)),
    "release": page(1600, 560, BRICK, svg(1600, 560, field(1600, 560, 17, 46, 101, 16, 5))
        + '<h1 style="left:84px;top:64px;font-size:120px">Mabele</h1>'),
    "download": page(640, 136, LIME, '<p style="inset:0;text-align:center;line-height:132px;font-size:46px;font-weight:800;color:#2A0F08">'
        "Download for Android</p>", radius=68),
    "social": page(1280, 640, BRICK, svg(1280, 640, field(1280, 640, 18, 50, 118, 11, 3))
        + '<h1 style="left:64px;top:60px;font-size:92px">Can I spend<br>this money<br>today?</h1>'
        + phone("last_time", 850, 60, 330), radius=0),
}

with sync_playwright() as p:
    browser = p.chromium.launch(channel="chrome")
    for name, (width, height, html) in PICTURES.items():
        tab = browser.new_page(viewport={"width": width, "height": height}, device_scale_factor=1)
        tab.set_content(html)
        tab.evaluate("document.fonts.ready")
        tab.wait_for_timeout(300)
        picture = Image.open(io.BytesIO(tab.screenshot(omit_background=True)))
        if name == "social":
            picture.convert("RGB").save(HERE / "social.png", optimize=True)
        else:
            picture.save(HERE / f"{name}.webp", quality=90, method=6)
        tab.close()
    browser.close()
