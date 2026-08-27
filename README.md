# Nimbule

Premium home-screen glance widgets for Android — Material You capsule, weather scallop, greetings, WhatsApp previews, calendar reminders, music card, and scallop clock.

Built for personal use on Redmi 13 5G (Android 16 / HyperOS). Keeps stock MIUI Home.

## Widgets

1. **Nimbule Glance** — capsule + scallop weather badge (greetings / WhatsApp / calendar)
2. **Nimbule Music** — now playing (MediaSession via notification access)
3. **Nimbule Scallop Clock** — flower clock face

## Weather location

1. Last GPS/network fix (when permission granted)  
2. Last saved coords from a previous fix  
3. **Pune** fallback (`18.5204, 73.8567`)

## Dev

Uses **Temurin JDK 21 LTS** (`JAVA_HOME` + `scripts/java-env.sh`). App bytecode target is **17**.

```bash
./gradlew test
./gradlew :app:assembleDebug
./scripts/install-device.sh
```

Git / `gh` go through `scripts/` (`commit.sh`, `pr-create.sh`, `pr-merge.sh`, `issue-*.sh`).

Debug package: `app.nimbule.debug` · device serial: `1431df87`
