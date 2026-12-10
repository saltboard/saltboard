# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Regenerate the synthetic Personal API fixtures (fixtures/personal-api/ and the test copies).

Every value in these files is made up by this script from a fixed seed; nothing comes from a real account.
Only the SHAPE of each file is taken from the file already in the repo: keys and their order, nesting, list
lengths, which values are null, booleans, and the API's own vocabulary (enum strings such as "SLEEP" or
"BALANCED", type keys and ids, unit keys and factors, format ids, endpoint paths). All numbers, dates, times, ids,
UUIDs and GPS positions are generated, so running the script again gives byte-identical files.

The invented world:
- Time: a fictional period in 2031. The "captured" day is Tuesday 11 March 2031 (DAY); ranges end on it (a week,
  28 days, a year of weigh-ins). Time zone Indian/Mauritius (UTC+4, no DST); all times of day are random.
- Person: an invented adult ("Alex Example", id 10000001, watch id 3000000001) with plausible values drawn per
  day (steps, resting heart rate, sleep window and stages, stress, Body Battery, HRV, SpO2, weight).
- Activities: 40 activities over the 5 weeks before DAY with an invented sport mix; the five activities that have
  their own summary/details files are among them. GPS tracks are smooth made-up loops in the open southern
  Indian Ocean around "Lagoon Bay" (33.05 S, 68.25 E, hundreds of km from any coast).
- Numbers without a specific rule get a random value of the same type and order of magnitude (zero stays zero).

Trimmed test copies (app/src/test/resources/fixtures/) are cut from the regenerated files with the shape of the
trimmed file (its keys, its list lengths, its nulls); the activity search page and the two trimmed activity
details are filled from their own shape with the same invented activities.

