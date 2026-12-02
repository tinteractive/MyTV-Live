# SPDX-License-Identifier: GPL-3.0-only
"""Draws docs/screenshots/banner.png, the picture at the top of the README: the app's mark and name on its dark tile.

    python tools/banner.py

Needs Pillow. The mark is the launcher icon's: a screen with a play triangle and the red live dot on its corner.
"""
import os
from PIL import Image, ImageDraw, ImageFont

W, H, S = 1280, 360, 3                      # drawn three times as large, then scaled down for smooth edges
BG, WHITE, RED = (20, 23, 27), (255, 255, 255), (255, 69, 58)


def font(size):
    for path in ('C:/Windows/Fonts/arialbd.ttf', '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf', '/Library/Fonts/Arial Bold.ttf'):
        if os.path.isfile(path):
            return ImageFont.truetype(path, size)
    return ImageFont.load_default()


def mark(d, x, y, u):
    """The mark on a 100-unit grid at (x, y), one unit = u pixels."""
    def p(a, b):
        return (x + a * u, y + b * u)
    d.rounded_rectangle([p(18, 27), p(82, 71)], radius=9 * u, outline=WHITE, width=round(6 * u))
    d.polygon([p(44, 39.5), p(44, 58.5), p(60, 49)], fill=WHITE)
    d.line([p(38, 82), p(62, 82)], fill=WHITE, width=round(6 * u))
    for end in (38, 62):
        d.ellipse([p(end - 3, 79), p(end + 3, 85)], fill=WHITE)
    d.ellipse([p(71, 16), p(93, 38)], fill=BG)
    d.ellipse([p(75, 20), p(89, 34)], fill=RED)


def main():
    im = Image.new('RGB', (W * S, H * S), BG)
    d = ImageDraw.Draw(im)
    u = 2.2 * S
    title = font(92 * S)
    line = font(30 * S)
    text = 'MyTV Live'
    tw = d.textlength(text, font=title)
    total = 100 * u + 36 * S + tw
    x = (W * S - total) / 2
    mark(d, x, (H * S - 100 * u) / 2 - 4 * S, u)
    tx = x + 100 * u + 36 * S
    d.text((tx, H * S / 2 - 78 * S), text, font=title, fill=WHITE)
    d.text((tx + 4 * S, H * S / 2 + 34 * S), 'Your own IPTV subscription, calm and clear', font=line, fill=(163, 170, 180))
    out = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'docs', 'screenshots', 'banner.png')
    os.makedirs(os.path.dirname(out), exist_ok=True)
    im.resize((W, H), Image.LANCZOS).save(out, optimize=True)
    print(os.path.normpath(out))


if __name__ == '__main__':
    main()
