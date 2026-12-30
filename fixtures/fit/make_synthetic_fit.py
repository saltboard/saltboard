# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Write the synthetic FIT fixtures used by the unit tests (FitRunsTest, FitLapsTest).

Output: android/app/src/test/resources/fixtures/fit_wakesurf_synthetic.zip with one entry, `synthetic.fit`, shaped like
a Garmin download (zip with a .fit inside). Everything in it is made up: a fenix 8 (garmin_product 4536)
"recording" a wakesurf session on 2 Mar 2031 on a loop in the open Indian Ocean (around 31.5 S, 62.5 E),
with five surf_active splits (runs), one interval split that is not a run, a split_summary, an HRM as a second
device and one record per second. Run 2 has no GPS for its first 4 seconds (heart rate only).

fit_wakesurf_part2_synthetic.zip and fit_wakesurf_part3_synthetic.zip are the next two sessions of the same outing,
with four runs each on the same loop shifted by about a kilometer, for the share image of joined sessions.

fit_wakesurf_town_synthetic.zip has the runs of the first session on a drawn track off an invented town; design/town/make.py
writes it with `wakesurf` of this script.

Messages: file_id, device_info x2, record, split, split_summary (FIT protocol 2.0, little-endian, CRCs set).

Laps fixtures (docs/ux-activity-extras.md 2), all made up, in the same open-sea area:
- fit_run_laps_synthetic.zip: a run with 8 auto laps of 1 km plus a 40 m stub (lap_trigger distance), records
  with distance and altitude; lap 8 is the fastest.
- fit_hike_synthetic.zip: a hike with one lap only and 3.38 km of records climbing and descending, so the app
  computes per-km splits (3 full km + a 380 m last split).
- fit_pool_synthetic.zip: a 25 m pool swim, 3 intervals of 4 lengths with rest laps between them, an idle
  length inside the rest laps, session.pool_length and session.pool_length_unit = 0 (metric).
- fit_pool_yards_synthetic.zip: the same shape in a 25 yd pool (22.86 m): 3 intervals of 100 yd (91.44 m) in 100,
  99 and 97 s, session.pool_length_unit = 1 (statute).
- fit_workout_synthetic.zip: a structured run workout (warm-up, 2 x (run 400 m + recover), cool-down) with
  named workout_step messages and lap.wkt_step_index.
- fit_walk_laps_synthetic.zip: a walk with 3 laps whose `timestamp` is the session start in every lap (as a
  real watch wrote it), so lap windows must come from start_time + total_elapsed_time. Lap 1 starts at the
  session start; lap 2 has a 120 s pause (no records, elapsed > timer) and a minute of invalid altitude (swings
  between -100 and -300 m and one raw 0 = -500 m) for which the watch summed a lap ascent of 900 m.
- fit_walk_indoor_synthetic.zip: a walk with 4 manual laps of 600 s and 750 m, as when part of a walk is indoors:
  lap 1 outdoors with a fix every second, lap 2 indoors without any position (the watch still counts distance), lap
  3 indoors with only 3 positions drifting around the building (at 1300, 1500 and 1700 s), lap 4 outdoors again,
  starting where lap 1 ended. Lap boundaries carry no position, so no lap borrows a point of its neighbour.
- fit_rowing_laps_synthetic.zip: an indoor rowing session (sport rowing, sub-sport indoor_rowing) without records
  or GPS, with 4 auto laps of 500 m (splits 2:08, 2:04, 2:02, 1:59; lap 4 is the fastest) and a last lap of 300 m
  in 72 s (lap_trigger distance).
Activities of the QA screenshots (android/docs/qa-screenshots.md) with the numbers of an ordinary amateur; the totals
printed for them are those of FILE_TOTALS in SyntheticActivities.kt:
- fit_run_5k_synthetic.zip: a run of 5.23 km in 29:46 with 5 auto laps of 1 km (5:28 to 5:52 /km) and a last lap of
  230 m.
- fit_ride_synthetic.zip: a road ride of 30 km over four low hills with two laps of 15 km, a 60 s timer pause between
  them, speed, cadence and heart rate that follow the hills, and the watch's time in zones.
- fit_pool_1500_synthetic.zip: 1,500 m in a 25 m pool, 10 intervals of 6 lengths at about 2:00 /100 m, 22 s of rest
  between them.
Charts and zones fixture (docs/ux-activity-extras.md 4), made up like the others:
- fit_run_charts_synthetic.zip: a 20-minute run at 3 m/s with a 60 s timer pause (event stop/start at 600/660 s,
  no records in between), one GPS speed spike (30 m/s at 100 s), cadence 85.5 rpm (cadence 85 + fractional 64/128),
  altitude climbing 1 m per 20 s, heart rate in steps through zones 1 to 5, two laps (before and after the pause),
  user_profile and zones_target max heart rate, and the session's time_in_zone with array fields
  (hr_zone_high_boundary 100/120/140/160/175/190, time_in_hr_zone 0/300/300/240/180/120 s).
