# Nimbule

Premium home-screen glance widgets for Android — Material You capsule, weather scallop, greetings, WhatsApp previews, calendar reminders, music card, and scallop clock.

**Official website:** [nimbule.pages.dev](https://nimbule.pages.dev)

Built for personal use on Redmi 13 5G (Android 16 / HyperOS). Requires Android 16 (API 36) or newer. Keeps stock MIUI Home.

## Widgets

1. **Nimbule Glance** — capsule + weather bubble (greetings / WhatsApp / calendar)
2. **Music Capsule / Vinyl / Poster** — picker widgets; same session, upright album art
3. **Nimbule Scallop Clock** — flower clock face
4. **Nimbule Context** — what’s happening now (skips music if a music widget is placed)
5. **Bus** — next PMPML and Aqua metro from Home, Ramwadi, or Ma.Na.Pa. Tap › to cycle stops; tap times for the list (Bus and Metro stay on separate tabs).

## Weather location

1. Last GPS/network fix (when permission granted)  
2. Last saved coords from a previous fix  
3. **Pune** fallback (`18.5204, 73.8567`)

## Dev

Uses **Temurin JDK 25 LTS** to run Gradle (`JAVA_HOME` + `scripts/java-env.sh`), with JDK 21 as a fallback. The Java toolchain is 25; app Java/Kotlin source and bytecode target is **21**.

Build stack: Gradle 9.9.3 (SHA-256 pinned wrapper), Android Gradle Plugin 9.5.3, Kotlin/Compose compiler 2.4.21, compile SDK 37.1, target SDK 36, and minimum SDK 36. Release builds use R8 code and resource optimization. Dependency versions are catalogued in `gradle/libs.versions.toml`, locked in `app/gradle.lockfile`, and SHA-256 verified through `gradle/verification-metadata.xml`.

```bash
./scripts/ship.sh                      # test
./scripts/ship.sh --phone              # test + install on the Redmi
./scripts/ship.sh "feat: …"            # test + commit + push origin/main
./scripts/ship.sh "feat: …" --phone    # all of the above
```

`ship.sh` runs the other scripts (`test.sh`, `commit.sh`, `push.sh`, `install-device.sh`). Git / `gh` also: `branch-new.sh`, `pr-create.sh`, `pr-merge.sh`, `issue-*.sh`.

Debug package: `app.nimbule.debug`
