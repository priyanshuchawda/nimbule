# Nimbule transit data source inventory

**Inventory date:** 2026-12-06
**Repository anchor:** `7440894` (`main` before this research branch)
**Purpose:** Catalog the supplied bus/Metro data and compare its structure with Nimbule's existing schedules. This document does not change in-app departure data or claim that a feed is the current authoritative timetable.

## Local resource layout

The five original ZIPs and the later `India_GTFS-main.zip` were moved (not removed) into `research/transit-sources/archives/`. The original five were extracted under `research/transit-sources/extracted/`; the India repository was extracted under `extracted/India_GTFS-main/`, and all of its nested feed ZIPs were extracted under `extracted/India_GTFS-main-feeds/`. The two nested PMPML generator feeds were also extracted beside their original nested archives. The raw archives and extracted bulk files stay local and are ignored by Git; this inventory is the reviewable file.

| Archive | ZIP size | SHA-256 | Extracted content |
|---|---:|---|---|
| `pmpml-gtfs-main.zip` | 10,363,178 B | `7a4166361ded9ba1a6b47430f51677926f52059bd60a1ec5e36377ce9b2ee186` | PMPML GTFS generator source, API documentation, and two nested GTFS feeds |
| `mdb-3137-202611170002.zip` | 4,848,275 B | `0c3b59221a97d578b07f531355e143037dddbef48d5d18809b9f64b7975c9fb6` | Compatibility-form PMPML GTFS snapshot |
| `bus.zip` | 3,828,034 B | `ab98579897126127c1abcad979120f807a115bfa4943fbac318ca62f28aa1733` | Standard-form PMPML GTFS feed |
| `gtfs-zone-timetable-sites-main.zip` | 2,013,855 B | `df2c818e3dda1bc1966dc9a201c24a60a0eac9427e4bcbd403ee4506a6ef822a` | Static timetable website generator source, tests and fixtures |
| `metro.zip` | 151,757 B | `e89ae1f1ab33c4f58b1dd5d9137bc42d3b0ea62295eb482b8d6cca1c4bf85f05` | Pune Metro GTFS snapshot, including Purple, Aqua and Pink lines |
| `India_GTFS-main.zip` | 288,172,748 B | `9d3d6c63c3a64f1db512a7e2bf93a947d8540fd1b9eeaf1eabec8c5970d794cd` | India-wide GTFS repository snapshot, including Pune bus and Metro |
| `pmpml-bus-timetable-compress.pdf` | 247,838 B | `791b7b4a9b7d0965dbbfa75caeba8765a779ef01ff509a3429f0790701de889a` | Rehosted PMPML timetable PDF; provenance is uncertain (see live-source review) |

Archives total about 309 MB. The India archive contains 178 files and 104 folders (327,797,232 expanded bytes), including 102 nested feed ZIPs. All 102 were extracted and their members validated: 879 files, 1,795,706,579 expanded bytes. Total extracted research resources use roughly 2.1 GiB. Several feeds intentionally repeat the same data; do not treat these copies as independent corroboration.

## 1. `bus.zip` — standard PMPML GTFS

Files: `agency.txt`, `calendar.txt`, `feed_info.txt`, `routes.txt`, `shapes.txt`, `stop_times.txt`, `stops.txt`, `trips.txt`.

- Agency metadata: Pune Mahanagar Parivahan Mahamandal Limited (PMPML), `Asia/Kolkata`.
- Feed publisher: BLRTransit. Feed calendar range: **2026-11-14 through 2027-05-13**.
- Dataset size: 689 directional route records, 9,738 trips, 7,011 stops, 403,618 stop-time rows, and 115,983 shape points.
- The single `WEEKDAY` calendar row marks **all seven days** active. It has no `calendar_dates.txt` exceptions. The label therefore does not express weekday-only service.
- Route 165: 30 trips each way; route 133A: 22 each way; 149: 32 + 51; 200: 10 + 19; 376A: 2 + 4. No route whose short name is `MS20A` appears.
- The feed's `stop_times.txt` is not uniformly an exact station timetable. The companion generator marks only the first stop of each trip as a timepoint; it calculates following stop times from route distance at a configurable average speed (default 20 km/h). Ramwadi/intermediate-stop times in this generated feed are estimates, even when serialized as GTFS stop times.
- The feed contains route-level start schedules, stop sequences, IDs and shapes that are useful for route/stop matching and candidate analysis. Confirm data provenance and operational accuracy before using its times as rider promises.

