# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Contact sheets of the rendered share images (SharePreviewRenderTest): one sheet per format and map choice in the
Sunset style, and one Night sheet. Requires Pillow.

    python3 make_sheets.py <rendered dir> <output dir>

Rendered file names: <style>-<format>-<map|nomap>-<sport>.png (1080 px wide).
"""
import os
import sys

from PIL import Image, ImageDraw, ImageFont

SPORTS = ['wakesurf', 'wakeboard', 'surf', 'kitesurf', 'windsurf', 'wingfoil', 'sup', 'waterski', 'pool',
          'open_water', 'run', 'trail', 'walk', 'hike', 'bike', 'strength', 'cardio',
          'alpine_ski', 'snowboard', 'ski_touring', 'xc_ski', 'xc_skate', 'snowshoe', 'ice_skate',
          'foil', 'skate', 'inline', 'scooter', 'tennis', 'padel', 'pickleball', 'badminton', 'table_tennis', 'squash',
          'track', 'treadmill', 'mtb', 'gravel', 'indoor_bike']
SHEETS = [
    ('story-map', 'sunset', 'story', 'map', 'Story 9:16 with map, Sunset'),
    ('story-nomap', 'sunset', 'story', 'nomap', 'Story 9:16 without map, Sunset'),
    ('post-map', 'sunset', 'post', 'map', 'Post 4:5 with map, Sunset'),
    ('post-nomap', 'sunset', 'post', 'nomap', 'Post 4:5 without map, Sunset'),
    ('night', 'night', 'post', 'nomap', 'Post 4:5 without map, Night'),
    ('surfmode', 'surfmode', 'post', 'nomap', 'Post 4:5 without map, Surf mode (the snow sports\' tropical twist)'),
]
THUMB_W = 300
COLS = 6
FONT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../android/app/src/main/res/font/roboto_flex.ttf')


def sheet(src, style, fmt, mp, title):
    prefix = '%s-%s-%s-' % (style, fmt, mp)
    found = sorted(f[len(prefix):-4] for f in os.listdir(src) if f.startswith(prefix) and f.endswith('.png'))
    order = SPORTS + [s for s in found if s not in SPORTS]
    files = [(s, os.path.join(src, prefix + s + '.png')) for s in order]
    files = [(s, f) for s, f in files if os.path.exists(f)]
    if not files:
        return None
    first = Image.open(files[0][1])
    th = int(THUMB_W * first.height / first.width)
    pad, lab, head = 16, 30, 56
    rows = (len(files) + COLS - 1) // COLS
    img = Image.new('RGB', (pad + COLS * (THUMB_W + pad), head + rows * (lab + th + pad)), (0xF7, 0xFA, 0xF9))
    d = ImageDraw.Draw(img)
    try:
        big, small = ImageFont.truetype(FONT, 24), ImageFont.truetype(FONT, 18)
    except OSError:
        big = small = ImageFont.load_default()
    d.text((pad, 14), title + ' (rendered by the app code, synthetic data)', fill='#171D1C', font=big)
    for i, (sport, path) in enumerate(files):
        x = pad + (i % COLS) * (THUMB_W + pad)
        y = head + (i // COLS) * (lab + th + pad)
        d.text((x, y + 4), sport, fill='#3F4947', font=small)
        im = Image.open(path).convert('RGB').resize((THUMB_W, th), Image.LANCZOS)
        img.paste(im, (x, y + lab))
    return img


def main(src, out):
    os.makedirs(out, exist_ok=True)
    for name, style, fmt, mp, title in SHEETS:
        img = sheet(src, style, fmt, mp, title)
        if img is not None:
            path = os.path.join(out, name + '.png')
            img.save(path, optimize=True)
            print('wrote', path)


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
