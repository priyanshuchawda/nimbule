# Nimbule

Premium home-screen glance widgets for Android — Material You capsule, weather scallop, greetings, WhatsApp previews, calendar reminders, music card, and scallop clock.

Built for personal use on Redmi 13 5G (Android 16 / HyperOS). Keeps stock MIUI Home.

## Widgets

1. **Nimbule Glance** — capsule + weather bubble (greetings / WhatsApp / calendar)
2. **Music Capsule / Vinyl / Poster** — picker widgets; same session, upright album art
3. **Nimbule Scallop Clock** — flower clock face
4. **Nimbule Context** — what’s happening now (skips music if a music widget is placed)
5. **Polaroid** — last Camera photo, tilted print
6. **Charging Flower** — scallop petals fill with phone / bud battery
7. **Lock Line** — one line for lock or a spare home page (weather · leave-by · song)

## Weather location

1. Last GPS/network fix (when permission granted)  
2. Last saved coords from a previous fix  
3. **Pune** fallback (`18.5204, 73.8567`)

## Dev

Uses **Temurin JDK 21 LTS** (`JAVA_HOME` + `scripts/java-env.sh`). App bytecode target is **17**.

```bash
./scripts/ship.sh                      # test
./scripts/ship.sh --phone              # test + install on the Redmi
./scripts/ship.sh "feat: …"            # test + commit + push origin/main
./scripts/ship.sh "feat: …" --phone    # all of the above
```

`ship.sh` runs the other scripts (`test.sh`, `commit.sh`, `push.sh`, `install-device.sh`). Git / `gh` also: `branch-new.sh`, `pr-create.sh`, `pr-merge.sh`, `issue-*.sh`.

Debug package: `app.nimbule.debug` · device serial: `1431df87`