Usage: python3 tools/generate_fixtures.py   (from android/; prints the values the tests assert)
"""

from __future__ import annotations

import copy
import datetime as dt
import hashlib
import json
import math
import random
import re
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FULL = ROOT / "fixtures" / "personal-api"
TEST = ROOT / "android" / "app" / "src" / "test" / "resources" / "fixtures"

SEED = 2031
DAY = dt.date(2031, 3, 11)
TZ = dt.timedelta(hours=4)
USER_ID = 10000001
DEVICE_ID = 3000000001
DISPLAY_NAME = "00000000-0000-4000-8000-00000000a11e"
CENTER = (-33.05, 68.25)  # "Lagoon Bay": open sea, no land within hundreds of km
UTC = dt.timezone.utc

# Test copies: name -> source fixture. Identical copies are written as-is, the rest are trimmed.
TEST_COPIES = {
    "weight_range_empty.json": "weight_range_empty.json",
    "activity_summary_swimming.json": "activity_open_water_swimming_summary.json",
    "activity_summary_wakesurfing.json": "activity_wakesurfing_summary.json",
    "fitness_age_day.json": "fitness_age_day.json",
    "hr_zones.json": "hr_zones.json",
    "hrv_daily.json": "hrv_daily_week.json",
    "maxmet.json": "maxmet_28d.json",
    "sleep_coach_day.json": "sleep_coach_day.json",
    "sleep_day.json": "sleep_day.json",
    "user_settings.json": "user_settings.json",
    "usersummary_daily.json": "usersummary_daily.json",
    "usersummary_daily_early_morning.json": "usersummary_daily_early_morning.json",
    "usersummary_daily_no_wellness.json": "usersummary_daily_no_wellness.json",
}
TEST_TRIMMED = {
    "body_battery.json": "body_battery_week.json",
    "dailysummaries_v2.json": "dailysummaries_v2_week.json",
    "heart_rate_day.json": "heart_rate_day.json",
    "hrv_day.json": "hrv_day.json",
    "sleep_summaries.json": "sleep_summaries_week.json",
    "spo2_acclimation_day.json": "spo2_acclimation_day.json",
    "steps_daily.json": "steps_daily_28d.json",
    "stress_daily.json": "stress_daily_28d.json",
    "weight_all.json": "weight_all_year.json",
    "weight_range.json": "weight_range_year.json",
}


def rng_for(*parts) -> random.Random:
    """An independent, reproducible generator per purpose (file, day, activity)."""
    digest = hashlib.sha256(":".join(str(p) for p in (SEED, *parts)).encode()).hexdigest()
    return random.Random(int(digest[:16], 16))


# ---------------------------------------------------------------------------------------------------------------
# Time helpers


def local_dt(day: dt.date, seconds: float) -> dt.datetime:
    """Local wall-clock datetime: [seconds] after local midnight of [day] (may run into the next day)."""
    return dt.datetime.combine(day, dt.time()) + dt.timedelta(seconds=round(seconds))


def to_gmt(local: dt.datetime) -> dt.datetime:
    return local - TZ


def epoch_ms(naive_utc: dt.datetime) -> int:
    return int(naive_utc.replace(tzinfo=UTC).timestamp() * 1000)


DATE_RE = re.compile(r"^\d{4}-\d{2}-\d{2}$")
DATETIME_RE = re.compile(r"^(\d{4}-\d{2}-\d{2})([T ])(\d{2}:\d{2}:\d{2})(\.\d+)?(\+00:00)?$")


def fmt_like(template, value: dt.datetime):
    """[value] in the format of [template] (date, ISO with/without fraction, space-separated, epoch ms)."""
    if isinstance(template, (int, float)) and not isinstance(template, bool):
        ms = epoch_ms(value)
        return float(ms) if isinstance(template, float) else ms
    if DATE_RE.match(template):
        return value.date().isoformat()
    m = DATETIME_RE.match(template)
    assert m, template
    out = value.strftime("%Y-%m-%d") + m.group(2) + value.strftime("%H:%M:%S")
    if m.group(4):
        digits = len(m.group(4)) - 1
        out += "." + (f"{value.microsecond // 1000:03d}" if digits == 3 else "0" * digits)
    if m.group(5):
        out += m.group(5)
    return out


def is_time_value(v) -> bool:
    if isinstance(v, bool) or v is None:
        return False
    if isinstance(v, (int, float)):
        return 1_000_000_000_000 <= v <= 2_500_000_000_000
    return isinstance(v, str) and bool(DATE_RE.match(v) or DATETIME_RE.match(v))


# ---------------------------------------------------------------------------------------------------------------
# Generic fill: keeps shape and vocabulary, regenerates every number, time, id and UUID


UUID_RE = re.compile(r"^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
HEX32_RE = re.compile(r"^[0-9a-f]{32}$")
ID_KEYS = {"userProfilePk", "userProfileId", "userProfilePK", "userId", "ownerId", "userDailySummaryId"}
# Garmin's vocabulary: kept as in the shape (type ids, unit factors, descriptor indexes, format settings).
VOCAB_KEYS = {
    "typeId", "parentTypeId", "sportTypeId", "factor", "metricsIndex", "index", "formatId", "dayId", "sortOrder",
    "maxFraction", "minFraction", "status", "start", "limit", "bodyBatteryValueDescriptorIndex",
    "monEnvValueDescIndex", "spo2ValueDescIndex", "spo2ValueDescriptorIndex", "sleepVersion",
    "respirationAlgorithmVersion", "algorithmVersion", "bodyBatteryVersion", "dailyStepGoal", "stepGoal", "goal",
    "intensityMinutesGoal", "userFloorsAscendedGoal", "id", "measurementCount", "metricsCount",
    "totalMetricsCount", "timezoneOffset", "priority", "optimalStart", "optimalEnd",
}
# Plausible ranges (low, high, decimals) for fields without a more specific rule below.
STRESS_S = (600, 30000, 0)
RANGES = {
    "activeSeconds": (1800, 9000, 0), "highlyActiveSeconds": (300, 3000, 0), "sedentarySeconds": (30000, 55000, 0),
    "measurableAwakeDuration": (20000, 50000, 0), "activityStressDuration": STRESS_S,
    "highStressDuration": STRESS_S, "lowStressDuration": STRESS_S, "mediumStressDuration": STRESS_S,
    "restStressDuration": STRESS_S, "stressDuration": STRESS_S, "totalStressDuration": (60000, 86000, 0),
    "uncategorizedStressDuration": STRESS_S,
    "activityDurationInMillis": (1_800_000, 9_000_000, 0), "highStressDurationInMillis": (600_000, 6_000_000, 0),
    "lowStressDurationInMillis": (6_000_000, 30_000_000, 0), "mediumStressDurationInMillis": (3_000_000, 20_000_000, 0),
    "restDurationInMillis": (10_000_000, 35_000_000, 0), "uncategorizedDurationInMillis": (2_000_000, 8_000_000, 0),
    "totalDurationInMillis": (60_000_000, 80_000_000, 0),
    "activityStressPercentage": (2, 12, 2), "highStressPercentage": (0.5, 6, 2), "lowStressPercentage": (15, 40, 2),
    "mediumStressPercentage": (8, 25, 2), "restStressPercentage": (25, 45, 2), "stressPercentage": (30, 55, 2),
    "uncategorizedStressPercentage": (3, 12, 2), "activityProportion": (0.02, 0.12, 2),
    "highStressProportion": (0.01, 0.06, 2), "lowStressProportion": (0.15, 0.4, 2),
    "mediumStressProportion": (0.08, 0.25, 2), "restProportion": (0.25, 0.45, 2),
    "uncategorizedProportion": (0.03, 0.12, 2), "maxLevel": (80, 100, 0), "avgLevel": (20, 45, 0),
    "averageMonitoringEnvironmentAltitude": (4, 40, 1), "avgAltitudeInMeters": (4, 40, 0),
    "averageRespirationValue": (12, 16, 0), "avgValue": (12, 16, 0), "latestValue": (10, 18, 0),
    "maxValue": (18, 24, 0), "minValue": (6, 10, 0), "highestRespirationValue": (18, 24, 0),
    "lowestRespirationValue": (7, 11, 0), "averageSpO2HRSleep": (50, 65, 0), "averageSpO2Value": (92, 97, 0),
    "highestSpO2Value": (97, 100, 0), "lowestSpO2Value": (85, 90, 0), "lowestSpo2": (85, 90, 0),
    "lowestSpO2": (85, 90, 0), "latestSpo2": (90, 97, 0), "avgSleepStress": (12, 30, 0), "awakeCount": (0, 3, 0),
    "idealStartInSeconds": (3000, 7000, 0), "idealEndInSeconds": (7000, 15000, 0),
    "bodyBatteryImpact": (5, 70, 0), "durationInMillis": (1_200_000, 5_400_000, 0),
    "durationInMilliseconds": (1_200_000, 5_400_000, 0), "distanceInMeters": (3, 45, 2), "value": (1, 40, 0),
    "goalInFractionalMl": (2500, 3500, 3), "goalInMl": (2500, 3500, 0), "potentialAge": (30, 40, 2),
    "numOfWeeksForIm": (4, 8, 0), "noOfSplits": (1, 6, 0),
    "averageElevationGain": (1, 40, 1), "elevationGain": (1, 60, 1), "elevationLoss": (1, 60, 1),
    "maxElevationGain": (1, 20, 1), "totalAscent": (5, 80, 1), "maxVerticalSpeed": (0.1, 1.0, 3),
    "avgVerticalSpeed": (0, 0.01, 3), "averageTemperature": (25, 29, 0), "maxTemperature": (28, 31, 0),
    "minTemperature": (23, 26, 0), "avgGroundContactTime": (240, 300, 1), "groundContactTime": (240, 300, 1),
    "avgStepFrequency": (100, 180, 2), "avgStepLength": (0.7, 1.2, 3), "avgStrideLength": (70, 120, 3),
    "strideLength": (70, 120, 3), "avgVerticalOscillation": (6, 9.5, 2), "verticalOscillation": (6, 9.5, 2),
    "avgVerticalRatio": (6.5, 9.5, 2), "verticalRatio": (6.5, 9.5, 2), "beginPotentialStamina": (98, 105, 0),
    "endPotentialStamina": (80, 95, 0), "minAvailableStamina": (70, 95, 0), "impactLoad": (1000, 5000, 0),
    "totalWork": (80, 200, 3), "averageSWOLF": (70, 120, 0), "averageSwolf": (70, 120, 0),
    "avgGradeAdjustedSpeed": (2.6, 3.4, 3), "speed": (0.5, 3.5, 3),
}


def fill(t, rng: random.Random, when, key=None):
    """A copy of [t] with new values. [when] gives the datetime for time values of [key]."""
    if isinstance(t, dict):
        return {k: fill(v, rng, when, k) for k, v in t.items()}
    if isinstance(t, list):
        return [fill(v, rng, when, key) for v in t]
    if t is None or isinstance(t, bool):
        return t
    if key in ID_KEYS:
        return USER_ID
    if key in ("displayName", "displayname", "ownerDisplayName"):
        return DISPLAY_NAME
    if key == "deviceId":
        return DEVICE_ID
    if is_time_value(t):
        return fmt_like(t, when(key))
    if isinstance(t, str):
        if UUID_RE.match(t):
            return str(uuid.UUID(int=rng.getrandbits(128), version=4))
        if HEX32_RE.match(t):
            return uuid.UUID(int=rng.getrandbits(128), version=4).hex
        return t
    if key in VOCAB_KEYS:
        return t
    if key in RANGES:
        lo, hi, decimals = RANGES[key]
        if t == 0:  # zero means "none" here (e.g. no active seconds yet): part of the shape
            rng.random()
            return t
        v = round(rng.uniform(lo, hi), decimals)
        return int(v) if isinstance(t, int) else float(v)
    return magnitude(t, rng)


def magnitude(t, rng: random.Random):
    """A random number of the same type, sign and order of magnitude as [t] (zero stays zero)."""
    if t == 0:
        rng.random()  # same draws whatever the shape's value, so a second run gives the same file
        return t
    exp = math.floor(math.log10(abs(t)))
    text = repr(t)
    decimals = 0 if isinstance(t, int) else max(1, min(len(text.split(".")[1]) if "." in text else 3, 3))
    step = 10.0**-decimals
    # Stay inside the decade (so a second run keeps it and gives the same value).
    v = rng.uniform(max(10.0**exp, step), 10.0 ** (exp + 1) - step)
    v = round(v, decimals) * (1 if t > 0 else -1)
    return int(v) if isinstance(t, int) else v


def put(obj: dict, key: str, value):
    """Sets [key] when the shape has it and it is not null there (nulls are part of the shape)."""
    if isinstance(obj, dict) and key in obj and obj[key] is not None and not isinstance(obj[key], (dict, list)):
        obj[key] = value


def day_when(day: dt.date, rng: random.Random):
    """Time values default to a random moment of [day] (GMT keys and local keys alike, so both stay on it)."""

    def when(_key):
        return local_dt(day, rng.uniform(6 * 3600, 22 * 3600))

    return when


# ---------------------------------------------------------------------------------------------------------------
# The invented person, one set of values per day


class Day:
    def __init__(self, day: dt.date):
        r = rng_for("day", day.isoformat())
        self.date = day
        self.steps = r.randint(4200, 15800)
        self.distance = round(self.steps * r.uniform(0.74, 0.82))
        self.rhr = r.randint(49, 61)
        self.min_hr = self.rhr - r.randint(3, 7)
        self.max_hr = r.randint(118, 171)
        self.stress = r.randint(21, 44)
        self.max_stress = r.randint(78, 99)
        self.bb_high = r.randint(62, 97)
        self.bb_low = r.randint(8, 30)
        self.bb_charged = r.randint(40, 85)
        self.bb_drained = r.randint(45, 88)
        self.bb_latest = r.randint(self.bb_low, self.bb_low + 15)
        self.moderate = r.randint(0, 45)
        self.vigorous = r.randint(0, 30)
        self.floors_up = r.randint(1, 14)
        self.floors_down = r.randint(1, 14)
        self.kcal_active = r.randint(180, 950)
        self.kcal_bmr = r.randint(1640, 1760)
        self.resp_avg = r.randint(12, 16)
        self.spo2_avg = r.randint(92, 97)
        # Sleep that ends on this day: bedtime 22:10-00:40 the evening before, 6:00-8:40 of sleep.
        bed = r.uniform(22 * 3600 + 600, 24 * 3600 + 2400)
        self.sleep_start = local_dt(day - dt.timedelta(days=1), bed)
        self.sleep_seconds = r.randrange(6 * 3600, 8 * 3600 + 2400, 60)
        self.awake_seconds = r.randrange(120, 2400, 60)
        self.sleep_end = self.sleep_start + dt.timedelta(seconds=self.sleep_seconds + self.awake_seconds)
        self.deep = round(self.sleep_seconds * r.uniform(0.14, 0.24) / 60) * 60
        self.rem = round(self.sleep_seconds * r.uniform(0.16, 0.26) / 60) * 60
        self.light = self.sleep_seconds - self.deep - self.rem
        self.sleep_score = r.randint(58, 93)
        self.sleep_need = r.randrange(430, 520, 5)
        self.sleep_baseline = 480
        self.hrv_avg = r.randint(41, 68)
        self.hrv_high = self.hrv_avg + r.randint(12, 30)
        self.sleep_hr = self.rhr + r.randint(2, 7)


DAYS: dict[dt.date, Day] = {}


def person(day: dt.date) -> Day:
    if day not in DAYS:
        DAYS[day] = Day(day)
    return DAYS[day]


def qualifier(score: int) -> str:
    return "EXCELLENT" if score >= 90 else "GOOD" if score >= 80 else "FAIR" if score >= 60 else "POOR"


# ---------------------------------------------------------------------------------------------------------------
# Activities

SPORTS = {
    # typeKey: (weight, duration s, speed m/s, avg HR, cadence spm, kcal per min)
    "running": (28, (1500, 3600), (2.6, 3.4), (138, 156), (162, 176), 11.5),
    "walking": (30, (1200, 4200), (1.15, 1.5), (92, 112), (100, 118), 4.8),
    "wakesurfing": (16, (2400, 5400), (1.4, 2.6), (102, 124), None, 6.0),
    "open_water_swimming": (12, (900, 2700), (0.45, 0.75), (118, 138), (22, 34), 9.0),
    "indoor_cardio": (10, (1200, 3000), (0.0, 0.0), (128, 148), None, 9.5),
    "paddelball": (4, (2700, 5400), (0.0, 0.0), (120, 140), None, 8.0),
}
DETAIL_SPORTS = ["running", "walking", "wakesurfing", "open_water_swimming", "indoor_cardio"]
NAMES = {
    "running": "Running", "walking": "Walking", "wakesurfing": "Wakesurfing",
    "open_water_swimming": "Open Water Swimming", "indoor_cardio": "Cardio", "paddelball": "Paddelball",
}
OUTDOOR = {"running", "walking", "wakesurfing", "open_water_swimming"}


class Act:
    def __init__(self, sport: str, slot: int, start_local: dt.datetime):
        r = rng_for("activity", slot)
        self.sport = sport
        self.slot = slot
        self.id = 30_000_000_000 + r.randrange(10**8)
        _, dur, speed, hr, cad, kcal = SPORTS[sport]
        self.start_local = start_local
        self.start_gmt = to_gmt(start_local)
        self.elapsed = round(r.uniform(*dur), 3)
        self.duration = round(self.elapsed - (r.uniform(0, 60) if sport in OUTDOOR else 0), 3)
        self.moving = float(round(self.duration * (r.uniform(0.9, 0.98) if sport in OUTDOOR else 0)))
        self.speed = r.uniform(*speed)
        self.distance = round(self.moving * self.speed, 2) if sport in OUTDOOR else 0.0
        self.avg_hr = float(r.randint(*hr))
        self.max_hr = self.avg_hr + r.randint(12, 26)
        self.min_hr = self.avg_hr - r.randint(25, 40)
        self.cadence = r.uniform(*cad) if cad else None
        self.calories = float(round(self.elapsed / 60 * kcal * r.uniform(0.85, 1.15)))
        self.bmr = float(round(self.elapsed / 60 * 1.2))
        self.steps = round(self.duration / 60 * (self.cadence or 0)) if sport in ("running", "walking") else 0
        self.power = r.randint(215, 300)
        self.bb_start = r.randint(35, 90)
        self.uuid = str(uuid.UUID(int=r.getrandbits(128), version=4))
        self.loop_phase = r.uniform(0, 2 * math.pi)
        self.loop_aspect = r.uniform(0.55, 0.9)
        self.loop_offset = (r.uniform(-0.03, 0.03), r.uniform(-0.03, 0.03))
        self.uploaded = self.start_gmt + dt.timedelta(seconds=self.elapsed + r.uniform(60, 900))

    @property
    def end_gmt(self) -> dt.datetime:
        return self.start_gmt + dt.timedelta(seconds=self.elapsed)

    def position(self, frac: float) -> tuple[float, float]:
        """A smooth made-up loop around Lagoon Bay whose length is about the activity's distance."""
        radius_m = max(self.distance, 400.0) / (2 * math.pi)
        a = self.loop_phase + 2 * math.pi * frac
        north = radius_m * (math.sin(a) - math.sin(self.loop_phase)) * self.loop_aspect
        east = radius_m * (math.cos(a) - math.cos(self.loop_phase) + 0.08 * math.sin(3 * a))
        lat = CENTER[0] + self.loop_offset[0] + north / 111_320
        lon = CENTER[1] + self.loop_offset[1] + east / (111_320 * math.cos(math.radians(CENTER[0])))
        return round(lat, 7), round(lon, 7)

    def hr_at(self, t: float) -> float:
        warm = 1 - math.exp(-t / 240)
        return float(round(self.min_hr + (self.avg_hr + 4 - self.min_hr) * warm + 5 * math.sin(t / 97)))


