# SPDX-License-Identifier: GPL-3.0-only
"""Lists setting explanations (texts ending in _sub) that may not fit on one line in a settings row, in any language.

    python tools/check_subtitles.py [limit-in-px]      (needs Pillow; Windows has the fonts)
"""
import importlib.util, os, sys
sys.stdout.reconfigure(encoding='utf-8')
from PIL import ImageFont

here = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location('strings', os.path.join(here, 'strings.py'))
strings = importlib.util.module_from_spec(spec); spec.loader.exec_module(strings)

FONTS = ['C:/Windows/Fonts/arial.ttf', '/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf', '/Library/Fonts/Arial.ttf']
path = next((f for f in FONTS if os.path.exists(f)), None)
if path is None:
    sys.exit('no font found')
FONT = ImageFont.truetype(path, 26)   # 13 sp at density 2, close to the TV's Roboto
LIMIT = float(sys.argv[1]) if len(sys.argv) > 1 else 700      # px available for a subtitle next to a value

bad = 0
for lang, texts, _ in strings.languages():
    for key in (k for k in strings.S if k.endswith('_sub')):
        w = FONT.getlength(texts[key])
        if w > LIMIT:
            bad += 1
            print(f'{int(w):4d}  {lang:5s} {key}: {texts[key]}')
print('all subtitles fit on one line' if not bad else f'{bad} subtitle(s) too long')
sys.exit(1 if bad else 0)
