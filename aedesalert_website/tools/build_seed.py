#!/usr/bin/env python3
"""
Builds data/dengue_records.csv and data/localities.csv for AedesAlert.

WHY THIS SCRIPT EXISTS
----------------------
DOH does not publish weekly provincial dengue counts for 2026 in a downloadable form
(the EDCS weekly line list is only released through FOI requests / LGU epidemiology units).
What *is* public are DOH cumulative totals quoted in press releases. This script turns
those published anchors into a weekly series so the system has realistic data to demo:

  1. National cumulative DOH anchors (morbidity week -> cumulative cases) are interpolated
     with a monotone (PCHIP) curve and differenced into weekly national counts.
  2. Calabarzon (Region IV-A) is taken as 11.08% of the national count
     (DOH: 10,320 of 93,155 cases for Jan 4 - Aug 1, 2026).
  3. The regional weekly count is split across the five provinces with a multinomial draw
     (fixed seed) using the latest provincial breakdown DOH-CHD IV-A published
     (as of 17 Aug 2024). Lucena City is reported separately by DOH and is left out.

Every row is labelled "DOH-anchored estimate". Replace it with official EDCS data
(import a CSV from the Records page) before using AedesAlert operationally.
"""
import csv
import numpy as np
from scipy.interpolate import PchipInterpolator

SEED = 2026
LAST_WEEK = 41  # last week covered by a DOH national anchor (MW41 = Oct 11-17, 2026)

# morbidity week -> national cumulative dengue cases, 2026 (DOH figures quoted in the press)
NATIONAL_ANCHORS = {
    0: 0,
    3: 7_471,      # Jan 4-24         (DOH via GMA News / Manila Bulletin, 7 Feb 2026)
    20: 50_727,    # as of May 23     (DOH spokesperson via SunStar, 7 Jun 2026)
    30: 93_155,    # Jan 4 - Aug 1    (DOH via Philstar, 8 Aug 2026)
    34: 128_634,   # to Aug 29        (DOH via SunStar)
    35: 138_538,   # Jan 4 - Sep 5    (DOH via SunStar, 16 Sep 2026)
    37: 155_918,   # to mid-Sep       (DOH via Manila Bulletin, 22 Sep 2026)
    41: 205_347,   # Jan 4 - Oct 14   (DOH via Dengue Visual Atlas / Daily Tribune)
}
REGION_SHARE = 10_320 / 93_155          # Calabarzon share of national cases (Jan 4 - Aug 1)
LUCENA_SHARE = 320 / 14_003             # Lucena City share of the region (DOH-CHD IV-A, 17 Aug 2024)

# Latest provincial breakdown published by DOH-CHD IV-A (cases as of 17 Aug 2024)
PROVINCE_CASES_2024 = {"rizal": 4_323, "quezon": 2_880, "cavite": 2_878, "laguna": 2_435, "batangas": 1_167}

# PSA 2020 Census of Population and Housing (Quezon excludes Lucena City, matching DOH reporting units)
LOCALITIES = [
    # id,        name,                          level,    population, lat,     lon
    ("cavite",   "Cavite",                      "Province", 4_344_829, 14.2822, 120.8672),
    ("laguna",   "Laguna",                      "Province", 3_382_193, 14.2784, 121.4161),
    ("batangas", "Batangas",                    "Province", 2_908_494, 13.7565, 121.0583),
    ("rizal",    "Rizal",                       "Province", 3_330_143, 14.5863, 121.1758),
    ("quezon",   "Quezon (excl. Lucena City)",  "Province", 1_950_459, 13.9373, 121.6174),
]

cum = PchipInterpolator(list(NATIONAL_ANCHORS), list(NATIONAL_ANCHORS.values()))
national_weekly = np.diff(cum(np.arange(0, LAST_WEEK + 1)))          # weeks 1..LAST_WEEK
region_weekly = np.rint(national_weekly * REGION_SHARE).astype(int)
five_province_weekly = np.rint(region_weekly * (1 - LUCENA_SHARE)).astype(int)

ids = list(PROVINCE_CASES_2024)
shares = np.array([PROVINCE_CASES_2024[i] for i in ids], dtype=float)
shares /= shares.sum()
rng = np.random.default_rng(SEED)

rows = []
for week, total in enumerate(five_province_weekly, start=1):
    split = rng.multinomial(int(total), shares)
    for pid, cases in zip(ids, split):
        rows.append((pid, 2026, week, int(cases), "DOH-anchored estimate"))
rows.sort(key=lambda r: (r[0], r[1], r[2]))

with open("data/dengue_records.csv", "w", newline="") as f:
    w = csv.writer(f)
    w.writerow(["locality", "year", "week", "cases", "source"])
    w.writerows(rows)

with open("data/localities.csv", "w", newline="") as f:
    w = csv.writer(f)
    w.writerow(["id", "name", "level", "population", "latitude", "longitude"])
    w.writerows(LOCALITIES)

print("region MW30 cumulative:", int(region_weekly[:30].sum()), "(DOH published: 10,320)")
print("region MW41 cumulative:", int(region_weekly.sum()))
print("rows written:", len(rows))