def build_activities() -> list[Act]:
    """40 activities, newest first, over the 5 weeks up to DAY + 1 (the morning after the capture day)."""
    r = rng_for("activity-mix")
    sports = list(SPORTS)
    weights = [SPORTS[s][0] for s in sports]
    picks = [r.choices(sports, weights)[0] for _ in range(40)]
    picks[0], picks[1] = "walking", "indoor_cardio"  # the trimmed test copy holds the first two
    # Every sport at least once (the next run takes each sport's shape from this page).
    for i, sport in zip((5, 9, 14, 21, 27, 33), sports):
        if sport not in picks:
            picks[i] = sport
    acts = []
    day = DAY + dt.timedelta(days=1)
    seconds = r.uniform(7 * 3600, 9 * 3600)
    for slot, sport in enumerate(picks):
        acts.append(Act(sport, slot, local_dt(day, seconds)))
        if r.random() < 0.65:
            day -= dt.timedelta(days=r.choice([1, 1, 1, 2]))
            seconds = r.uniform(6 * 3600, 19 * 3600)
        else:
            seconds -= r.uniform(2.5 * 3600, 5 * 3600)
            if seconds < 5 * 3600:
                day -= dt.timedelta(days=1)
                seconds = r.uniform(15 * 3600, 19 * 3600)
    return acts


ACTS = build_activities()


def detail_act(sport: str) -> Act:
    """The activity with its own summary/details file: the newest of [sport] that is not in the trimmed pair."""
    return next(a for a in ACTS[2:] if a.sport == sport)


def activity_values(a: Act, rng: random.Random) -> dict:
    """Known activity fields (summaries, list items, splits use the same names)."""
    lat, lon = a.position(0.0)
    elev = rng.uniform(0.5, 6.0)
    v = {
        "activityId": a.id, "activityName": f"Lagoon Bay {NAMES[a.sport]}", "locationName": "Lagoon Bay",
        "activityUUID": a.uuid, "duration": a.duration, "elapsedDuration": a.elapsed, "movingDuration": a.moving,
        "distance": a.distance, "averageSpeed": round(a.distance / a.elapsed, 3),
        "averageMovingSpeed": round(a.distance / a.moving, 3) if a.moving else 0.0,
        "maxSpeed": round(a.speed * rng.uniform(1.3, 1.9), 3), "averageHR": a.avg_hr, "maxHR": a.max_hr,
        "minHR": a.min_hr, "calories": a.calories, "bmrCalories": a.bmr, "steps": a.steps,
        "startLatitude": lat, "startLongitude": lon, "endLatitude": lat, "endLongitude": lon,
        "avgElevation": round(elev, 1), "minElevation": round(elev - 2.1, 2), "maxElevation": round(elev + 2.4, 2),
        "beginTimestamp": epoch_ms(a.start_gmt), "averagePower": float(a.power), "avgPower": float(a.power),
        "maxPower": float(a.power + rng.randint(60, 140)), "normalizedPower": float(a.power + rng.randint(5, 20)),
        "normPower": float(a.power + rng.randint(5, 20)), "minPower": 0.0,
        "differenceBodyBattery": -rng.randint(1, 12),
        "moderateIntensityMinutes": rng.randint(2, 25), "vigorousIntensityMinutes": rng.randint(0, 30),
        "waterEstimated": float(round(a.elapsed / 60 * rng.uniform(6, 11))),
        "aerobicTrainingEffect": round(rng.uniform(0.6, 3.8), 3), "trainingEffect": round(rng.uniform(0.6, 3.8), 3),
        "anaerobicTrainingEffect": round(rng.uniform(0.0, 1.2), 3),
        "activityTrainingLoad": round(rng.uniform(4, 95), 3),
        "recoveryHeartRate": rng.randint(18, 40), "minActivityLapDuration": round(a.elapsed / rng.randint(1, 4), 3),
    }
    if a.cadence:
        c = round(a.cadence, 3)
        v.update({
            "averageRunCadence": c, "averageRunningCadenceInStepsPerMinute": c, "maxRunCadence": float(round(c + 14)),
            "maxRunningCadenceInStepsPerMinute": float(round(c + 14)), "maxDoubleCadence": float(round(c + 14)),
            "averageSwimCadence": float(round(c)), "averageSwimCadenceInStrokesPerMinute": float(round(c)),
            "maxSwimCadence": float(round(c + 12)), "maxSwimCadenceInStrokesPerMinute": float(round(c + 12)),
        })
        if a.sport == "open_water_swimming":
            strokes = round(a.moving / 60 * a.cadence)
            v.update({"totalNumberOfStrokes": strokes, "strokes": float(strokes),
                      "averageStrokeDistance": round(a.distance / strokes, 3),
                      "avgStrokeDistance": round(a.distance / strokes * 100, 3)})
    zones = [rng.random() for _ in range(5)]
    for i, z in enumerate(zones, 1):
        v[f"hrTimeInZone_{i}"] = round(a.elapsed * z / sum(zones), 3)
        v[f"powerTimeInZone_{i}"] = round(a.elapsed * z / sum(zones), 3)
    return v


