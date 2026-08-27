# Nimbule

Premium home-screen glance widgets for Android — Material You capsule, weather scallop, greetings, WhatsApp previews, calendar reminders, and music card.

Built primarily for personal use on Redmi 13 5G (Android 16 / HyperOS).

## Name

**Nimbule** — unique project name (not a Google/Pixel trademark). Soft “nimbus” cloud vibe + diminutive.

## Widgets (planned)

1. **Nimbule Glance** — capsule + scallop weather badge  
2. **Scallop Clock** — Material You flower clock  
3. **Music Card** — now playing

## Dev

Uses **Temurin JDK 21 LTS** to run Gradle (`org.gradle.java.home` + `JAVA_HOME`). App bytecode target is **17**.

```bash
export JAVA_HOME="$HOME/.local/jvm/jdk-21"   # already set in ~/.zshrc
./gradlew test
./gradlew :app:assembleDebug
./scripts/install-device.sh
```

GitHub flow helpers live in `scripts/` (`git` / `gh` go through those scripts).