## 2. `mdb-3137-202611170002.zip` — compatibility PMPML snapshot

Contains the same eight GTFS table types and row totals as `bus.zip`, but merges the directional route records into 346 bidirectional routes. It has the same agency, feed publisher, feed calendar and validity dates. Its routes/trips/shapes representation differs; agency, calendar, feed-info, stop-times and stops files match the standard feed byte-for-byte.

This snapshot matches all eight extracted tables in the nested `pmpml_gtfs_compat.zip` exactly. It is a second packaging/snapshot of that compatibility feed, not an independent timetable source.

## 3. `pmpml-gtfs-main.zip` — PMPML GTFS generator project

The outer ZIP records upstream commit `f30d5b514d4cfc33b506b2351adafab1f6e8fc27` in its ZIP comment. Its files are `.gitignore`, `LICENSE`, `README.md`, `api-doc.yaml`, `git.sh`, `gtfs_compat.py`, `gtfs_parallel.py`, `pmpml_gtfs.zip`, `pmpml_gtfs_compat.zip`, `poetry.lock`, `pre-run.sh`, `pyproject.toml`, and `run.sh`.

- The README says the generator obtains route/schedule/shape data from the Apli-PMPML (Chartr) APIs.
- `pmpml_gtfs.zip` has 8 GTFS files and matches `bus.zip` on 7 of the 8 files. Its shape file differs.
- `pmpml_gtfs_compat.zip` has 8 GTFS files and matches the `mdb-3137...` feed exactly.
- The repository declares MIT No Attribution for the software. That alone does not establish a separate license for the underlying agency/API timetable data.
- The generator source was inspected. A small, read-only route/schedule probe was run on 2026-12-06; results and usage limitations are recorded in `TRANSIT_FINDINGS_LOG.txt`.

## 4. `metro.zip` — Pune Metro GTFS

Files: `agency.txt`, `calendar.txt`, `fare_attributes.txt`, `fare_rules.txt`, `feed_info.txt`, `frequencies.txt`, `routes.txt`, `shapes.txt`, `stop_times.txt`, `stops.txt`, `trips.txt`.

- Feed publisher: India Metro (`reclaim.city`); agency: Maharashtra Metro Rail Corporation Limited.
- Feed calendar range: **2026-12-04 through 2027-12-04**, with separate Monday–Friday, Saturday and Sunday service IDs.
- 3 route records (Purple Line 1, Aqua Line 2, Pink Line 3), 1,600 trips, 44 stops, and 23,298 stop-time rows. The included geography/timetable covers more than Nimbule's current Aqua-line use.
- `frequencies.txt` has 22 entries for the Pink line; `exact_times=0` means frequency/headway service rather than guaranteed individual departure instants. Validate actual line operation before exposing it as a currently available route.
- **Cross-check passed for the current Aqua data:** Nimbule's 131-departure Vanaz/Ramwadi pattern and +17-minute District Court offset match the feed's Aqua stop times exactly for the checked direction and service day. The feed also separates weekday/Saturday/Sunday but these checked Aqua patterns are the same. This comparison supports keeping the current Aqua schedule pending broader source validation; it does not validate every Metro line or service disruption.
- Feed metadata identifies the publisher/agency but does not state a data license in the GTFS files.

## 5. `gtfs-zone-timetable-sites-main.zip` — timetable website software

The outer ZIP records upstream commit `90b056c8dd2b21a8bbf27597f8bc365caa75b486`. It contains 441 files (about 6.34 MiB extracted): Python `src/gtfs_zone_timetable_sites` (260 files), 120 GTFS test-fixture files, scripts (3), workflows, templates, maps, boundaries, locales, web assets, configuration and documentation.