def fill_activity_fields(obj: dict, a: Act, rng: random.Random):
    vals = activity_values(a, rng)
    for k, v in vals.items():
        put(obj, k, v)
    for k in ("startTimeGMT", "startTimeLocal", "endTimeGMT"):
        if isinstance(obj.get(k), str):
            moment = {"startTimeGMT": a.start_gmt, "startTimeLocal": a.start_local, "endTimeGMT": a.end_gmt}[k]
            obj[k] = fmt_like(obj[k], moment)


def activity_when(a: Act, rng: random.Random):
    def when(key):
        if key in ("lastUpdateDate", "uploadedDate"):
            return a.uploaded
        return a.start_gmt + dt.timedelta(seconds=rng.uniform(0, a.elapsed))

    return when


def fill_splits(splits: list, a: Act, rng: random.Random):
    n = len(splits)
    for s in splits:
        part = 1 / n
        put(s, "duration", round(a.elapsed * part, 3))
        put(s, "movingDuration", float(round(a.moving * part)))
        put(s, "distance", round(a.distance * part, 2))
        put(s, "averageSpeed", round(a.distance / a.elapsed, 3))
        put(s, "averageMovingSpeed", round(a.distance / a.moving, 3) if a.moving else 0.0)
        put(s, "maxSpeed", round(a.speed * rng.uniform(1.3, 1.9), 3))
        put(s, "averageHR", float(round(a.avg_hr + rng.uniform(-6, 6))))
        put(s, "maxHR", float(round(a.max_hr - rng.uniform(0, 6))))
        put(s, "calories", float(round(a.calories * part)))
        put(s, "bmrCalories", float(round(a.bmr * part)))
        if a.cadence:
            put(s, "averageRunCadence", round(a.cadence + rng.uniform(-3, 3), 3))
        put(s, "maxDistance", round(a.distance * part * 0.8))
        put(s, "maxDistanceWithPrecision", round(a.distance * part * 0.8, 2))


def make_activity_summary(t: dict, a: Act) -> dict:
    rng = rng_for("summary", a.slot)
    out = fill(t, rng, activity_when(a, rng))
    fill_activity_fields(out, a, rng)
    fill_activity_fields(out.get("summaryDTO") or {}, a, rng)
    fill_splits(out.get("splitSummaries") or [], a, rng)
    meta = out.get("metadataDTO") or {}
    put(meta, "lapCount", max(1, round(a.distance / 1000)) if a.sport in ("running", "walking") else 1)
    return out


def make_search_item(t: dict, a: Act) -> dict:
    rng = rng_for("list", a.slot)
    out = fill(t, rng, activity_when(a, rng))
    fill_activity_fields(out, a, rng)
    fill_splits(out.get("splitSummaries") or [], a, rng)
    put(out, "lapCount", max(1, round(a.distance / 1000)) if a.sport in ("running", "walking") else 1)
    for k in ("fastestSplit_1000", "fastestSplit_1609", "fastestSplit_5000"):
        meters = int(k.split("_")[1])
        if a.speed:
            put(out, k, round(meters / (a.speed * rng.uniform(1.02, 1.1)), 3))
    return out


def metric(key: str, a: Act, t: float, frac: float, rng: random.Random):
    moving = a.moving / a.duration if a.duration else 0
    run = a.sport == "running"
    if key in ("sumDuration", "sumElapsedDuration"):
        return float(round(t))
    if key == "sumMovingDuration":
        return float(round(t * moving))
    if key == "directTimestamp":
        return float(epoch_ms(a.start_gmt) + round(t) * 1000)
    if key == "sumDistance":
        return round(a.distance * frac, 3)
    if key in ("directSpeed", "directGradeAdjustedSpeed"):
        return round(max(0.0, a.speed * (1 + 0.12 * math.sin(t / 53))), 3) if t else 0.0
    if key == "directHeartRate":
        return a.hr_at(t)
    if key == "directBodyBattery":
        return float(a.bb_start - round(frac * 6))
    if key == "directElevation":
        return round(3.5 + 2.0 * math.sin(t / 211), 2)
    if key == "directVerticalSpeed":
        return round(0.25 * math.cos(t / 211), 3)
    if key == "directDoubleCadence":
        return float(round(a.cadence + 4 * math.sin(t / 61))) if a.cadence and t else 0.0
    if key == "directRunCadence":
        return float(round((a.cadence + 4 * math.sin(t / 61)) / 2)) if a.cadence and t else 0.0
    if key == "directFractionalCadence":
        return 0.5 if run and t and round(t) % 2 else 0.0
    if key == "directSwimCadence":
        return float(round(a.cadence + 3 * math.sin(t / 47))) if t else 0.0
    if key == "directPower":
        return float(round(a.power + 25 * math.sin(t / 37))) if t else 0.0
    if key == "sumAccumulatedPower":
        return float(round(a.power * t))
    if key == "directAvailableStamina":
        return float(round(100 - 14 * frac))
    if key == "directPotentialStamina":
        return float(round(101 - 12 * frac))
    if key == "directImpactLoadFactor":
        return round(0.8 + 0.2 * math.sin(t / 29), 3)
    if key == "directStrideLength":
        return round(a.speed * 60 / a.cadence * 100, 3) if a.cadence else 0.0
    if key == "directVerticalRatio":
        return round(7.8 + 0.6 * math.sin(t / 41), 3)
    if key == "directVerticalOscillation":
        return round(7.9 + 0.5 * math.sin(t / 43), 3)
    if key == "directGroundContactTime":
        return float(round(262 + 9 * math.sin(t / 31)))
    if key == "directPerformanceCondition":
        return float(round(2 - 4 * frac))
    if key == "directAirTemperature":
        return float(round(26 - 2 * frac))
    if key in ("directLatitude", "directLongitude"):
        lat, lon = a.position(frac)
        return lat if key == "directLatitude" else lon
    raise KeyError(key)


def make_details(t: dict, a: Act) -> dict:
    rng = rng_for("details", a.slot)
    out = fill(t, rng, activity_when(a, rng))
    put(out, "activityId", a.id)
    keys = {d["metricsIndex"]: d["key"] for d in out.get("metricDescriptors") or []}
    rows = out.get("activityDetailMetrics") or []
    n = len(rows)
    for i, row in enumerate(rows):
        frac = i / (n - 1) if n > 1 else 0.0
        elapsed = a.elapsed * frac
        row["metrics"] = [
            None if v is None else metric(keys[j], a, elapsed, frac, rng) for j, v in enumerate(row["metrics"])
        ]
    geo = out.get("geoPolylineDTO")
    if geo:
        points = geo.get("polyline") or []
        m = len(points)
        for i, p in enumerate(points):
            frac = i / (m - 1) if m > 1 else 0.0
            p["lat"], p["lon"] = a.position(frac)
            put(p, "time", epoch_ms(a.start_gmt) + round(a.elapsed * frac) * 1000)
            put(p, "speed", round(a.speed * (1 + 0.1 * math.sin(i)), 3) if i else 0.0)
        for name, frac in (("startPoint", 0.0), ("endPoint", 1.0)):
            p = geo.get(name)
            if p:
                p["lat"], p["lon"] = a.position(frac)
                put(p, "time", epoch_ms(a.start_gmt) + round(a.elapsed * frac) * 1000)
                put(p, "speed", 0.0)
        if points:
            lats = [p["lat"] for p in points]
            lons = [p["lon"] for p in points]
            geo["minLat"], geo["maxLat"] = round(min(lats), 4), round(max(lats), 4)
            geo["minLon"], geo["maxLon"] = round(min(lons), 4), round(max(lons), 4)
    return out


# ---------------------------------------------------------------------------------------------------------------
# Wellness files


def day_bounds(day: dt.date) -> tuple[dt.datetime, dt.datetime]:
    """Local midnight to midnight of [day]."""
    start = local_dt(day, 0)
    return start, start + dt.timedelta(days=1)


def set_bounds(obj: dict, day: dt.date, prefix: str, gmt="GMT", local="Local", end_local=None):
    start, end = day_bounds(day)
    if end_local is not None:
        end = end_local
    for key, moment in ((f"{prefix}Start", start), (f"{prefix}End", end)):
        for suffix, value in ((gmt, to_gmt(moment)), (local, moment)):
            for k in (f"{key}Time{suffix}", f"{key}Timestamp{suffix}", f"{key}{suffix}"):
                if isinstance(obj.get(k), str):
                    obj[k] = fmt_like(obj[k], value)


def sleep_event(ev: dict, p: Day):
    for k in ("eventStartTimeGmt",):
        if ev.get(k):
            ev[k] = fmt_like(ev[k], to_gmt(p.sleep_start))
    if ev.get("eventStartTimeLocal"):
        ev["eventStartTimeLocal"] = fmt_like(ev["eventStartTimeLocal"], p.sleep_start)
    if ev.get("eventUpdateTimeGmt"):
        ev["eventUpdateTimeGmt"] = fmt_like(ev["eventUpdateTimeGmt"], to_gmt(p.sleep_end) + dt.timedelta(minutes=37))
    span = int((p.sleep_end - p.sleep_start).total_seconds() * 1000)
    put(ev, "durationInMilliseconds", span)
    put(ev, "durationInMillis", span)
    put(ev, "bodyBatteryImpact", p.bb_charged)
    put(ev, "timezoneOffset", int(TZ.total_seconds() * 1000))


