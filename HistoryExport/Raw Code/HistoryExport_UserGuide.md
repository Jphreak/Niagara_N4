# HistoryExport - User Guide

Version v1.00 - Niagara N4.15

HistoryExport writes the histories you choose into **one wide CSV per unit**:
a timestamp column plus one column per history (zone temp, flow, damper side
by side), rolled up to a fixed interval. The default is one row per hour over
the last 365 days, which suits trend analysis outside Niagara (an AI tool,
Excel or Python).

It works on a Supervisor (imported histories) or a JACE, and it runs in the
background, so the actions return at once.

## Setup

1. Drop a Program Object anywhere in the station (for example under a
   `Tools` folder).
2. On the Imports tab add **Module `history-rt`, Package `javax.baja.history`**.
3. Add the slots from `HistoryExport_N4_v1.00_SlotSheet.txt`.
4. Paste the code, compile, save. The program fills the rollup list and
   sorts its own property sheet.

## Step by step

1. **List Histories.** This writes `HistoryExport_List_<time>.csv` to the
   output folder. It holds every history id in the station
   (`/station/history name`) with its type, logging (interval or COV), units,
   record count and first / last record. Copy the names you need from it.
2. **Fill in histories**, one line per CSV file (see below).
3. **Dry Run.** Every line and history is checked and no data is read.
   Look at `HistoryExport_DryRun_<time>.csv`:
   - `NOT FOUND`: the pattern matched no history.
   - `coversWindowStart = NO`: the history's first record is after the
     start of the window. The history ext capacity is too small, so that
     data no longer exists.
   - `EMPTY history`: the history has no records.
4. **Export.** You get one CSV per line / unit. Warnings (NOT FOUND,
   NO DATA, history starts after the window, read failures) go to the log;
   the first 10 also show in `statusWindow`.

## What to export (`histories`)

Write one line per CSV file. `#` starts a comment line.

```
<file name> : <history>, <history>, ...
```

| Example | Meaning |
|---|---|
| `VAV_101 : /BXXXXX/VAV_101_ZoneTemp, /BXXXXX/VAV_101_Flow` | Exact history ids, one column each |
| `VAV_101 : VAV_101_ZoneTemp, VAV_101_Flow` | No leading `/`: that history name on any station |
| `VAV_102 : /BXXXXX/VAV_102_*` | `*` wildcard (any case); every match gets its own column |
| `VAV_103 : temp=/BXXXXX/VAV_103_ZoneTemp, flow=/BXXXXX/VAV_103_Flow` | `label=` sets the column name (default: the history name) |

### Building once, then the points: `building =`

```
building = BXXXXX
AHU : AHU*ReturnTemp, AHU*SupplyTemp
VAV_{unit} : VAV_{unit}_ZoneTemp, VAV_{unit}_Flow, VAV_{unit}_Dmpr
```

- The station applies to every line below it, until the next `building =`
  line. `building =` with nothing after it clears it.
- Without a `*`, the value matches any station whose name contains it:
  `BXXXXX` matches `IO_BXXXXX_01` and `IO_BXXXXX_02`. With a `*`, it is used
  as the station pattern as written (`IO_BXXXXX_01*`).
- An item that starts with `/` keeps its own station, for example an
  outside-air history from another JACE.
- `station =` works the same way.
- With a building line, write only the point (`AHU*ReturnTemp`). An item
  like `/BXXXXX/AHU*ReturnTemp` has its own station part, so it ignores
  the building line and looks for a station named exactly `BXXXXX`. The
  NOT FOUND note then says `no station matches /BXXXXX`.
- If no station matches, the Dry Run CSV and the Export log list it as a note.
- Files from lines under a building line go in a sub-folder of
  `outputFolder` named after the building
  (`building = BXXXXX` -> `HistoryExport/BXXXXX/`). Lines with no building
  line above them write to `outputFolder` itself.

### One CSV per unit: `splitByUnit` (true by default)

A line with a wildcard in a history name writes one CSV per unit it
matches, not one CSV with every match:

