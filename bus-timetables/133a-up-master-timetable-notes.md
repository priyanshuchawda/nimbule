# PMPML 133A UP master timetable

The long-form master is `133a-up-master-timetable.csv`. It covers 29 stops with captured departure times, plus the terminal arrival at Sainathnagar Columbia Hospital. Times are the departure times shown by the PMPML app, except the terminal arrival, which is derived from the owner-confirmed one-minute ride from Gagan Honda Showroom.

1. Ma.Na.Pa Shramik Bhavan
2. Kumbharwada
3. Gadital
4. Pune Station Sassoon Hospital
5. Pune Station Nagar Road
6. Ruby Hall Clinic
7. Gurupasad Bungalow
8. Bund Garden
9. Yerwada
10. Gunjan Corner
11. Wadia Bungalow
12. Shastrinagar
13. Ramwadi Jakat Naka
14. Ramwadi Metro Station
15. Vadgaon Sheri Phata
16. Viman Nagar Corner
17. 5 Wa Mile
18. Tata Guardroom
19. Sunita Nagar
20. Sundarabai School
21. Ganeshnagar Anand Park
22. Karehar Company
23. Raghuveer Nagar
24. Alekar Ware Housing
25. Sos Jog Engineering
26. Vishnu Udyog
27. Sainathnagar Chowk
28. Raghoba Patil Nagar
29. Gagan Honda Showroom
30. Columbia Hospital (derived arrival)

The owner's corrections for stops 1–24 and 28–29 are applied. Stops 25–27 have exact removals applied, but the owner supplied only missing counts (34, 22 and 21) rather than the individual times; these are recorded in `133a-up-pending-time-counts.csv` and are not fabricated in the master. Duplicate OCR entries for Vishnu Udyog, Raghoba Patil Nagar and Gagan Honda Showroom collapse to one stop/time row in the master. The original screenshots and capture CSVs remain unchanged. Added and removed values are recorded in `133a-up-manual-time-corrections.csv`; the builder writes an action-by-action result to `133a-up-correction-audit.csv`. Capture completeness is recorded per source where a summary is available.

Rebuild with:

```powershell
python scripts\build_133a_up_master.py
```

This master is a research/data artifact. The app's route 133A runtime schedule remains the existing Ma.Na.Pa departure list; this work does not add per-stop 133A schedule tracking to the app.
