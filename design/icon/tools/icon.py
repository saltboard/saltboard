# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""App icon "Wave & crossed boards": writes the three 108 x 108 adaptive-icon layers as SVG.

A curling barrel wave over two crossed wakesurf boards, painted flat (one fill per shape, no gradients, glows,
shadows or translucent highlights) to match the app's Material 3 Expressive surfaces.

Usage: python3 icon.py [out dir, default ../src]   -> background.svg, foreground.svg, monochrome.svg
"""
import os
import sys

from shapely.ops import unary_union

from compose import boards_layers, build, mono_cut
from geometry import P, safe_radius, save

HERE = os.path.dirname(os.path.abspath(__file__))

# Flat palette. `preview.py` prints the contrast of each colour against BG: the key shapes (wave, lip, both decks,
# stringers) are >= 3:1 (WCAG non-text); the tube is a tonal accent inside the wave, which has its own outline.
BG = '#0C5272'          # deep ocean teal, as light as the coral board's contrast allows
WAVE = '#35C9D3'        # wave body, aqua
LIP = '#B5F5EC'         # lip / crest band, pale aqua
TUBE = '#062A44'        # inside of the barrel, one tone darker than the background
SURF = '#FFFFFF'        # whitewater line, fully opaque
AMBER = '#FFB23F'
CORAL = '#FF6B5B'
STRINGER = '#FFF6E6'

PALETTE = dict(BG=BG, WAVE=WAVE, LIP=LIP, TUBE=TUBE, SURF=SURF, AMBER=AMBER, CORAL=CORAL, STRINGER=STRINGER)

# Composition: the wave is the hero; the boards are smaller, slim and finless, low enough that the wave and the X
# do not crowd each other. The whole group is centred by its bounding box.
COMPOSITION = dict(ws=1.05, wy=22, by=70, ang=-38, L=38, Wb=38 * 0.26)

SAFE_R = 32.6   # dp: colour art inside the 66 dp safe zone
# Radius (dp) the themed-icon art is fitted into: a themed icon is a glyph on a tinted disc, and at the full safe
# zone it crowds the circle mask.
MONO_R = 27.0


def geometry(r=SAFE_R):
    """The composition fitted into a circle of radius r."""
    return build(r=r, **COMPOSITION)


def write(out_dir):
    g = geometry()
    fills = dict(deck_A=AMBER, deck_B=CORAL, stringer=STRINGER)
    clip = g['sil'].buffer(1.2, quad_segs=12)
    fg = [P(x, f) for x, f in boards_layers(g, fills, clip=clip)]
    fg += [P(g['sil'], WAVE), P(g['foam'], LIP), P(g['tube'], TUBE), P(g['surf'], SURF)]
    bg = f'<rect width="108" height="108" fill="{BG}"/>'
    # Themed icon: one colour, overlaps and the tube/stringers cut out as gaps, drawn smaller.
    mono = mono_cut(geometry(MONO_R), gap=1.4)
    save(out_dir, 'background', bg)
    save(out_dir, 'foreground', ''.join(fg))
    save(out_dir, 'monochrome', P(mono, '#FFFFFF'))
    return safe_radius(unary_union(list(g.values()))), safe_radius(mono)


if __name__ == '__main__':
    r_fg, r_mono = write(sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, '..', 'src'))
    print('safe radius %.2f dp (foreground), %.2f dp (monochrome); limit 33' % (r_fg, r_mono))