```
building = BXXXXX
AHU : *AHU*returnTemp, *AHU*mixedTemp
```

This writes `BXXXXX/AHU/BXXXXX_AHU_01_<time>.csv`,
`BXXXXX/AHU/BXXXXX_AHU_02_<time>.csv`, and so on, each with the columns
`returnTemp` and `mixedTemp`.

- The unit is the history name up to the separator (`_ - .` or space)
  before the text after the last `*`; the rest is the point and becomes
  the column name, unless the item has a `label=`.
  `*AHU*returnTemp` on `BXXXXX_AHU_01_returnTemp` gives unit
  `BXXXXX_AHU_01` and column `returnTemp`. `*Flow` on
  `BXXXXX_VAV_101_airFlow` gives unit `BXXXXX_VAV_101` and column `airFlow`.
- A pattern ending in `*` splits after the text before that `*` and any
  number right after it. `VAV : *VAV*` writes `BXXXXX_VAV_101.csv`,
  `BXXXXX_VAV_102.csv` and so on, each with a column for every point of
  that VAV. `AHU_01 : *AHU_01*` writes one file for that AHU.
- Split lines with the same name under the same building write into the
  same file per unit. These three lines give one file per VAV, in
  `BXXXXX/VAV/`, with all three points:

  ```
  building = BXXXXX
  VAV : *VAV*zoneTemp
  VAV : *VAV*airFlow
  VAV : *VAV*damperPos
  ```

  So does the single line `VAV : *VAV*zoneTemp, *VAV*airFlow, *VAV*damperPos`.
- Items without a `*` in the history name (an outside-air temp) go in every
  unit's file.
- The name before the `:` becomes a sub-folder (inside the building's
  folder, when there is a building line). The files are named after the
  units.
- Set `splitByUnit` to false for the old layout: one CSV per line, a
  column per match.

### One file per unit: `{unit}`

```
VAV_{unit} : /BXXXXX/VAV_{unit}_ZoneTemp, /BXXXXX/VAV_{unit}_Flow, /BXXXXX/VAV_{unit}_Dmpr, /BXXXXX/OA_Temp
```

- Every history that matches the **first** `{unit}` item names a unit:
  `VAV_101_ZoneTemp` gives unit `101`, and the file is named `VAV_101`.
- Every unit gets its own file with the other items filled in.
- Columns are the part of each item after `{unit}` (`ZoneTemp`, `Flow`,
  `Dmpr`), so every file has the same headers.
- Items without `{unit}` (here `OA_Temp`) go in every file. This is handy
  for context such as outside air.
- In a `{unit}` item, `*` may only be used in the station part. To match
  any station, leave the station off: `{unit} : {unit}_ZoneTemp`.
- A unit with a missing point still gets its file. The missing item is
  listed as NOT FOUND (Dry Run CSV, Export log).

### Long lists: `listFile`

`listFile` is an optional text or CSV file in the station's Files with more
lines in the same format, for example `file:^HistoryExport/Lists/Bldg.txt`.
They are added to the `histories` slot.

## Time range and rollup

| Slot | Default | What it does |
|---|---|---|
| `daysBack` | 365 | Days to export (0 = 365) |
| `startDate` | null | AbsTime. Null = `daysBack` before `endDate` |
| `endDate` | null | AbsTime. Null = now (a time later than now = now) |
| `intervalMinutes` | 60 | Row interval. It must divide a day evenly: 1, 5, 10, 15, 30, 60, 120 ... 1440 |
| `rollup` | Average | Average, Last, Min or Max: what one row holds for a numeric or boolean history |
| `skipBadStatus` | true | Records whose status is fault, down, stale, disabled or null are left out |

- **startDate / endDate** are rounded down to an interval boundary
  (13:40 at 60 minutes = 13:00). `endDate` itself is not included: the
  last row is the interval that ends there. Tick the editor's null box to
  clear one.