def make_daily_summary(t: dict, day: dt.date, name: str, end_local=None) -> dict:
    rng = rng_for(name)
    p = person(day)
    out = fill(t, rng, day_when(day, rng))
    put(out, "calendarDate", day.isoformat())
    set_bounds(out, day, "wellness", gmt="Gmt", local="Local", end_local=end_local)
    end = end_local or day_bounds(day)[1]
    put(out, "durationInMilliseconds", int((end - day_bounds(day)[0]).total_seconds() * 1000))
    values = {
        "totalSteps": p.steps, "totalDistanceMeters": p.distance, "wellnessDistanceMeters": p.distance,
        "restingHeartRate": p.rhr, "minHeartRate": p.min_hr, "maxHeartRate": p.max_hr, "minAvgHeartRate": p.min_hr + 3,
        "maxAvgHeartRate": p.max_hr - 4, "lastSevenDaysAvgRestingHeartRate": p.rhr + 1,
        "averageStressLevel": p.stress, "maxStressLevel": p.max_stress, "bodyBatteryHighestValue": p.bb_high,
        "bodyBatteryLowestValue": p.bb_low, "bodyBatteryMostRecentValue": p.bb_latest,
        "bodyBatteryChargedValue": p.bb_charged, "bodyBatteryDrainedValue": p.bb_drained,
        "bodyBatteryDuringSleep": p.bb_charged, "bodyBatteryAtWakeTime": p.bb_high,
        "moderateIntensityMinutes": p.moderate, "vigorousIntensityMinutes": p.vigorous,
        "activeKilocalories": float(p.kcal_active), "bmrKilocalories": float(p.kcal_bmr),
        "totalKilocalories": float(p.kcal_active + p.kcal_bmr), "averageSpo2": float(p.spo2_avg),
        "avgWakingRespirationValue": float(p.resp_avg), "latestRespirationValue": float(p.resp_avg - 1),
        "sleepingSeconds": p.sleep_seconds, "measurableAsleepDuration": p.sleep_seconds,
        "floorsAscended": round(p.floors_up + rng.random(), 3), "floorsDescended": round(p.floors_down + rng.random(), 3),
    }
    for k, v in values.items():
        put(out, k, v)
    if out.get("floorsAscended") is not None:
        out["floorsAscendedInMeters"] = round(out["floorsAscended"] * 3.048, 3)
    if out.get("floorsDescended") is not None:
        out["floorsDescendedInMeters"] = round(out["floorsDescended"] * 3.048, 3)
    for ev in out.get("bodyBatteryActivityEventList") or []:
        sleep_event(ev, p)
    return out


EARLY_MINUTES = rng_for("early-end").randrange(15, 50)  # how far past midnight the early-morning summary reaches


def make_early_morning(t: dict) -> dict:
    """Shortly after midnight: the new day's summary with only a few minutes of data."""
    day = DAY + dt.timedelta(days=1)
    out = make_daily_summary(t, day, "usersummary_early", end_local=local_dt(day, EARLY_MINUTES * 60))
    r = rng_for("early-values")
    steps = r.randint(12, 90)
    bmr = float(round(person(day).kcal_bmr * EARLY_MINUTES / 1440))
    values = {
        "totalSteps": steps, "totalDistanceMeters": round(steps * 0.76), "wellnessDistanceMeters": round(steps * 0.76),
        "activeKilocalories": 0.0, "bmrKilocalories": bmr, "totalKilocalories": bmr, "moderateIntensityMinutes": 0,
        "vigorousIntensityMinutes": 0, "sedentarySeconds": EARLY_MINUTES * 60 - r.randint(60, 300),
        "floorsAscended": 0.0, "floorsDescended": 0.0, "floorsAscendedInMeters": 0.0, "floorsDescendedInMeters": 0.0,
        "bodyBatteryChargedValue": r.randint(1, 4), "bodyBatteryDrainedValue": 0, "sleepingSeconds": 0,
    }
    level = r.randint(18, 40)
    values.update({"bodyBatteryLowestValue": level, "bodyBatteryHighestValue": level + values["bodyBatteryChargedValue"],
                   "bodyBatteryMostRecentValue": level + values["bodyBatteryChargedValue"]})
    for k, v in values.items():
        put(out, k, v)
    evening = to_gmt(local_dt(DAY, r.uniform(19 * 3600, 23 * 3600)))
    for k in ("bodyBatteryDynamicFeedbackEvent", "endOfDayBodyBatteryDynamicFeedbackEvent"):
        ev = out.get(k) or {}
        if ev.get("eventTimestampGmt"):
            ev["eventTimestampGmt"] = fmt_like(ev["eventTimestampGmt"], evening)
    return out


def make_no_wellness(t: dict) -> dict:
    """A day the watch sent nothing for: Garmin still answers with the BMR of the day."""
    day = DAY - dt.timedelta(days=47)
    out = make_daily_summary(t, day, "usersummary_no_wellness")
    bmr = float(person(day).kcal_bmr)
    put(out, "activeKilocalories", 0.0)
    put(out, "bmrKilocalories", bmr)
    put(out, "totalKilocalories", bmr)
    return out