The README describes a static timetable/map-site generator that consumes GTFS. The supplied `sites.yaml` examples are MBTA, Amtrak, Big Blue Bus, Columbia County, Halifax Transit and BC Ferries; it does **not** include the Pune feeds or a ready-made Pune schedule. The project software is AGPL-3.0-or-later and its repository includes separate license texts for its code/assets/fixtures. It is a useful format/validation reference, not another Pune timetable source.

## 6. `India_GTFS-main.zip` — India-wide GTFS repository snapshot

- ZIP comment identifies upstream commit `bbad4575dfb02d9899e131bddd16a5165bf84b16`. The repository README claims 103 feeds across 27 states/UTs. Its `feeds.json` is generated `2026-12-04T19:19:33Z` and contains 108 records; 102 records have archive paths, and all 102 corresponding ZIPs are present. Six catalog records have no packaged ZIP (`osrtc`, `amritsar`, `bhilwara`, `bikaner`, `jodhpur`, `kota`). The README's 103 count and catalog's 108 count disagree, but the archive is complete for every ZIP path the catalog specifies.
- The ZIP passed integrity testing. The outer repository and all 102 nested feed archives extracted successfully. The 1.7 GiB of nested GTFS files are local, ignored research resources; see `extracted/India_GTFS-main-feeds/_extraction_manifest.json` for the extraction inventory.
- Pune bus feed metadata matches `bus.zip` **byte-for-byte** (SHA-256 `ab98579897126127c1abcad979120f807a115bfa4943fbac318ca62f28aa1733`). Maharashtra's README identifies the source as `croyla/pmpml-gtfs`, MIT-0, and gives the same 689 routes, 7,011 stops, 9,738 trips, and 2026-11-14–2027-05-13 validity. This confirms the feed's stated provenance; it does not make its modeled intermediate-stop times exact.
- Pune Metro feed matches `metro.zip` **byte-for-byte** (SHA-256 `e89ae1f1ab33c4f58b1dd5d9137bc42d3b0ea62295eb482b8d6cca1c4bf85f05`), with feed version `2026-12-04-abe3fcb`. The catalog describes the source as India Metro's network data and marks it unofficial; it notes ODbL for OpenStreetMap station/track data. This is a provenance/license detail, not a newer timetable than the one already analyzed.
- The new repository therefore adds countrywide context, source notes and license metadata, but **does not add different Pune bus or Metro times** compared with the earlier archives.

The `gtfs-zone-timetable-sites-main.zip` file downloaded again later is byte-identical to the archived copy (same SHA-256); it was left in Downloads and not duplicated or deleted.

## 7. Existing Nimbule schedule material

Nimbule currently has three runtime schedule sources in Kotlin:

- `app/src/main/java/app/nimbule/data/BusPlaces.kt`: literal lists for Home, Ramwadi and Ma.Na.Pa, including bus routes 165, 133A, 149, 200, 376A and MS20A, plus the Aqua entries at Home and Ma.Na.Pa.
- `BusPlaces.kt` embeds 57 Ramwadi 165 times, 41 Ramwadi 133A, 87 route 149, 31 route 200, 6 route 376A, 4 MS20A, 57 Ma.Na.Pa 165 and 41 Ma.Na.Pa 133A times.
- `app/src/main/java/app/nimbule/data/Bus165Schedule.kt`: 65 Home/165 departures from Vadgaon Sheri toward Ma.Na.Pa.
- `app/src/main/java/app/nimbule/data/MetroAqua.kt`: 131 Aqua terminus departures generated from fixed headway periods; the Ma.Na.Pa-to-Ramwadi list adds 17 minutes for District Court.

There are also 11 reference files in `bus-timetables/`: 165 (two directions plus Ramwadi), 133A (two directions plus Ramwadi), 149, 200, 376A, MS20A, and three Metro Aqua stop/direction lists. The bus text-file headers attribute the captured times to Moovit on 2026-09-05; the Metro text comments refer to Maha Metro headways and selected Moovit checks. These are static snapshots, not a live feed. Repository search found no runtime reader of these text files: the app uses the Kotlin lists. That means some schedule information is duplicated and can drift.

## 8. Coverage and data-quality findings for later planning