- **Rows** are the start of each interval (13:00 = 13:00 to 14:00). They
  are written in station local time as `yyyy-MM-dd HH:mm`
  (`2026-03-08 13:00`), which Excel reads as a date. At the fall DST change
  the 01:00 hour shows twice. Ending now, the last row is the last full
  interval.
- **Interval-logged histories:** a row with no record stays blank. That
  shows real gaps, such as a device offline.
- **COV histories** (irregular logging): the value is held between changes,
  so every row has the value that was in effect. Average is time-weighted:
  a fan that ran 45 of 60 minutes gives 0.75. The value in effect when the
  window starts is looked up to 90 days back.
- **Booleans** are 1 / 0. With Average they give the fraction of the
  interval that was on.
- **Enum and string histories** always give the value at the end of the
  interval. Enums are written as their tag text (`occupied`).
- **Headers** carry the history's units: `zoneHeatSp (°C)`, `dischargeFlow (L/s)`.
  The files are UTF-8 with a byte-order mark, so Excel shows the `°` right.

## Output (`outputFolder`, default `file:^HistoryExport`)

| File | What |
|---|---|
| `<file name>_yyyy-MM-dd_HH-mm-ss.csv` | One per line / unit |
| `HistoryExport_DryRun_<time>.csv` | Dry Run |
| `HistoryExport_List_<time>.csv` | List Histories |

For each file name, the newest `maxArchives` files are kept (default 10,
0 = keep all). The log is `logFilePath` (default `logs/HistoryExport.log`).
A new log starts each run, and older logs are kept up to `maxArchives`.

Notes in the Dry Run CSV and the Export warnings:

| Note | Meaning |
|---|---|
| `NOT FOUND - no history matches` | The item matched nothing. Check List Histories for the exact name |
| `NO DATA in the window` | The history exists but has no good record in the range |
| `history starts <date>, after the window start - capacity too small?` | Older data was rolled off. Raise the history ext capacity (or set it to unlimited) for the next time |
| `<n> bad-status records left out` | `skipBadStatus` dropped them |
| `COV - value held between changes` | For information only |
| `READ FAILED: ...` | The history could not be read. The reason follows |

## Actions

| Action | What it does |
|---|---|
| Export | Writes the CSVs |
| Dry Run | Checks every line and history and writes the Dry Run CSV. No data is read |
| List Histories | Writes every history id in the station with type, logging, units, record count and first / last record |
| Cancel | Stops the run after the current history. Files already written stay |

`running` is true while a run is going, and a second start is refused.
Line 1 of `status` starts with `EXPORT DONE`, `DRY RUN`, `LIST DONE`,
`CANCELLED` or `FAILED`. `statusWindow` keeps the last 40 lines. If the
station restarts during a run, the run is lost: run it again.

## Speed

Only the stations your lines name are listed: the building line, or the
station part of an item. If any item has no station (`VAV_101_ZoneTemp`),
every station is listed, which takes minutes on a big Supervisor. So give
every line a building or a station. statusWindow shows how many histories
were listed, where the stations were found (for example under
`Default (All)`, next to the `byEquipSite` / `bySiteTag` groupings) and how
long it took. List Histories always lists every
station.

## Limits

- Up to 200,000 rows per file (a year at 5 minutes is about 105,000).
- Up to 5,000,000 cells (rows x columns) per file. A bigger line is
  skipped with a note; split it.

## Example: alarm remediation, one year hourly

```
building = BXXXXX
VAV : *VAV*dischargeFlow, *VAV*dischargeFlowSp, *VAV*zoneHeatSp, *VAV*zoneCoolSp
```

Leave `daysBack` at 365, `intervalMinutes` at 60, `rollup` at Average and
`splitByUnit` at true. Run Dry Run, check `coversWindowStart`, then run
Export. Each VAV gets one CSV in `HistoryExport/BXXXXX/VAV/`
(`BXXXXX_VAV_101_<time>.csv` ...) with 8,760 rows:

```
timestamp,dischargeFlow (L/s),dischargeFlowSp (L/s),zoneHeatSp (°C),zoneCoolSp (°C)
2025-12-14 07:00,151.265,135.169,21,22.5
```