def make_sleep(t: dict, day: dt.date, name: str) -> dict:
    rng = rng_for(name, day.isoformat())
    p = person(day)
    out = fill(t, rng, lambda _k: to_gmt(p.sleep_end) + dt.timedelta(minutes=rng.uniform(20, 70)))
    total = p.sleep_seconds
    values = {
        "calendarDate": day.isoformat(), "sleepTimeSeconds": total, "deepSleepSeconds": p.deep,
        "lightSleepSeconds": p.light, "remSleepSeconds": p.rem, "awakeSleepSeconds": p.awake_seconds,
        "sleepStartTimestampGMT": epoch_ms(to_gmt(p.sleep_start)), "sleepEndTimestampGMT": epoch_ms(to_gmt(p.sleep_end)),
        "sleepStartTimestampLocal": epoch_ms(p.sleep_start), "sleepEndTimestampLocal": epoch_ms(p.sleep_end),
        "id": epoch_ms(to_gmt(p.sleep_start)), "avgHeartRate": float(p.sleep_hr),
        "averageRespirationValue": float(p.resp_avg - 1), "awakeCount": rng.randint(0, 3),
    }
    for k, v in values.items():
        put(out, k, v)
    scores = out.get("sleepScores") or {}
    if scores.get("overall"):
        put(scores["overall"], "value", p.sleep_score)
        scores["overall"]["qualifierKey"] = qualifier(p.sleep_score)
    for key, secs in (("deepPercentage", p.deep), ("lightPercentage", p.light), ("remPercentage", p.rem)):
        if scores.get(key):
            put(scores[key], "value", round(secs * 100 / total))
    for need_key, need_day in (("sleepNeed", day), ("nextSleepNeed", day + dt.timedelta(days=1))):
        need = out.get(need_key)
        if need:
            np_ = person(need_day)
            put(need, "calendarDate", need_day.isoformat())
            put(need, "baseline", np_.sleep_baseline)
            put(need, "actual", np_.sleep_need)
            start = rng.randrange(-60, 90, 5)
            put(need, "recommendedBedtimeStartMins", start)
            put(need, "recommendedBedtimeEndMins", start + 20)
            if need.get("timestampGmt"):
                moment = to_gmt(person(need_day - dt.timedelta(days=1)).sleep_end) + dt.timedelta(minutes=34)
                need["timestampGmt"] = fmt_like(need["timestampGmt"], moment)
    align = out.get("sleepAlignment")
    if align:
        put(align, "calendarDate", day.isoformat())
        mid = (p.sleep_start + (p.sleep_end - p.sleep_start) / 2) - local_dt(day, 0)
        put(align, "lastSleepMidpointMins", round(mid.total_seconds() / 60))
        start = -rng.randrange(120, 200, 5)
        end = start + 480
        put(align, "optimalSleepWindowStartMins", start)
        put(align, "optimalSleepWindowEndMins", end)
        put(align, "optimalSleepWindowMidpointMins", (start + end) // 2)
        put(align, "sleepNeedBaselineMins", p.sleep_baseline)
    return out


def make_hrv_summary(t: dict, day: dt.date, rng: random.Random, readings: list[int] | None = None) -> dict:
    p = person(day)
    out = fill(t, rng, lambda _k: to_gmt(p.sleep_end) + dt.timedelta(minutes=rng.uniform(5, 50)))
    put(out, "calendarDate", day.isoformat())
    avg = round(sum(readings) / len(readings)) if readings else p.hrv_avg
    put(out, "lastNightAvg", avg)
    put(out, "lastNight5MinHigh", max(readings) if readings else p.hrv_high)
    week = [person(day - dt.timedelta(days=i)).hrv_avg for i in range(7)]
    put(out, "weeklyAvg", round(sum(week) / 7))
    base = out.get("baseline")
    if base:
        put(base, "lowUpper", 38)
        put(base, "balancedLow", 42)
        put(base, "balancedUpper", 66)
        put(base, "markerValue", round((avg - 30) / 50, 4))
    if out.get("status") is not None:
        out["status"] = "BALANCED" if avg >= 42 else "UNBALANCED"
    return out


def timeline(start: dt.datetime, step_s: int, n: int) -> list[int]:
    return [epoch_ms(to_gmt(start)) + i * step_s * 1000 for i in range(n)]


# ---------------------------------------------------------------------------------------------------------------
# One builder per fixture file


def load(name: str, base: Path = FULL):
    return json.loads((base / name).read_text())


def build_index(t: dict) -> dict:
    """Endpoint list of the capture: same endpoints, dates moved with the capture day."""
    old_day = dt.date.fromisoformat(t["day"])
    shift = DAY - old_day

    def move(s: str) -> str:
        return re.sub(r"\d{4}-\d{2}-\d{2}", lambda m: (dt.date.fromisoformat(m.group()) + shift).isoformat(), s)

    def walk(v):
        if isinstance(v, dict):
            return {k: walk(x) for k, x in v.items()}
        if isinstance(v, list):
            return [walk(x) for x in v]
        if isinstance(v, str):
            return move(v)
        return v

    out = walk(t)
    captured = to_gmt(local_dt(DAY + dt.timedelta(days=1), rng_for("index").uniform(7 * 3600, 21 * 3600)))
    out["captured"] = fmt_like(t["captured"], captured)
    out["day"] = DAY.isoformat()
    for ep in out.get("endpoints", {}).values():
        ep["path"] = re.sub(r"/activity-service/activity/\d+", lambda _m: "/activity-service/activity/{id}",
                            ep.get("path", ""))
    for sport in DETAIL_SPORTS:
        for suffix in ("summary", "details"):
            ep = out.get("endpoints", {}).get(f"activity_{sport}_{suffix}")
            if ep and "{id}" in ep.get("path", ""):
                ep["path"] = ep["path"].replace("{id}", str(detail_act(sport).id))
    return out


def build_hr_day(t: dict) -> dict:
    rng = rng_for("heart_rate_day")
    p = person(DAY)
    out = fill(t, rng, day_when(DAY, rng))
    put(out, "calendarDate", DAY.isoformat())
    start, end = day_bounds(DAY)
    out["startTimestampGMT"] = fmt_like(t["startTimestampGMT"], to_gmt(start))
    out["startTimestampLocal"] = fmt_like(t["startTimestampLocal"], start)
    out["endTimestampGMT"] = fmt_like(t["endTimestampGMT"], to_gmt(end))
    out["endTimestampLocal"] = fmt_like(t["endTimestampLocal"], end)
    values = out["heartRateValues"]
    step = 86400 // len(values)
    times = timeline(start, step, len(values))
    sleep_from = epoch_ms(to_gmt(p.sleep_start))
    sleep_to = epoch_ms(to_gmt(p.sleep_end))
    for i, row in enumerate(values):
        row[0] = times[i]
        if row[1] is not None:
            asleep = sleep_from <= times[i] <= sleep_to
            base = p.sleep_hr if asleep else p.rhr + 22
            row[1] = max(p.min_hr, min(p.max_hr, round(base + rng.uniform(-6, 9 if asleep else 30))))
    present = [r[1] for r in values if r[1] is not None]
    put(out, "restingHeartRate", p.rhr)
    put(out, "minHeartRate", min(present))
    put(out, "maxHeartRate", max(present))
    put(out, "lastSevenDaysAvgRestingHeartRate", p.rhr + 1)
    return out


def build_body_battery(t: list) -> list:
    out = []
    n = len(t)
    for i, item in enumerate(t):
        day = DAY - dt.timedelta(days=n - 1 - i)
        p = person(day)
        rng = rng_for("body_battery", day.isoformat())
        o = fill(item, rng, day_when(day, rng))
        put(o, "date", day.isoformat())
        start, end = day_bounds(day)
        for k, v in (("startTimestampGMT", to_gmt(start)), ("startTimestampLocal", start),
                     ("endTimestampGMT", to_gmt(end)), ("endTimestampLocal", end)):
            if isinstance(o.get(k), str):
                o[k] = fmt_like(o[k], v)
        put(o, "charged", p.bb_charged)
        put(o, "drained", p.bb_drained)
        arr = o.get("bodyBatteryValuesArray") or []
        times = sorted(rng.uniform(0, 86400) for _ in arr)
        for j, row in enumerate(arr):
            row[0] = epoch_ms(to_gmt(start)) + round(times[j]) * 1000
            if row[1] is not None:
                row[1] = rng.randint(p.bb_low, p.bb_high)
        for ev in o.get("bodyBatteryActivityEvent") or []:
            if ev.get("eventType") == "SLEEP":
                sleep_event(ev, p)
        out.append(o)
    return out


def build_v2(t: dict) -> dict:
    out = copy.deepcopy(t)
    data = out["data"]
    n = len(data)
    for i, item in enumerate(data):
        day = DAY - dt.timedelta(days=n - 1 - i)
        p = person(day)
        rng = rng_for("dailysummaries_v2", day.isoformat())
        o = fill(item, rng, day_when(day, rng))
        put(o, "calendarDate", day.isoformat())
        chron = o.get("wellnessChronology") or {}
        start, end = day_bounds(day)
        for k, v in (("startTimestampGmt", to_gmt(start)), ("startTimestampLocal", start),
                     ("endTimestampGmt", to_gmt(end)), ("endTimestampLocal", end)):
            if isinstance(chron.get(k), str):
                chron[k] = fmt_like(chron[k], v)
        put(chron, "totalDurationInMillis", 86_400_000)
        steps = ((o.get("movement") or {}).get("steps")) or {}
        put(steps, "value", p.steps)
        put(steps, "distanceInMeters", float(p.distance))
        hr = o.get("heartRate") or {}
        put(hr, "restingValue", p.rhr)
        put(hr, "minValue", p.min_hr)
        put(hr, "maxValue", p.max_hr)
        bb = o.get("bodyBattery") or {}
        put(bb, "maxValue", p.bb_high)
        put(bb, "minValue", p.bb_low)
        put(bb, "latestValue", p.bb_latest)
        put(bb, "chargedValue", p.bb_charged)
        put(bb, "drainedValue", p.bb_drained)
        for ev in bb.get("activityEvents") or []:
            if ev.get("eventType") == "SLEEP":
                sleep_event(ev, p)
        cal = o.get("calories") or {}
        put(cal, "burnedActive", p.kcal_active)
        put(cal, "burnedResting", p.kcal_bmr)
        put(cal, "burnedTotal", p.kcal_active + p.kcal_bmr)
        im = o.get("intensityMinutes") or {}
        put(im, "moderate", p.moderate)
        put(im, "vigorous", p.vigorous)
        put(o.get("stress") or {}, "avgLevel", p.stress)
        put(o.get("stress") or {}, "maxLevel", p.max_stress)
        data[i] = o
    return out


def build_range(t: list, name: str, per_day) -> list:
    n = len(t)
    out = []
    for i, item in enumerate(t):
        day = DAY - dt.timedelta(days=n - 1 - i)
        rng = rng_for(name, day.isoformat())
        o = fill(item, rng, day_when(day, rng))
        put(o, "calendarDate", day.isoformat())
        per_day(o, person(day), rng)
        out.append(o)
    return out


def steps_day(o, p, _rng):
    put(o, "totalSteps", p.steps)
    put(o, "totalDistance", p.distance)


def stress_day(o, p, rng):
    v = o.get("values") or {}
    put(v, "overallStressLevel", p.stress)
    parts = [rng.random() for _ in range(4)]
    awake = 86400 - p.sleep_seconds - p.awake_seconds - rng.randint(3600, 9000)
    for k, part in zip(("restStressDuration", "lowStressDuration", "mediumStressDuration", "highStressDuration"),
                       parts):
        put(v, k, round(awake * part / sum(parts) / 60) * 60)


def build_sleep_list(t: list) -> list:
    n = len(t)
    return [make_sleep(item, DAY - dt.timedelta(days=n - 1 - i), "sleep_summaries") for i, item in enumerate(t)]


def build_hrv_day(t: dict) -> dict:
    rng = rng_for("hrv_day")
    p = person(DAY)
    out = fill(t, rng, day_when(DAY, rng))
    readings = out.get("hrvReadings") or []
    values = []
    for i, r in enumerate(readings):
        moment = p.sleep_start + dt.timedelta(minutes=2 + 5 * i)
        r["readingTimeGMT"] = fmt_like(r["readingTimeGMT"], to_gmt(moment))
        r["readingTimeLocal"] = fmt_like(r["readingTimeLocal"], moment)
        r["hrvValue"] = round(p.hrv_avg + 14 * math.sin(i / 7) + rng.uniform(-6, 6))
        values.append(r["hrvValue"])
    for prefix, start, end in (("sleep", p.sleep_start, p.sleep_end),
                               ("", p.sleep_start, p.sleep_start + dt.timedelta(minutes=5 * len(readings) + 2))):
        for edge, moment in (("Start", start), ("End", end)):
            for suffix, value in (("GMT", to_gmt(moment)), ("Local", moment)):
                key = f"{prefix}{edge}Timestamp{suffix}" if prefix else f"{edge.lower()}Timestamp{suffix}"
                if isinstance(out.get(key), str):
                    out[key] = fmt_like(out[key], value)
    out["hrvSummary"] = make_hrv_summary(t["hrvSummary"], DAY, rng, values)
    created = out["hrvSummary"].get("createTimeStamp")
    if created:
        out["hrvSummary"]["createTimeStamp"] = fmt_like(created, to_gmt(p.sleep_end) + dt.timedelta(minutes=41))
    return out


def build_hrv_week(t: dict) -> dict:
    rng = rng_for("hrv_daily_week")
    out = fill(t, rng, day_when(DAY, rng))
    items = t["hrvSummaries"]
    n = len(items)
    out["hrvSummaries"] = [
        make_hrv_summary(item, DAY - dt.timedelta(days=n - 1 - i), rng_for("hrv_week", i)) for i, item in enumerate(items)
    ]
    return out


def build_spo2(t: dict) -> dict:
    rng = rng_for("spo2")
    p = person(DAY)
    tomorrow = person(DAY + dt.timedelta(days=1))
    out = fill(t, rng, day_when(DAY, rng))
    put(out, "calendarDate", DAY.isoformat())
    start, end = day_bounds(DAY)
    moments = {
        "start": start, "end": end, "latestSpO2": end, "sleepStart": p.sleep_start, "sleepEnd": p.sleep_end,
        "tomorrowSleepStart": tomorrow.sleep_start, "tomorrowSleepEnd": tomorrow.sleep_end,
    }
    for prefix, moment in moments.items():
        for suffix, value in (("GMT", to_gmt(moment)), ("Local", moment)):
            key = f"{prefix}Timestamp{suffix}"
            if isinstance(out.get(key), str):
                out[key] = fmt_like(out[key], value)
    put(out, "averageSpO2", float(p.spo2_avg))
    put(out, "avgSleepSpO2", float(p.spo2_avg - 1))
    put(out, "avgTomorrowSleepSpO2", float(tomorrow.spo2_avg - 1))
    put(out, "lastSevenDaysAvgSpO2", float(p.spo2_avg))
    put(out, "lowestSpO2", p.spo2_avg - rng.randint(3, 6))
    put(out, "latestSpO2", p.spo2_avg - rng.randint(0, 2))
    altitude = rng.uniform(4, 30)
    for key, cols in (("monitoringEnvironmentValues", 2), ("spO2HourlyAverages", 3)):
        rows = out.get(key) or []
        times = timeline(start, 86400 // max(1, len(rows)), len(rows))
        for i, row in enumerate(rows):
            row[0] = times[i]
            if cols == 2 and row[1] is not None:
                row[1] = round(altitude + rng.uniform(-3, 3), 1)
            if cols == 3:
                if row[1] is not None:
                    row[1] = p.spo2_avg + rng.randint(-3, 2)
                if row[2] is not None:
                    row[2] = round(altitude + rng.uniform(-3, 3), 3)
    return out


def build_maxmet(t: list) -> list:
    rng = rng_for("maxmet")
    days = sorted(rng.sample(range(28), len(t)))
    out = []
    for i, item in enumerate(t):
        day = DAY - dt.timedelta(days=27 - days[i])
        o = fill(item, rng, lambda _k, d=day: local_dt(d, 0))
        vo2 = round(rng.uniform(44.0, 47.5), 1)
        for sport in ("generic", "cycling"):
            g = o.get(sport)
            if g:
                put(g, "calendarDate", day.isoformat())
                put(g, "vo2MaxPreciseValue", vo2)
                put(g, "vo2MaxValue", float(round(vo2)))
        out.append(o)
    return out


def build_fitness_age(t: dict) -> dict:
    rng = rng_for("fitness_age")
    out = fill(t, rng, lambda _k: local_dt(DAY, 0))
    age = rng.randint(29, 46)
    fitness = round(age - rng.uniform(1, 5), 3)
    put(out, "chronologicalAge", age)
    put(out, "fitnessAge", fitness)
    put(out, "previousFitnessAge", round(fitness + rng.uniform(0, 0.6), 3))
    put(out, "achievableFitnessAge", round(fitness - rng.uniform(1.5, 4), 3))
    comps = out.get("components") or {}
    rhr = comps.get("rhr")
    if rhr:
        put(rhr, "value", person(DAY).rhr)
    body_fat = comps.get("bodyFat")
    if body_fat:
        value = round(rng.uniform(17, 24), 1)
        target = round(rng.uniform(13, 16.5), 1)
        put(body_fat, "value", value)
        put(body_fat, "targetValue", target)
        put(body_fat, "improvementValue", round(value - target, 1))
        put(body_fat, "lastMeasurementDate", WEIGH_INS[-1][0].date().isoformat())
    for key, target in (("vigorousMinutesAvg", 75), ("vigorousDaysAvg", 3)):  # Garmin's targets
        c = comps.get(key)
        if c:
            put(c, "targetValue", target)
            put(c, "value", round(rng.uniform(0.4, 0.95) * target, 1))
    return out


def build_hr_zones(t: list) -> list:
    rng = rng_for("hr_zones")
    out = fill(t, rng, day_when(DAY, rng))
    max_hr = rng.randint(184, 196)
    for o in out:
        put(o, "maxHeartRateUsed", max_hr)
        put(o, "lactateThresholdHeartRateUsed", round(max_hr * 0.89))
        for i, share in enumerate((0.5, 0.6, 0.7, 0.8, 0.9), 1):
            put(o, f"zone{i}Floor", round(max_hr * share))
    return out


def build_user_settings(t: dict) -> dict:
    out = copy.deepcopy(t)
    out["displayName"] = DISPLAY_NAME
    return out


def build_sleep_coach(t: dict) -> dict:
    """A hand-written edge-case fixture, not a capture (bedtimes before and past midnight, an unknown
    adjustment key, sleep need going up and down): its values are kept as they are and only its days move into
    the invented period, whole days at a time, so the times of day the tests read stay the same."""
    shift = DAY - dt.date.fromisoformat(t["calendarDate"])

    def walk(v, key=None):
        if isinstance(v, dict):
            return {k: walk(x, k) for k, x in v.items()}
        if isinstance(v, list):
            return [walk(x, key) for x in v]
        if key in ("userProfilePk", "userId"):
            return USER_ID
        if key == "deviceId":
            return DEVICE_ID
        if is_time_value(v):
            if isinstance(v, str) and DATE_RE.match(v):
                return (dt.date.fromisoformat(v) + shift).isoformat()
            moment = (dt.datetime.fromtimestamp(v / 1000, UTC).replace(tzinfo=None) if isinstance(v, (int, float))
                      else dt.datetime.fromisoformat(v.replace(" ", "T")))
            return fmt_like(v, moment + shift)
        return v

    return walk(t)


FIRST_WEIGHT_DAY = DAY - dt.timedelta(days=363)  # the year range of the capture
WEIGH_INS: list[tuple[dt.datetime, float]] = []


def build_weigh_ins(range_shape: dict, all_shape: list):
    """Weigh-ins (oldest first): as many days in the year range as the range file has (with the same number of
    weigh-ins per day), and enough before the range for the "all" file and the range's previous weigh-in."""
    rng = rng_for("weigh-ins")
    counts = [len(s["allWeightMetrics"]) for s in range_shape["dailyWeightSummaries"]][::-1]
    offsets = sorted(rng.sample(range(1, 363), len(counts) - 1)) + [363]
    before = max(1, len(all_shape) - sum(counts))
    plan = [(-(before - i) * rng.randint(9, 16), 1) for i in range(before)] + list(zip(offsets, counts))
    kg = rng.uniform(74, 79)
    for offset, count in sorted(plan):
        day = FIRST_WEIGHT_DAY + dt.timedelta(days=offset)
        for j in range(count):
            kg += rng.uniform(-0.6, 0.5)
            WEIGH_INS.append((local_dt(day, rng.uniform(6 * 3600, 9 * 3600) + j * 4000), round(kg, 1)))

HEIGHT_M = 1.79


def weigh_in(t: dict, moment: dt.datetime, kg: float, delta: float, rng: random.Random) -> dict:
    o = fill(t, rng, lambda _k: moment)
    fat = round(rng.uniform(17.0, 21.0), 1)
    values = {
        "weight": kg * 1000.0, "bmi": round(kg / HEIGHT_M**2, 1), "bodyFat": fat, "bodyWater": round(62 - fat * 0.3, 1),
        "boneMass": round(kg * 45) // 10 * 10, "muscleMass": round(kg * 440) // 10 * 10,
        "weightDelta": round(delta * 1000, 1), "calendarDate": moment.date().isoformat(),
        "date": epoch_ms(moment), "timestampGMT": epoch_ms(to_gmt(moment)),
        "samplePk": epoch_ms(to_gmt(moment)) + rng.randint(1000, 40000),
    }
    for k, v in values.items():
        put(o, k, v)
    return o


def build_weight_range(t: dict) -> dict:
    rng = rng_for("weight_range")
    out = fill(t, rng, day_when(DAY, rng))
    by_day: dict[dt.date, list] = {}
    for i, (moment, kg) in enumerate(WEIGH_INS):
        by_day.setdefault(moment.date(), []).append((moment, kg, kg - WEIGH_INS[i - 1][1] if i else 0.0))
    first_day = FIRST_WEIGHT_DAY
    in_range = [d for d in sorted(by_day, reverse=True) if d >= first_day]
    summaries = t["dailyWeightSummaries"]
    assert len(in_range) >= len(summaries), (len(in_range), len(summaries))
    for st, day in zip(summaries, in_range):
        rows = by_day[day][-len(st["allWeightMetrics"]):] if st["allWeightMetrics"] else []
        o = fill(st, rng, lambda _k: local_dt(day, 0))
        o["allWeightMetrics"] = [weigh_in(st["allWeightMetrics"][0], m, kg, dlt, rng) for m, kg, dlt in rows]
        latest = rows[-1]
        if o.get("latestWeight"):
            o["latestWeight"] = weigh_in(st["latestWeight"], latest[0], latest[1], latest[2], rng)
        kgs = [kg for _, kg, _ in rows]
        put(o, "maxWeight", max(kgs) * 1000.0)
        put(o, "minWeight", min(kgs) * 1000.0)
        put(o, "numOfWeightEntries", len(rows))
        put(o, "summaryDate", day.isoformat())
        out_list = out.setdefault("_summaries", [])
        out_list.append(o)
    out["dailyWeightSummaries"] = out.pop("_summaries")
    before = [(m, kg) for m, kg in WEIGH_INS if m.date() < first_day]
    if t.get("previousDateWeight"):
        m, kg = before[-1]
        out["previousDateWeight"] = weigh_in(t["previousDateWeight"], m, kg, rng.uniform(-0.5, 0.5), rng)
    set_total_average(out, t["totalAverage"], first_day)
    return out


def set_total_average(out: dict, t: dict, first_day: dt.date):
    entries = [e for s in out["dailyWeightSummaries"] for e in s["allWeightMetrics"]]
    avg = copy.deepcopy(out.get("totalAverage") or t)
    for k in ("bmi", "bodyFat", "bodyWater", "boneMass", "muscleMass", "weight"):
        if avg.get(k) is not None:
            vals = [e[k] for e in entries if e.get(k) is not None]
            mean = sum(vals) / len(vals)
            avg[k] = round(mean) if isinstance(t[k], int) else round(mean, 2 if k == "weight" else 1)
    put(avg, "from", epoch_ms(local_dt(first_day, 0)))
    put(avg, "until", epoch_ms(local_dt(DAY + dt.timedelta(days=1), 0)) - 1)
    out["totalAverage"] = avg


def build_weight_all(t: list) -> list:
    rng = rng_for("weight_all")
    rows = list(enumerate(WEIGH_INS))[::-1]
    assert len(rows) >= len(t)
    return [
        weigh_in(item, m, kg, kg - WEIGH_INS[i - 1][1] if i else 0.0, rng)
        for item, (i, (m, kg)) in zip(t, rows)
    ]


def build_search_page(t: list) -> list:
    shapes = {}
    for item in t:
        sport = item["activityType"]["typeKey"]
        if sport not in shapes or len(item) > len(shapes[sport]):
            shapes[sport] = item
    assert set(shapes) == set(SPORTS), set(shapes) ^ set(SPORTS)
    assert len(t) == len(ACTS)
    return [make_search_item(shapes[a.sport], a) for a in ACTS]


# ---------------------------------------------------------------------------------------------------------------
# Trimmed test copies


def trim(full, shape):
    """[full] cut to [shape]: its keys, list lengths (prefix) and nulls."""
    if shape is None:
        return None
    if isinstance(shape, dict):
        return {k: trim(full[k], v) for k, v in shape.items()}
    if isinstance(shape, list):
        assert len(full) >= len(shape)
        return [trim(full[i], v) for i, v in enumerate(shape)]
    return full


def build_test_search(t: list) -> list:
    out = []
    for item, a in zip(t, ACTS):
        assert item["activityType"]["typeKey"] == a.sport, (item["activityType"]["typeKey"], a.sport)
        out.append(make_search_item(item, a))
    return out


def build_test_weight_range(full: dict, t: dict) -> dict:
    out = trim(full, t)
    set_total_average(out, t["totalAverage"], FIRST_WEIGHT_DAY)
    return out


# ---------------------------------------------------------------------------------------------------------------


def write(path: Path, data, indent):
    text = json.dumps(data, indent=indent, ensure_ascii=False)
    path.write_text(text + ("\n" if path.read_text().endswith("\n") else ""))


def detect_indent(path: Path):
    text = path.read_text()
    m = re.search(r"\n( +)\S", text)
    return len(m.group(1)) if m else None


def main():
    builders = {
        "index.json": build_index,
        "usersummary_daily.json": lambda t: make_daily_summary(t, DAY, "usersummary_daily"),
        "usersummary_daily_early_morning.json": make_early_morning,
        "usersummary_daily_no_wellness.json": make_no_wellness,
        "dailysummaries_v2_week.json": build_v2,
        "steps_daily_28d.json": lambda t: build_range(t, "steps", steps_day),
        "stress_daily_28d.json": lambda t: build_range(t, "stress", stress_day),
        "sleep_day.json": lambda t: make_sleep(t, DAY, "sleep_day"),
        "sleep_summaries_week.json": build_sleep_list,
        "sleep_coach_day.json": build_sleep_coach,
        "hrv_day.json": build_hrv_day,
        "hrv_daily_week.json": build_hrv_week,
        "heart_rate_day.json": build_hr_day,
        "body_battery_week.json": build_body_battery,
        "spo2_acclimation_day.json": build_spo2,
        "maxmet_28d.json": build_maxmet,
        "fitness_age_day.json": build_fitness_age,
        "hr_zones.json": build_hr_zones,
        "user_settings.json": build_user_settings,
        "weight_range_year.json": build_weight_range,
        "weight_all_year.json": build_weight_all,
        # A range without weigh-ins (more than 31 days before the first one): 200, an empty list and
        # no previousDateWeight; kept as written (#46).
        "weight_range_empty.json": lambda t: t,
        "activity_search_page.json": build_search_page,
        "hydration_daily_week.json": lambda t: t,
        "wellness_activities_28d.json": lambda t: t,
    }
    for sport in DETAIL_SPORTS:
        builders[f"activity_{sport}_summary.json"] = lambda t, s=sport: make_activity_summary(t, detail_act(s))
        builders[f"activity_{sport}_details.json"] = lambda t, s=sport: make_details(t, detail_act(s))
    build_weigh_ins(load("weight_range_year.json"), load("weight_all_year.json"))
    names = sorted(p.name for p in FULL.glob("*.json"))
    assert set(names) == set(builders), set(names) ^ set(builders)
    built = {}
    for name in names:
        path = FULL / name
        built[name] = builders[name](load(name))
        write(path, built[name], detect_indent(path))
    for test_name, src in TEST_COPIES.items():
        (TEST / test_name).write_text((FULL / src).read_text())
    for test_name, src in TEST_TRIMMED.items():
        path = TEST / test_name
        shape = load(test_name, TEST)
        data = build_test_weight_range(built[src], shape) if test_name == "weight_range.json" else trim(built[src], shape)
        write(path, data, detect_indent(path))
    write(TEST / "activity_search.json", build_test_search(load("activity_search.json", TEST)),
          detect_indent(TEST / "activity_search.json"))
    for test_name, sport in (("activity_details_wakesurfing.json", "wakesurfing"),
                             ("activity_details_indoor.json", "indoor_cardio")):
        path = TEST / test_name
        write(path, make_details(load(test_name, TEST), detail_act(sport)), detect_indent(path))
    print(f"DAY {DAY} ({DAY:%A}); activities:", {s: sum(a.sport == s for a in ACTS) for s in SPORTS})
    for a in ACTS[:3]:
        print(f"  slot {a.slot} {a.sport} id {a.id} start {a.start_local} local, {a.start_gmt} GMT, {a.elapsed} s")
    for s in DETAIL_SPORTS:
        a = detail_act(s)
        print(f"  {s}: slot {a.slot} id {a.id} start {a.start_local} local")


if __name__ == "__main__":
    main()