1. **The feeds do not corroborate each other independently.** `bus.zip`, the PMPML generator's nested standard feed, the MDB snapshot and nested compat feed share most data byte-for-byte.
2. **The bus schedules are not interchangeable.** Nimbule's manual lists are generally longer than the GTFS trip set. For example, the hand-maintained 165-at-Ramwadi list has 57 entries through 22:11; the generated feed contains 30 trips for the corresponding direction and its modeled Ramwadi stop times end around 14:04. The 165 Home list has 65 departures versus 30 origin trips in the feed. This may reflect feed completeness, different source snapshots or estimates; it is not enough evidence to replace the existing schedule.
3. **The GTFS generator estimates intermediate travel times.** Do not treat modeled stop times at Ramwadi as exact just because the fields are called arrival/departure times.
4. **MS20A is not covered by an exact short-name match.** The feed includes a route named `METRO SHUTTLE 20`, but it must not be assumed equivalent to bus route MS20A.
5. **Metro Aqua is the strongest current candidate for reuse.** Its existing Nimbule departures were exactly reproduced from the supplied GTFS Aqua stop times at the checked stops; the feed adds service-day and other-line structure. Preserve source date and service calendar when evaluating future expansion.
6. **This inventory does not establish current real-world operations, API rights, timetable licensing or live prediction capability.** The screenshots and archives are static sources. No online verification or schedule edit was performed in this inventory pass.

## 9. Chartr schedules and live-tracker probe (2026-12-06)

See the dated entry in `TRANSIT_FINDINGS_LOG.txt`. In brief, the live tracker exposes a current vehicle list, route details and an advertised CSV download. In a one-time sample, the fleet response contained about 1,630 vehicle records, and route 165 had active records in both directions. Assignments changed between nearby snapshots. The `/api/route-details?route=165DOWN` response returned 22 stops and 30 scheduled origin departures from 06:10 through 15:10. The separate `schedule-api.chartr.in` response returned 27 departures ending 14:50. The pre-existing November GTFS route also has 30 departures ending 15:10. These are related Chartr/GTFS representations, not independent confirmation.

The Moovit PDF currently linked for route 165 gives the service span 06:10–23:25 toward Ma.Na.Pa and 05:15–22:10 toward Vadgaon Sheri, but it does not expose the full departure list in the PDF text. A separate PDF rehosted on `msrtc.org.in` lists 165 DOWN departures through 23:25, but its author/title/producer metadata and hosting provenance do not establish that it is an authentic current PMPML publication. The full-day Nimbule schedule is therefore plausible and corroborated at the first/last-service level, but the exact 65-trip list is not yet independently validated as current.

Chartr's public product material describes Pune AVLS and its official Apli PMPML listing identifies it as PMPML's official app. However, public endpoint reachability is not an API license: Chartr's Terms of Service prohibit crawling/scraping and copying/exploiting the service without express written permission. Do not bulk-harvest, repeatedly poll, redistribute, or integrate these data unless Chartr grants permission or publishes applicable open-data terms. The limited probe was one-time and no raw GPS rows, coordinates, or vehicle identifiers were retained.

## Not performed

No app source, timetable, widget, permission, wallpaper or phone state was changed. No archive was deleted. No live-data source was installed as an app dependency, no runtime network feature was added, and no commit or push was made. No broad vehicle-history collection, route-by-route crawl, or repeated live polling was performed.

## 10. Static Metro track geometry review

On 2026-12-06, queried the six directional OSM relations associated with the
three Metro route masters. The returned relations contain detailed
`railway=subway` ways in both directions: Aqua 3–4 ways per direction, Purple
9 per direction, Pink 45–46 per direction. This is substantially denser than
the GTFS `shapes.txt` (six shape IDs, 94 total points, one point per station).
The OSM ways are candidate line geometry, not proof of station-to-track
matching, operational status, or live train position. Derived data must retain
OpenStreetMap attribution and comply with ODbL. The raw query responses remain
outside the repository.

MobilityData GTFS Validator CLI 9.0.1 ran on 2026-12-06 with India country code
and date 2026-12-06; result: 0 notices and no system errors. This is a format
conformance result, not independent evidence of current timetable accuracy.