Run: python3 fixtures/fit/make_synthetic_fit.py [function ...]   (prints the values the tests assert; with names,
only those fixtures are rewritten, e.g. `run_charts`)
"""

from __future__ import annotations

import io
import math
import random
import struct
import zipfile
from datetime import datetime, timezone
from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / "android/app/src/test/resources/fixtures/fit_wakesurf_synthetic.zip"
FIT_EPOCH = 631_065_600


def fictional_start(name: str, day: int) -> int:
    """Start of a made-up session in the fictional fixture period (March 2031, docs: fixtures are synthetic):
    2031-03-<day> at a random minute between 05:00 and 17:59 UTC, seeded by the fixture's name so every run
    (and every subset given on the command line) writes the same bytes."""
    midnight = int(datetime(2031, 3, day, tzinfo=timezone.utc).timestamp())
    return midnight + random.Random(f"saltboard-fit-{name}").randrange(5 * 60, 18 * 60) * 60


# Zip entry time of every fixture (metadata only).
ZIP_TIME = (2031, 3, 9, 8, 0, 0)

SESSION_START = fictional_start("wakesurf", 2)
CENTER = (-31.5, 62.5)

# (distance m, elapsed s, max speed m/s, kcal, base HR) per run.
RUNS = [
    (412.35, 96, 5.512, 6, 92),
    (188.40, 44, 4.801, 3, 104),
    (305.12, 70, 5.230, 4, 110),
    (520.77, 112, 5.874, 7, 121),
    (698.06, 150, 6.118, 10, 133),
]
GAP = 120  # seconds of transit between runs
NO_GPS_SECONDS_RUN2 = 4

CRC_TABLE = [0x0000, 0xCC01, 0xD801, 0x1400, 0xF001, 0x3C00, 0x2800, 0xE401,
             0xA001, 0x6C00, 0x7800, 0xB401, 0x5000, 0x9C01, 0x8801, 0x4400]


def crc16(data: bytes, crc: int = 0) -> int:
    for byte in data:
        tmp = CRC_TABLE[crc & 0xF]
        crc = (crc >> 4) & 0x0FFF
        crc = crc ^ tmp ^ CRC_TABLE[byte & 0xF]
        tmp = CRC_TABLE[crc & 0xF]
        crc = (crc >> 4) & 0x0FFF
        crc = crc ^ tmp ^ CRC_TABLE[(byte >> 4) & 0xF]
    return crc


# Base types: (code, struct format, invalid value)
ENUM, UINT8, SINT32, UINT16, UINT32, UINT32Z = (0x00, "B", 0xFF), (0x02, "B", 0xFF), (0x85, "i", 0x7FFFFFFF), \
    (0x84, "H", 0xFFFF), (0x86, "I", 0xFFFFFFFF), (0x8C, "I", 0)


def ARRAY(base: tuple, count: int) -> tuple:
    """A fixed-size array field of a numeric base type; the message value is a list."""
    return (base[0], f"{count}{base[1]}", base[2])


def STRING(size: int) -> tuple:
    """A fixed-size UTF-8 string field (NUL padded)."""
    return (0x07, f"{size}s", b"")


class Writer:
    def __init__(self) -> None:
        self.data = bytearray()

    def define(self, local: int, global_num: int, fields: list[tuple[int, tuple]]) -> None:
        self.data += bytes([0x40 | local, 0, 0]) + struct.pack("<HB", global_num, len(fields))
        for number, (code, fmt, _) in fields:
            self.data += bytes([number, struct.calcsize(fmt), code])

    def message(self, local: int, fields: list[tuple[int, tuple]], values: dict[int, int | None]) -> None:
        self.data += bytes([local])
        for number, (_, fmt, invalid) in fields:
            v = values.get(number)
            if isinstance(v, str):
                v = v.encode("utf-8")
            if isinstance(v, list):
                self.data += struct.pack("<" + fmt, *v)
                continue
            self.data += struct.pack("<" + fmt, invalid if v is None else v)

    def file(self) -> bytes:
        header = struct.pack("<BBHI4s", 14, 0x20, 2132, len(self.data), b".FIT")
        header += struct.pack("<H", crc16(header))
        body = header + bytes(self.data)
        return body + struct.pack("<H", crc16(body))


def semicircles(deg: float) -> int:
    return int(round(deg * 2**31 / 180.0))


def position(t: int, total: int, center: tuple[float, float] = CENTER) -> tuple[float, float]:
    a = 2 * math.pi * t / total
    return center[0] + 0.01 * math.sin(a), center[1] + 0.015 * (1 - math.cos(a))


def main() -> None:
    wakesurf("fit_wakesurf_synthetic.zip", SESSION_START, RUNS)


def wakesurf_parts() -> None:
    """The second and third session of an outing (friends taking turns): other waves, and the same loop
    shifted, so the tracks of joined sessions can be told apart."""
    wakesurf("fit_wakesurf_part2_synthetic.zip", fictional_start("wakesurf", 2) + 90 * 60, RUNS[:4],
             (CENTER[0] - 0.006, CENTER[1] + 0.009))
    wakesurf("fit_wakesurf_part3_synthetic.zip", fictional_start("wakesurf", 2) + 180 * 60, RUNS[1:],
             (CENTER[0] + 0.006, CENTER[1] + 0.018))


def wakesurf(name: str, start: int, runs: list[tuple], center: tuple[float, float] = CENTER,
             track: list[tuple[float, float]] | None = None, waves: list[tuple[int, int]] | None = None) -> None:
    """A session with the given runs on the loop around `center`, or with one position a second along `track`, whose
    seconds `waves` are the runs (design/town)."""
    w = Writer()
    file_id = [(0, ENUM), (1, UINT16), (2, UINT16), (3, UINT32Z), (4, UINT32)]
    device_info = [(253, UINT32), (0, UINT8), (2, UINT16), (4, UINT16)]
    record = [(253, UINT32), (0, SINT32), (1, SINT32), (3, UINT8)]
    split = [(0, ENUM), (1, UINT32), (2, UINT32), (3, UINT32), (4, UINT32), (9, UINT32), (25, UINT32), (27, UINT32), (28, UINT32)]
    split_summary = [(0, ENUM), (3, UINT16), (4, UINT32), (7, UINT32)]
    fit_start = start - FIT_EPOCH

    w.define(0, 0, file_id)
    w.message(0, file_id, {0: 4, 1: 1, 2: 4536, 3: 1_234_567_890, 4: fit_start})
    w.define(1, 23, device_info)
    w.message(1, device_info, {253: fit_start, 0: 0, 2: 1, 4: 4536})  # creator: the watch
    w.message(1, device_info, {253: fit_start, 0: 1, 2: 1, 4: 3})  # a heart-rate strap

    # Timeline: 60 s warm-up, then run / gap / run ...
    windows = []
    t = 60
    for distance, elapsed, *_ in runs:
        windows.append((t, t + elapsed))
        t += elapsed + GAP
    total = t
    if track is not None:
        windows, total = waves, len(track) - 1

    w.define(2, 20, record)
    for s in range(total + 1):
        run = next((i for i, (a, b) in enumerate(windows) if a <= s <= b), None)
        base = runs[run][4] if run is not None else 85
        hr = base + s % 3
        lat, lon = position(s, total, center) if track is None else track[s]
        no_gps = track is None and run == 1 and s < windows[1][0] + NO_GPS_SECONDS_RUN2
        w.message(2, record, {253: fit_start + s, 0: None if no_gps else semicircles(lat), 1: None if no_gps else semicircles(lon), 3: hr})

    w.define(3, 312, split)
    for (distance, elapsed, max_speed, kcal, _), (a, b) in zip(runs, windows):
        w.message(3, split, {
            0: 11, 1: elapsed * 1000, 2: elapsed * 1000, 3: int(round(distance * 100)),
            4: int(round(distance / elapsed * 1000)), 9: fit_start + a, 25: int(round(max_speed * 1000)),
            27: fit_start + b, 28: kcal,
        })
    w.message(3, split, {0: 3, 1: 30_000, 2: 30_000, 3: 5_000, 9: fit_start, 27: fit_start + 30})  # interval: not a run

    w.define(4, 313, split_summary)
    active_ms = sum(r[1] for r in runs) * 1000
    w.message(4, split_summary, {0: 11, 3: len(runs), 4: active_ms, 7: int(round(max(r[2] for r in runs) * 1000))})

    write_zip(name, w.file())
    for i, ((distance, elapsed, max_speed, kcal, base), (a, b)) in enumerate(zip(runs, windows)):
        hrs = [base + s % 3 for s in range(a, b + 1)]
        gps = sum(1 for s in range(a, b + 1) if not (track is None and i == 1 and s < a + NO_GPS_SECONDS_RUN2))
        print(f"run {i + 1}: start {start + a} end {start + b} avgSpeed {int(round(distance / elapsed * 1000)) / 1000} "
              f"avgHr {sum(hrs) / len(hrs):.6f} maxHr {max(hrs)} points {gps}")
    if track is None:
        print("active", active_ms / 1000, "first lat", position(windows[0][0], total, center))


def write_zip(name: str, fit: bytes) -> Path:
    out = OUT.parent / name
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as z:
        info = zipfile.ZipInfo("synthetic.fit", date_time=ZIP_TIME)
        info.compress_type = zipfile.ZIP_DEFLATED
        z.writestr(info, fit)
    out.write_bytes(buf.getvalue())
    print(f"wrote {out} ({len(fit)} bytes FIT)")
    return out


FILE_ID = [(0, ENUM), (1, UINT16), (2, UINT16), (3, UINT32Z), (4, UINT32)]
RECORD_FULL = [(253, UINT32), (0, SINT32), (1, SINT32), (2, UINT16), (3, UINT8), (5, UINT32)]
LAP = [(253, UINT32), (254, UINT16), (2, UINT32), (7, UINT32), (8, UINT32), (9, UINT32), (11, UINT16), (13, UINT16),
       (15, UINT8), (16, UINT8), (19, UINT16), (21, UINT16), (22, UINT16), (23, ENUM), (24, ENUM), (32, UINT16),
       (35, UINT16), (71, UINT16)]
SESSION = [(253, UINT32), (5, ENUM), (6, ENUM), (44, UINT16)]
POOL_SESSION = [*SESSION, (46, ENUM)]  # 46: pool_length_unit, display_measure
LENGTH = [(253, UINT32), (254, UINT16), (2, UINT32), (4, UINT32), (5, UINT16), (7, ENUM), (12, ENUM)]
WORKOUT_STEP = [(254, UINT16), (0, STRING(16)), (7, ENUM)]


def altitude_raw(meters: float) -> int:
    return int(round((meters + 500) * 5))


def track_writer(start: int) -> tuple[Writer, int]:
    w = Writer()
    fit_start = start - FIT_EPOCH
    w.define(0, 0, FILE_ID)
    w.message(0, FILE_ID, {0: 4, 1: 1, 2: 4536, 3: 1_234_567_890, 4: fit_start})
    return w, fit_start


def records_along(w: Writer, fit_start: int, speeds: list[tuple[int, float]], altitude,
                  heart_rate=None) -> list[tuple[int, float]]:
    """One record per second; `speeds` = (seconds, m/s) pieces, `heart_rate` = bpm by second (default: by the speed).
    Returns (t, distance) per second."""
    w.define(1, 20, RECORD_FULL)
    out = []
    t, d = 0, 0.0
    for seconds, v in speeds:
        for _ in range(seconds):
            lat = CENTER[0] + d / 111_000.0
            lon = CENTER[1] + 0.002 * math.sin(d / 400.0)
            w.message(1, RECORD_FULL, {253: fit_start + t, 0: semicircles(lat), 1: semicircles(lon),
                                       2: altitude_raw(altitude(d)),
                                       3: heart_rate(t) if heart_rate else 140 + int(v * 3), 5: int(round(d * 100))})
            out.append((t, d))
            t += 1
            d += v
    w.message(1, RECORD_FULL, {253: fit_start + t, 0: semicircles(CENTER[0] + d / 111_000.0),
                               1: semicircles(CENTER[1] + 0.002 * math.sin(d / 400.0)),
                               2: altitude_raw(altitude(d)), 3: heart_rate(t) if heart_rate else 150,
                               5: int(round(d * 100))})
    out.append((t, d))
    return out


def run_laps() -> None:
    """8 auto laps of 1 km (+ a 40 m stub). Lap paces in s/km; lap 8 is the fastest."""
    paces = [511, 492, 485, 468, 500, 524, 490, 461]
    start = fictional_start("run_laps", 3)
    w, fit_start = track_writer(start)
    pieces = [(p, 1000.0 / p) for p in paces] + [(9, 40.0 / 9)]
    records_along(w, fit_start, pieces, altitude=lambda d: 10.0)
    w.define(2, 19, LAP)
    t = 0
    for i, (seconds, v) in enumerate(pieces):
        dist = v * seconds
        w.message(2, LAP, {253: fit_start + t + seconds, 254: i, 2: fit_start + t, 7: seconds * 1000, 8: seconds * 1000,
                           9: int(round(dist * 100)), 11: 70, 13: int(round(v * 1000)), 15: 140 + i, 16: 160 + i,
                           21: 5, 22: 4, 23: 0, 24: 2 if i < 8 else 7})
        t += seconds
    w.define(3, 18, SESSION)
    w.message(3, SESSION, {253: fit_start + t, 5: 1, 6: 0})
    write_zip("fit_run_laps_synthetic.zip", w.file())
    print("run laps: paces", paces, "stub 9 s / 40 m, total", sum(paces) + 9, "s")


def run_5k() -> None:
    """5 auto laps of 1 km and a last one of 230 m on a gently rolling road; the pace varies within each lap."""
    start = fictional_start("run_5k", 11)
    w, fit_start = track_writer(start)
    # Seconds per lap, and by how much its four quarters differ.
    laps = [[(p // 4 + q, 250.0) for q in (2, -1, -2, 1)] for p in (352, 344, 336, 348, 328)] + [[(78, 230.0)]]
    pieces = [(sec, dist / sec) for lap in laps for sec, dist in lap]
    total = sum(dist for lap in laps for _, dist in lap)
    kcal = 385  # of the whole run, shared out by distance

    def hr(t: int) -> int:
        # Up in the first five minutes, then slowly on.
        return round(118 + 30 * min(1.0, t / 300) + 16 * t / 1786 + 2 * math.sin(t / 45))

    def alt(d: float) -> float:
        return 12 + 5 * math.sin(2 * math.pi * d / 2_000)

    records_along(w, fit_start, pieces, alt, hr)
    w.define(2, 19, LAP)
    t, d = 0, 0.0
    for i, lap in enumerate(laps):
        seconds, dist = sum(sec for sec, _ in lap), sum(m for _, m in lap)
        beats = [hr(x) for x in range(t, t + seconds)]
        burned = round(kcal * (d + dist) / total) - round(kcal * d / total)
        steps = [alt(d + x + 10) - alt(d + x) for x in range(0, int(dist), 10)]
        w.message(2, LAP, {253: fit_start + t + seconds, 254: i, 2: fit_start + t, 7: seconds * 1000, 8: seconds * 1000,
                           9: int(round(dist * 100)), 11: burned, 13: int(round(dist / seconds * 1000)),
                           15: round(sum(beats) / len(beats)), 16: max(beats),
                           21: round(sum(x for x in steps if x > 0)), 22: round(-sum(x for x in steps if x < 0)),
                           23: 0, 24: 2 if i < 5 else 7})
        t += seconds
        d += dist
    w.define(3, 18, SESSION)
    w.message(3, SESSION, {253: fit_start + t, 5: 1, 6: 0})
    write_zip("fit_run_5k_synthetic.zip", w.file())
    print(f"run 5k: {kcal} kcal")
    print_totals("run 5k", d, t, [alt(x) for x in range(0, int(d), 10)], [hr(x) for x in range(t + 1)])


def print_totals(name: str, meters: float, seconds: int, altitudes: list[float], beats: list[int]) -> None:
    climb = sum(max(0.0, b - a) for a, b in zip(altitudes, altitudes[1:]))
    print(f"{name}: {meters:.0f} m in {seconds} s, climb {climb:.0f} m, "
          f"heart rate {sum(beats) / len(beats):.1f}, at most {max(beats)}")


def hike() -> None:
    """One lap, 3.38 km at 1 m/s; altitude up 100 m over the first 2 km, then down."""
    start = fictional_start("hike", 4)
    w, fit_start = track_writer(start)
    seconds = 3380
    def alt(d: float) -> float:
        return 100 + (d / 20.0 if d <= 2000 else 100 - (d - 2000) / 20.0)
    records_along(w, fit_start, [(seconds, 1.0)], altitude=alt)
    w.define(2, 19, LAP)
    w.message(2, LAP, {253: fit_start + seconds, 254: 0, 2: fit_start, 7: seconds * 1000, 8: seconds * 1000,
                       9: seconds * 100, 13: 1000, 23: 0, 24: 7})
    w.define(3, 18, SESSION)
    w.message(3, SESSION, {253: fit_start + seconds, 5: 17, 6: 0})
    write_zip("fit_hike_synthetic.zip", w.file())
    print("hike: 3380 m in 3380 s, splits 1000/1000/1000/380")


def pool() -> None:
    """25 m pool: 3 intervals x 4 lengths."""
    pool_swim("pool", 6, 25.0, 0, [[26, 28, 29, 29], [26, 27, 28, 29], [25, 27, 28, 29]])


def pool_1500() -> None:
    """25 m pool: 10 intervals x 6 lengths, the last length faster or slower from interval to interval."""
    last = [-3, -2, -1, 0, 0, 1, 1, 2, 1, 1]
    pool_swim("pool_1500", 12, 25.0, 0, [[29, 30, 30, 30, 30, 31 + x] for x in last], rest=22, strokes=14)


def pool_yards() -> None:
    """25 yd pool: 3 intervals x 4 lengths."""
    pool_swim("pool_yards", 9, 25 * 0.9144, 1, [[24, 25, 25, 26], [24, 25, 25, 25], [23, 24, 25, 25]])


def pool_swim(name: str, day: int, length_m: float, unit: int, intervals: list[list[int]], rest: int = 30,
              strokes: int = 10) -> None:
    """A pool swim: `intervals` = the seconds of each length, between them laps of `rest` seconds, each one idle
    length."""
    start = fictional_start(name, day)
    w, fit_start = track_writer(start)
    w.define(2, 101, LENGTH)
    w.define(3, 19, LAP)
    t = 0
    length_index = 0
    laps = []
    for n, times in enumerate(intervals):
        first = length_index
        lap_start = t
        for sec in times:
            w.message(2, LENGTH, {253: fit_start + t + sec, 254: length_index, 2: fit_start + t, 4: sec * 1000,
                                  5: strokes, 7: 0, 12: 1})
            length_index += 1
            t += sec
        laps.append({253: fit_start + t, 2: fit_start + lap_start, 7: (t - lap_start) * 1000, 8: (t - lap_start) * 1000,
                     9: int(round(len(times) * length_m * 100)), 23: 0, 32: len(times), 35: first})
        if n < len(intervals) - 1:
            w.message(2, LENGTH, {253: fit_start + t + rest, 254: length_index, 2: fit_start + t, 4: rest * 1000,
                                  7: 0, 12: 0})
            laps.append({253: fit_start + t + rest, 2: fit_start + t, 7: rest * 1000, 8: rest * 1000, 9: 0, 23: 1,
                         32: 1, 35: length_index})
            length_index += 1
            t += rest
    for i, lap in enumerate(laps):
        lap[254] = i
        w.message(3, LAP, lap)
    w.define(4, 18, POOL_SESSION)
    w.message(4, POOL_SESSION, {253: fit_start + t, 5: 5, 6: 17, 44: int(round(length_m * 100)), 46: unit})
    write_zip(f"fit_{name}_synthetic.zip", w.file())
    print(f"{name}: interval times", [sum(x) for x in intervals], f"swolf per length = seconds + {strokes}")


def workout() -> None:
    """Warm-up 1.5 km, 2 x (run 400 m, recover 200 m), cool-down 1 km, with named workout steps."""
    start = fictional_start("workout", 7)
    w, fit_start = track_writer(start)
    w.define(2, 27, WORKOUT_STEP)
    for index, name, intensity in [(0, "Warm up", 2), (1, "Run", 0), (2, "Recover", 4), (3, "Cool down", 3)]:
        w.message(2, WORKOUT_STEP, {254: index, 0: name, 7: intensity})
    # (step index, intensity, seconds, meters)
    steps = [(0, 2, 542, 1500.0), (1, 0, 116, 400.0), (2, 4, 90, 200.0), (1, 0, 115, 400.0), (2, 4, 90, 200.0),
             (3, 3, 360, 1000.0)]
    records_along(w, fit_start, [(sec, dist / sec) for _, _, sec, dist in steps], altitude=lambda d: 5.0)
    w.define(3, 19, LAP)
    t = 0
    for i, (step, intensity, sec, dist) in enumerate(steps):
        w.message(3, LAP, {253: fit_start + t + sec, 254: i, 2: fit_start + t, 7: sec * 1000, 8: sec * 1000,
                           9: int(dist * 100), 13: int(round(dist / sec * 1000)), 23: intensity, 24: 0, 71: step})
        t += sec
    w.define(4, 18, SESSION)
    w.message(4, SESSION, {253: fit_start + t, 5: 1, 6: 0})
    write_zip("fit_workout_synthetic.zip", w.file())
    print("workout: steps", [(s, sec, dist) for s, _, sec, dist in steps])


def rowing_laps() -> None:
    """Indoor rowing: 4 auto laps of 500 m and a 300 m last lap, no records (a rowing machine has no GPS)."""
    start = fictional_start("rowing_laps", 8)
    w, fit_start = track_writer(start)
    laps = [(500.0, 128), (500.0, 124), (500.0, 122), (500.0, 119), (300.0, 72)]
    w.define(2, 19, LAP)
    t = 0
    for i, (dist, sec) in enumerate(laps):
        w.message(2, LAP, {253: fit_start + t + sec, 254: i, 2: fit_start + t, 7: sec * 1000, 8: sec * 1000,
                           9: int(round(dist * 100)), 13: int(round(dist / sec * 1000)), 15: 140 + 2 * i,
                           16: 152 + 2 * i, 23: 0, 24: 2 if i < 4 else 7})
        t += sec
    w.define(3, 18, SESSION)
    w.message(3, SESSION, {253: fit_start + t, 5: 15, 6: 14})
    write_zip("fit_rowing_laps_synthetic.zip", w.file())
    print("rowing laps: splits per 500 m", [round(sec * 500 / dist) for dist, sec in laps], "total", t, "s")


def walk_laps() -> None:
    """3 laps at 1.25 m/s: 1 km, 1 km with a 120 s pause and invalid altitude, 500 m climbing 10 m."""
    start = fictional_start("walk_laps", 5)
    w, fit_start = track_writer(start)
    v = 1.25
    pause_from, pause_to = 1200, 1320  # inside lap 2: no records, timer stopped
    bad_from, bad_to = 900, 960  # inside lap 2: invalid altitude
    end = 2120

    def alt(t: int) -> float | None:
        if t == 930:
            return None  # raw 0 below: the FIT "-500 m"
        if bad_from <= t <= bad_to:
            return -100.0 if t % 2 == 0 else -300.0
        if t >= 1720:
            return 10.0 + (t - 1720) / 40.0  # lap 3: +10 m over 400 s
        return 10.0

    w.define(1, 20, RECORD_FULL)
    d = 0.0
    for t in range(end + 1):
        if pause_from < t < pause_to:
            continue
        lat = CENTER[0] + d / 111_000.0
        lon = CENTER[1] + 0.002 * math.sin(d / 400.0)
        a = alt(t)
        w.message(1, RECORD_FULL, {253: fit_start + t, 0: semicircles(lat), 1: semicircles(lon),
                                   2: 0 if a is None else altitude_raw(a), 3: 100, 5: int(round(d * 100))})
        if t < pause_from or t >= pause_to:
            d += v
    w.define(2, 19, LAP)
    # (start s, elapsed s, timer s, distance m, watch ascent m): every lap timestamp = the session start.
    laps = [(0, 800, 800, 1000.0, 1), (800, 920, 800, 1000.0, 900), (1720, 400, 400, 500.0, 10)]
    for i, (lap_start, elapsed, timer, dist, ascent) in enumerate(laps):
        w.message(2, LAP, {253: fit_start, 254: i, 2: fit_start + lap_start, 7: elapsed * 1000, 8: timer * 1000,
                           9: int(round(dist * 100)), 13: 1250, 21: ascent, 22: ascent, 23: 0,
                           24: 2 if i < 2 else 7})
    w.define(3, 18, SESSION)
    w.message(3, SESSION, {253: fit_start, 5: 11, 6: 0})
    write_zip("fit_walk_laps_synthetic.zip", w.file())
    print("walk laps: windows 0-800, 800-1720 (pause 1200-1320), 1720-2120; bad altitude 900-960")


def walk_indoor() -> None:
    """4 laps of 600 s at 1.25 m/s: outdoors, indoors without GPS, indoors with 3 drifting fixes, outdoors."""
    start = fictional_start("walk_indoor", 10)
    w, fit_start = track_writer(start)
    lap_seconds, v, laps = 600, 1.25, 4
    end = lap_seconds * laps
    drift = {1300: (0.00012, -0.00008), 1500: (-0.00006, 0.00015), 1700: (0.00009, 0.00011)}

    def at(walked: float) -> tuple[float, float]:
        return CENTER[0] + walked / 111_000.0, CENTER[1] + 0.002 * math.sin(walked / 400.0)

    w.define(1, 20, RECORD_FULL)
    d = 0.0
    outdoor = 0.0  # metres walked under the sky: the map position only moves outdoors
    for t in range(end + 1):
        lat = lon = None
        if t < lap_seconds or t > 3 * lap_seconds:
            lat, lon = at(outdoor)
        elif t in drift:
            base = at(outdoor)
            lat, lon = base[0] + drift[t][0], base[1] + drift[t][1]
        w.message(1, RECORD_FULL, {253: fit_start + t, 0: None if lat is None else semicircles(lat),
                                   1: None if lon is None else semicircles(lon), 2: altitude_raw(10.0), 3: 100,
                                   5: int(round(d * 100))})
        d += v
        if t < lap_seconds or t > 3 * lap_seconds:
            outdoor += v
    w.define(2, 19, LAP)
    for i in range(laps):
        lap_start = i * lap_seconds
        w.message(2, LAP, {253: fit_start + lap_start + lap_seconds, 254: i, 2: fit_start + lap_start,
                           7: lap_seconds * 1000, 8: lap_seconds * 1000, 9: int(round(v * lap_seconds * 100)),
                           13: 1250, 23: 0, 24: 0 if i < laps - 1 else 7})
    w.define(3, 18, SESSION)
    w.message(3, SESSION, {253: fit_start + end, 5: 11, 6: 0})
    write_zip("fit_walk_indoor_synthetic.zip", w.file())
    print("walk indoor: laps 0-600 (GPS), 600-1200 (no GPS), 1200-1800 (fixes at", sorted(drift), "), 1800-2400 (GPS)")


RECORD_CHARTS = [(253, UINT32), (0, SINT32), (1, SINT32), (2, UINT16), (3, UINT8), (4, UINT8), (5, UINT32),
                 (53, UINT8), (73, UINT32)]
EVENT = [(253, UINT32), (0, ENUM), (1, ENUM)]
USER_PROFILE = [(8, UINT8), (11, UINT8)]
ZONES_TARGET = [(1, UINT8), (5, ENUM)]
TIME_IN_ZONE = [(253, UINT32), (0, UINT16), (1, UINT16), (2, ARRAY(UINT32, 6)), (6, ARRAY(UINT8, 6)), (11, UINT8)]


def run_charts() -> None:
    """20 min at 3 m/s with a 60 s pause, a speed spike, cadence, a climb and heart rate through the zones."""
    start = fictional_start("run_charts", 8)
    w, fit_start = track_writer(start)
    w.define(1, 3, USER_PROFILE)
    w.message(1, USER_PROFILE, {8: 50, 11: 190})
    w.define(2, 7, ZONES_TARGET)
    w.message(2, ZONES_TARGET, {1: 188, 5: 1})
    w.define(3, 21, EVENT)
    w.message(3, EVENT, {253: fit_start, 0: 0, 1: 0})  # timer start
    w.define(4, 20, RECORD_CHARTS)
    pause_from, pause_to, end = 600, 660, 1200

    def hr(t: int) -> int:
        if t < 300:
            return 110
        if t < 600:
            return 130
        if t < 900:
            return 150
        if t < 1080:
            return 165
        return 180

    d = 0.0
    for t in range(end + 1):
        if pause_from < t < pause_to:
            continue
        if t == pause_to:
            w.message(3, EVENT, {253: fit_start + t, 0: 0, 1: 0})  # timer start (resume)
        speed = 30.0 if t == 100 else 3.0
        lat = CENTER[0] + d / 111_000.0
        lon = CENTER[1] + 0.002 * math.sin(d / 400.0)
        w.message(4, RECORD_CHARTS, {253: fit_start + t, 0: semicircles(lat), 1: semicircles(lon),
                                     2: altitude_raw(50 + t / 20.0), 3: hr(t), 4: 85, 5: int(round(d * 100)),
                                     53: 64, 73: int(round(speed * 1000))})
        if t == pause_from:
            w.message(3, EVENT, {253: fit_start + t, 0: 0, 1: 1})  # timer stop
        if t < pause_from or t >= pause_to:
            d += 3.0
    w.message(3, EVENT, {253: fit_start + end, 0: 0, 1: 4})  # stop all
    w.define(5, 19, LAP)
    for i, (lap_start, elapsed) in enumerate([(0, 600), (660, 540)]):
        w.message(5, LAP, {253: fit_start + lap_start + elapsed, 254: i, 2: fit_start + lap_start, 7: elapsed * 1000,
                           8: elapsed * 1000, 9: elapsed * 300, 13: 3000, 23: 0, 24: 0})
    w.define(6, 216, TIME_IN_ZONE)
    w.message(6, TIME_IN_ZONE, {253: fit_start + end, 0: 18, 1: 0, 2: [0, 300_000, 300_000, 240_000, 180_000, 120_000],
                                6: [100, 120, 140, 160, 175, 190], 11: 190})
    w.define(7, 18, SESSION)
    w.message(7, SESSION, {253: fit_start + end, 5: 1, 6: 0})
    write_zip("fit_run_charts_synthetic.zip", w.file())
    print("run charts: records 0-600 and 660-1200 at 3 m/s (spike 30 m/s at 100 s), pause 600-660, distance",
          d, "m, zones from the watch 0/300/300/240/180/120 s")


def ride() -> None:
    """30 km around a loop over four low hills: slower and harder uphill, a 60 s pause after 15 km."""
    start = fictional_start("ride", 13)
    w, fit_start = track_writer(start)
    w.define(1, 3, USER_PROFILE)
    w.message(1, USER_PROFILE, {8: 50, 11: 190})
    w.define(2, 7, ZONES_TARGET)
    w.message(2, ZONES_TARGET, {1: 188, 5: 1})
    w.define(3, 21, EVENT)
    w.message(3, EVENT, {253: fit_start, 0: 0, 1: 0})  # timer start
    w.define(4, 20, RECORD_CHARTS)
    total, half, pause, hill = 30_000.0, 15_000.0, 60, 7_500.0
    zone_tops = [100, 120, 140, 160, 175, 190]
    zones = [0] * len(zone_tops)

    def alt(d: float) -> float:
        return 60 - 18 * math.cos(2 * math.pi * d / hill)

    d, t, clock = 0.0, 0, 0  # t: seconds in motion; clock: with the pause
    beats: list[int] = []
    laps: list[tuple[int, int, float]] = []  # start, seconds, meters
    top_speed = 0.0
    lap_start, lap_d = 0, 0.0
    while True:
        up = math.sin(2 * math.pi * d / hill)  # the slope: 1 is the steepest way up, -1 the steepest way down
        v = 7.35 - 1.25 * up + 0.2 * math.sin(t / 37)
        bpm = round(112 + 26 * min(1.0, t / 420) + 12 * up + 4 * t / 4_000)
        turn, radius = 2 * math.pi * d / total, total / (2 * math.pi) / 111_000.0  # a loop as long as the ride
        lat = CENTER[0] + radius * math.sin(turn)
        lon = CENTER[1] + radius * (1 - math.cos(turn)) / math.cos(math.radians(CENTER[0]))
        w.message(4, RECORD_CHARTS, {253: fit_start + clock, 0: semicircles(lat), 1: semicircles(lon),
                                     2: altitude_raw(alt(d)), 3: bpm, 4: round(84 - 6 * up), 5: int(round(d * 100)),
                                     53: 0, 73: int(round(v * 1000))})
        beats.append(bpm)
        top_speed = max(top_speed, v)
        if d >= total or (d >= half and not laps):
            w.message(3, EVENT, {253: fit_start + clock, 0: 0, 1: 4 if d >= total else 1})  # timer stop
            laps.append((lap_start, clock - lap_start, d - lap_d))
            if d >= total:
                break
            clock += pause
            w.message(3, EVENT, {253: fit_start + clock, 0: 0, 1: 0})  # timer start (resume)
            lap_start, lap_d = clock, d
            continue
        zones[next(i for i, top in enumerate(zone_tops) if bpm <= top)] += 1000
        t, clock, d = t + 1, clock + 1, d + v
    w.define(5, 19, LAP)
    for i, (at, seconds, meters) in enumerate(laps):
        w.message(5, LAP, {253: fit_start + at + seconds, 254: i, 2: fit_start + at, 7: seconds * 1000,
                           8: seconds * 1000, 9: int(round(meters * 100)), 13: int(round(meters / seconds * 1000)),
                           23: 0, 24: 0})
    w.define(6, 216, TIME_IN_ZONE)
    w.message(6, TIME_IN_ZONE, {253: fit_start + clock, 0: 18, 1: 0, 2: zones, 6: zone_tops, 11: 190})
    w.define(7, 18, SESSION)
    w.message(7, SESSION, {253: fit_start + clock, 5: 2, 6: 7})
    write_zip("fit_ride_synthetic.zip", w.file())
    print_totals("ride", d, t, [alt(x) for x in range(0, int(d), 10)], beats)
    print("ride: laps", laps, "zones", zones, f"top speed {top_speed:.3f} m/s")


if __name__ == "__main__":
    import sys
    names = sys.argv[1:] or ["main", "wakesurf_parts", "run_laps", "hike", "pool", "pool_yards", "workout",
                             "rowing_laps", "walk_laps", "run_charts", "walk_indoor", "run_5k", "ride", "pool_1500"]
    for name in names:
        globals()[name]()
