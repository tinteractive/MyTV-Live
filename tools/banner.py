# SPDX-License-Identifier: GPL-3.0-only
"""Draws the app's logo: the launcher icon, the banner on the TV's home screen and the picture at the top of the README.

    python tools/banner.py [Inter.ttf]

Needs Pillow. The mark is a play triangle that broadcasts: two red waves stand for the live stream. The name is set in
Inter when its variable font file is given (https://github.com/google/fonts/tree/main/ofl/inter), otherwise in the
system's bold font.
"""
import math
import os
import sys
from PIL import Image, ImageDraw, ImageFont

S = 8                                       # drawn eight times as large, then scaled down for smooth edges
BG, WHITE, RED, GREY = (20, 23, 27), (255, 255, 255), (255, 69, 58), (163, 170, 180)
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
INTER = sys.argv[1] if len(sys.argv) > 1 else None

# The mark on a 96-unit grid: what is drawn lies between x 15 and 81, around the middle line y 48.
MARK_LEFT, MARK_RIGHT, MARK_MID = 15, 81, 48
TRIANGLE = ((18, 28), (50, 48), (18, 68))
WAVES, WAVE_CENTRE, WAVE_HALF_ANGLE, STROKE = (30, 42), (36, 48), 35, 6


def font(size, weight):
    """The name's font: Inter at [weight] when given, else the system's bold font."""
    if INTER:
        f = ImageFont.truetype(INTER, size)
        axes = {a['name'] if isinstance(a['name'], str) else a['name'].decode(): a for a in f.get_variation_axes()}
        f.set_variation_by_axes([weight if 'eight' in name else a['maximum'] for name, a in axes.items()])
        return f
    for path in ('C:/Windows/Fonts/arialbd.ttf', '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf', '/Library/Fonts/Arial Bold.ttf'):
        if os.path.isfile(path):
            return ImageFont.truetype(path, size)
    return ImageFont.load_default()


def mark(d, x, y, u):
    """The mark at (x, y), one unit = u pixels."""
    def p(a, b):
        return (x + a * u, y + b * u)

    def dot(a, b, r, fill):
        d.ellipse([p(a - r, b - r), p(a + r, b + r)], fill=fill)

    half = STROKE / 2
    d.polygon([p(*c) for c in TRIANGLE], fill=WHITE)
    for i, c in enumerate(TRIANGLE):                    # rounded corners: a round line along every side
        d.line([p(*c), p(*TRIANGLE[(i + 1) % 3])], fill=WHITE, width=round(STROKE * u))
        dot(c[0], c[1], half, WHITE)
    cx, cy = WAVE_CENTRE
    for r in WAVES:
        d.arc([p(cx - r - half, cy - r - half), p(cx + r + half, cy + r + half)], -WAVE_HALF_ANGLE, WAVE_HALF_ANGLE, fill=RED, width=round(STROKE * u))
        for sign in (-1, 1):
            a = math.radians(sign * WAVE_HALF_ANGLE)
            dot(cx + r * math.cos(a), cy + r * math.sin(a), half, RED)


def name(d, x, mid, size):
    """"MyTV Live" from x, its capitals centred on mid: MyTV heavy, Live lighter. Returns where it ends."""
    heavy, light = font(size, 800), font(size, 500)
    base = mid - heavy.getbbox('M', anchor='ls')[1] / 2
    d.text((x, base), 'MyTV', font=heavy, fill=WHITE, anchor='ls')
    x += d.textlength('MyTV ', font=heavy)
    d.text((x, base), 'Live', font=light, fill=WHITE, anchor='ls')
    return x + d.textlength('Live', font=light)


def name_width(size):
    d = ImageDraw.Draw(Image.new('RGB', (1, 1)))
    return d.textlength('MyTV ', font=font(size, 800)) + d.textlength('Live', font=font(size, 500))


def save(im, size, *path):
    out = os.path.join(ROOT, *path)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    im.resize(size, Image.LANCZOS).save(out, optimize=True)
    print(os.path.normpath(out))


def lockup(w, h, u, text, gap, below=None):
    """The mark and the name side by side, centred in w x h; [below] is a line under the name."""
    im = Image.new('RGB', (w * S, h * S), BG)
    d = ImageDraw.Draw(im)
    u, text, gap = u * S, text * S, gap * S
    total = (MARK_RIGHT - MARK_LEFT) * u + gap + name_width(text)
    x = (w * S - total) / 2
    mid = h * S / 2 - (text * 0.16 if below else 0)
    mark(d, x - MARK_LEFT * u, mid - MARK_MID * u, u)
    tx = x + (MARK_RIGHT - MARK_LEFT) * u + gap
    name(d, tx, mid, text)
    if below:
        d.text((tx + 0.03 * text, mid + text * 0.96), below, font=font(round(text * 0.33), 500), fill=GREY, anchor='ls')
    return im


def main():
    icon = Image.new('RGB', (96 * S, 96 * S), BG)
    mark(ImageDraw.Draw(icon), 0, 0, S)
    save(icon, (96, 96), 'android', 'app', 'src', 'main', 'res', 'mipmap-xhdpi', 'ic_launcher.png')
    save(lockup(320, 180, 1.05, 31, 16), (320, 180), 'android', 'app', 'src', 'main', 'res', 'drawable-xhdpi', 'banner.png')
    save(lockup(1280, 360, 2.3, 92, 44, 'Your own IPTV subscription, calm and clear'), (1280, 360), 'docs', 'screenshots', 'banner.png')


if __name__ == '__main__':
    main()
