# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The app's band paint and layout rules, ported for the previews (keep in step with CardWaveLayout.kt and
CardBandLayout.kt; the app's unit tests are the reference)."""
import math

# ---- card wave (CardWaveLayout.kt)
WAVE_LAYERS = [(0.36, 0.24, 0.70, 0.6), (0.56, 0.20, 0.52, 2.4), (0.76, 0.15, 0.38, 4.3)]
HARMONIC = 0.3
TARGETS_LIGHT = [1.15, 1.38, 1.70]
TARGETS_DARK = [1.20, 1.45, 1.80]
FOAM_TARGET_DARK = 2.2
FOAM_WHITE_LIGHT = 0.55
CLEARANCE = 6.0

# ---- sport band (CardBandLayout.kt)
BAND_RATIO, BAND_MIN, BAND_MAX = 0.13, 46.0, 60.0
WATER_FRACTION = 0.46
SIDE = 12.0  # dp the group keeps from the card edges
INK_ON_FRONT = 3.1
INK_GREY = 0.35
ACCENT_LIGHT, ACCENT_DARK = 3.4, 3.6


def band_height(width):
    return min(max(width * BAND_RATIO, BAND_MIN), BAND_MAX)


def wave_y(layer, x, width):
    base, amp, lam, ph = layer
    t = 2 * math.pi * x / (lam * width) + ph
    return base - amp * (math.cos(t) + HARMONIC * math.cos(2 * t))


def _lin(c):
    s = c / 255
    return s / 12.92 if s <= 0.04045 else ((s + 0.055) / 1.055) ** 2.4


def _srgb(x):
    x = min(max(x, 0.0), 1.0)
    s = x * 12.92 if x <= 0.0031308 else 1.055 * x ** (1 / 2.4) - 0.055
    return min(max(round(s * 255), 0), 255)


def rgb(h):
    h = h.lstrip('#')
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def lum(c):
    r, g, b = (_lin(v) for v in c)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def contrast(a, b):
    la, lb = lum(a), lum(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)


def tone(src, card, target, lighter, fallback):
    if lum(src) < 0.002:
        src = fallback
    lc = lum(card)
    goal = target * (lc + 0.05) - 0.05 if lighter else (lc + 0.05) / target - 0.05
    ch = [_lin(v) for v in src]

    def scaled(k):
        return tuple(_srgb(c * k) for c in ch)

    lo, hi = 0.0, 1.0
    while lum(scaled(hi)) < goal and hi < 1e4:
        hi *= 2
    for _ in range(40):
        mid = (lo + hi) / 2
        if lum(scaled(mid)) < goal:
            lo = mid
        else:
            hi = mid
    return scaled(hi)


def blend(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def reach(c, card, target, lighter):
    """tone() can stall when a channel clips; then blend towards white / black until the target is met."""
    end = (255, 255, 255) if lighter else (0, 0, 0)
    t = 0.0
    out = c
    while contrast(out, card) < target and t < 1.0:
        t += 0.02
        out = blend(c, end, t)
    return out


def colors(s, dark):
    """Role -> RGB for scheme s (dict of hex roles)."""
    card = rgb(s['card'])
    targets = TARGETS_DARK if dark else TARGETS_LIGHT
    srcs = [s['tertiaryContainer'], s['primaryContainer'], s['primaryContainer']]
    layers = [tone(rgb(x), card, t, dark, rgb(s['primary'])) for x, t in zip(srcs, targets)]
    if dark:
        foam = tone(blend(layers[2], rgb(s['primary']), 0.5), card, FOAM_TARGET_DARK, True, rgb(s['primary']))
    else:
        foam = blend(layers[2], (255, 255, 255), FOAM_WHITE_LIGHT)
    acc_t = ACCENT_DARK if dark else ACCENT_LIGHT
    # the ink: a deeper (light) / lighter (dark) shade of the front wave, a third grey, 3.1:1 against the front
    src = blend(layers[2], (128, 128, 128), INK_GREY)
    ink = reach(tone(src, layers[2], INK_ON_FRONT, dark, rgb(s['primary'])), layers[2], INK_ON_FRONT, dark)
    acc = reach(tone(rgb(s['tertiary']), card, acc_t, dark, rgb(s['primary'])), card, acc_t, dark)
    return dict(Back=layers[0], Middle=layers[1], Front=layers[2], Foam=foam, Ink=ink, Accent=acc)


SCHEMES = {
    'light': dict(card='#F1F4F3', primary='#006B5F', primaryContainer='#74F8E5', tertiaryContainer='#CCE5FF',
                  tertiary='#456179', surface='#F7FAF9', tile='#E5EAE8', on='#171D1C', onv='#3F4947'),
    'dark': dict(card='#1A2322', primary='#53DBC9', primaryContainer='#00574D', tertiaryContainer='#2D4961',
                 tertiary='#ADCAE6', surface='#0E1514', tile='#252F2E', on='#DEE4E2', onv='#BEC9C5'),
}


# ---- list-row wave (CardWaveLayout.kt cardWaveRowColors)
ROW_RATIO, ROW_MIN, ROW_MAX = 0.03, 10.0, 12.0
ROW_TARGETS_LIGHT, ROW_TARGETS_DARK = [1.10, 1.22], [1.14, 1.30]
ROW_LAYERS = [WAVE_LAYERS[0], WAVE_LAYERS[2]]


def row_height(width):
    return min(max(width * ROW_RATIO, ROW_MIN), ROW_MAX)


def _alpha_for(base, over, ref, target):
    if contrast(blend(base, over, 1.0), ref) < target:
        return 1.0
    lo, hi = 0.0, 1.0
    for _ in range(30):
        mid = (lo + hi) / 2
        if contrast(tuple(round(x + (y - x) * mid) for x, y in zip(base, over)), ref) < target:
            lo = mid
        else:
            hi = mid
    return hi


def row_colors(s, dark):
    """[(rgb, alpha) back, (rgb, alpha) front] drawn over the row."""
    c = colors(s, dark)
    card = rgb(s['card'])
    t = ROW_TARGETS_DARK if dark else ROW_TARGETS_LIGHT
    ab = _alpha_for(card, c['Back'], card, t[0])
    under = tuple(round(x + (y - x) * ab) for x, y in zip(card, c['Back']))
    af = _alpha_for(under, c['Front'], card, t[1])
    return [(c['Back'], ab), (c['Front'], af)]
