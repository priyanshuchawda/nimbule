# Route 133A DOWN master timetable

Direction: Sainathnagar Columbia Hospital → Ma.Na.Pa Bhavan.

The long-form master is built from the completed ADB screenshot/OCR captures in `captures/transit-timetables/`, then overlaid with the owner's correction screenshots in `133a-down-manual-time-corrections.csv`. Raw captures remain unchanged. The correction audit records whether each item was added, removed, already absent, or was a duplicate OCR sighting.

The owner confirmed that the service departing Columbia Hospital at 23:50 continues after midnight. Therefore, `00:xx` records are retained; the owner's clarification overrides any screenshot instruction to remove them. The OCR capture did not normalize Sos Jog Engineering's `00:05`, `00:25`, and `00:45` rows into its CSV, so they are included as owner-confirmed additions. `5 Wa Mile 00:04` is also an owner-confirmed addition.

The owner also confirmed the terminal offset Kumbharwada → Ma.Na.Pa Bhavan is +2 minutes. The 41 Ma.Na.Pa terminal arrivals are derived from the corrected Kumbharwada times; they are marked `DERIVED_ARRIVAL`, not OCR captures.

The owner's full corrected Tata Guardroom list included `16:17`, which was absent from the normalized capture and from the seven-item missing list. It is preserved as a separate owner-confirmed addition. This yields 42 Tata Guardroom records. Sos Jog Engineering has 44 records after retaining its three owner-confirmed after-midnight entries. Other captured stops currently have 41 records each.

Build with `python scripts/build_133a_down_master.py`. Outputs:

- `133a-down-master-timetable.csv` — stop-ordered master with source and quality columns.
- `133a-down-correction-audit.csv` — correction/action trace.
- `133a-down-manual-time-corrections.csv` — editable correction ledger.

This is a local research/master dataset. It has not been integrated into the Android app or independently verified against a currently published PMPML timetable.

## Offline map schedule source

The offline bus-map implementation uses the owner's consolidated `133A-final-matrices.xlsx` as its trip-level source, compiled to `app/src/main/assets/bus/route-133a-schedule.json`. The matrix contains 41 journeys per direction (30 UP stop columns and 32 DOWN stop columns). It keeps the final DOWN trip's after-midnight times on a 24:xx service-day timeline so the bus can be simulated across midnight. The matrix is the coherent trip-by-trip schedule input for the estimator; the OCR master above remains a separate auditable capture/correction record and is not used to synthesize trips by matching times across stops.
