# Source code coverage

Anchor: application sources unchanged from `23055e09cabd7144a6c3c4949ef580533006bee3`; independent-review base commit `e81e5ea66a20e47a1e89daaba359ce516cb8c1b4`. Inventory generated from all production `app/src/main/java/**/*.kt` paths (84 files; 10,842 lines at capture). At initial review, 23 files were detailed-read. M0 closure added 15 focused cross-cutting source reviews, bringing detailed M0 coverage to 38/84; remaining 46 are indexed and deferred unless later phases identify them as execution or allocation owners. `Detailed` means the M0-relevant event/permission/thread/allocation paths were reviewed; it is not a complete correctness audit of every line/branch. Renderer-specific leaf optimization is deferred.

| Source file | Inventory area | Review depth |
|---|---|---|
| `app/src/main/java/app/nimbule/data/AlbumArtPalette.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/AudioDeviceReader.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/Bus165Schedule.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/BusPlaces.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/BusPlaceStore.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/CalendarGlanceMapper.kt` | data, model, repository or reader | Detailed source review |
| `app/src/main/java/app/nimbule/data/CalendarReader.kt` | data, model, repository or reader | Detailed source review |
| `app/src/main/java/app/nimbule/data/CalendarRepository.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/ClockFormatter.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/ContextualCopy.kt` | data, model, repository or reader | Detailed source review |
| `app/src/main/java/app/nimbule/data/GlanceCarouselStore.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/GlancePage.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/GlancePageAssembler.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/GreetingFormatter.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/LatestPhoto.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/LatestPhotoReader.kt` | data, model, repository or reader | Detailed source review |
| `app/src/main/java/app/nimbule/data/LocationResolver.kt` | data, model, repository or reader | Detailed source review |
| `app/src/main/java/app/nimbule/data/MetroAqua.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/MoovitLine.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/MusicArtLoader.kt` | data, model, repository or reader | Detailed source review |
| `app/src/main/java/app/nimbule/data/MusicArtStore.kt` | data, model, repository or reader | Detailed source review |
| `app/src/main/java/app/nimbule/data/MusicIdleCopy.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/MusicNowPlaying.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/MusicPublisher.kt` | data, model, repository or reader | Detailed source review |
| `app/src/main/java/app/nimbule/data/MusicRepository.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/MusicSessionReader.kt` | data, model, repository or reader | Detailed source review |
| `app/src/main/java/app/nimbule/data/MusicTransport.kt` | data, model, repository or reader | Detailed source review |
| `app/src/main/java/app/nimbule/data/NimbuleTime.kt` | data, model, repository or reader | Detailed source review |
| `app/src/main/java/app/nimbule/data/NowMomentPicker.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/OpenMeteoClient.kt` | data, model, repository or reader | Detailed source review |
| `app/src/main/java/app/nimbule/data/WallpaperScheduleStore.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/WeatherModels.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/WeatherRepository.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/WhatsAppPreview.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/data/WhatsAppRepository.kt` | data, model, repository or reader | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/NimbuleApp.kt` | application startup | Detailed source review |
| `app/src/main/java/app/nimbule/notifications/WhatsAppNotificationListener.kt` | notification listener | Detailed source review |
| `app/src/main/java/app/nimbule/receivers/BluetoothContextReceiver.kt` | broadcast receiver | Detailed source review |
| `app/src/main/java/app/nimbule/receivers/MusicTickReceiver.kt` | broadcast receiver | Detailed source review |
| `app/src/main/java/app/nimbule/receivers/WallpaperDayPartReceiver.kt` | broadcast receiver | Detailed source review |
| `app/src/main/java/app/nimbule/ui/Bus165Activity.kt` | activity, UI, wallpaper or formatter | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/ui/DayPart.kt` | activity, UI, wallpaper or formatter | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/ui/MainActivity.kt` | activity, UI, wallpaper or formatter | Detailed source review of permission, intent, refresh, and wallpaper paths |
| `app/src/main/java/app/nimbule/ui/NimbulePalette.kt` | activity, UI, wallpaper or formatter | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/ui/NimbuleWallpaper.kt` | activity, UI, wallpaper or formatter | Detailed source review |
| `app/src/main/java/app/nimbule/ui/PolaroidActivity.kt` | activity, UI, wallpaper or formatter | Detailed source review |
| `app/src/main/java/app/nimbule/ui/WallpaperDayPartEngine.kt` | activity, UI, wallpaper or formatter | Detailed source review |
| `app/src/main/java/app/nimbule/ui/WallpaperFamily.kt` | activity, UI, wallpaper or formatter | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/ui/WallpaperProbe.kt` | activity, UI, wallpaper or formatter | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/ui/WallpaperRecipe.kt` | activity, UI, wallpaper or formatter | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/ui/WallpaperTone.kt` | activity, UI, wallpaper or formatter | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/widgets/AnalogScallopClockRenderer.kt` | widget, renderer, scheduling, pinning or surface | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/widgets/AtAGlanceRenderer.kt` | widget, renderer, scheduling, pinning or surface | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/widgets/BusLineCache.kt` | widget, renderer, scheduling, pinning or surface | Detailed source review |
| `app/src/main/java/app/nimbule/widgets/BusLineFastPush.kt` | widget, renderer, scheduling, pinning or surface | Detailed source review |
| `app/src/main/java/app/nimbule/widgets/BusLineRenderer.kt` | widget, renderer, scheduling, pinning or surface | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/widgets/BusLineWidget.kt` | widget, renderer, scheduling, pinning or surface | Detailed source review |
| `app/src/main/java/app/nimbule/widgets/ContextLayout.kt` | widget, renderer, scheduling, pinning or surface | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/widgets/GlanceCapsuleWidget.kt` | widget, renderer, scheduling, pinning or surface | Detailed source review |
| `app/src/main/java/app/nimbule/widgets/MusicArtThumb.kt` | widget, renderer, scheduling, pinning or surface | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/widgets/MusicCardWidget.kt` | widget, renderer, scheduling, pinning or surface | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/widgets/MusicHeroWidget.kt` | widget, renderer, scheduling, pinning or surface | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/widgets/MusicPosterWidget.kt` | widget, renderer, scheduling, pinning or surface | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/widgets/MusicRichRenderer.kt` | widget, renderer, scheduling, pinning or surface | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/widgets/MusicRichWidget.kt` | widget, renderer, scheduling, pinning or surface | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/widgets/MusicTicker.kt` | widget, renderer, scheduling, pinning or surface | Detailed source review |
| `app/src/main/java/app/nimbule/widgets/MusicVinylRenderer.kt` | widget, renderer, scheduling, pinning or surface | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/widgets/NowWidget.kt` | widget, renderer, scheduling, pinning or surface | Detailed source review |
| `app/src/main/java/app/nimbule/widgets/PolaroidFastPush.kt` | widget, renderer, scheduling, pinning or surface | Detailed source review |
| `app/src/main/java/app/nimbule/widgets/PolaroidRenderer.kt` | widget, renderer, scheduling, pinning or surface | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/widgets/PolaroidUnlock.kt` | widget, renderer, scheduling, pinning or surface | Detailed source review |
| `app/src/main/java/app/nimbule/widgets/PolaroidWidget.kt` | widget, renderer, scheduling, pinning or surface | Detailed source review |
| `app/src/main/java/app/nimbule/widgets/ScallopClockFastPush.kt` | widget, renderer, scheduling, pinning or surface | Detailed source review |
| `app/src/main/java/app/nimbule/widgets/ScallopClockWidget.kt` | widget, renderer, scheduling, pinning or surface | Detailed source review |
| `app/src/main/java/app/nimbule/widgets/WallpaperDayPartScheduler.kt` | widget, renderer, scheduling, pinning or surface | Detailed source review |
| `app/src/main/java/app/nimbule/widgets/WeatherBubbleWidget.kt` | widget, renderer, scheduling, pinning or surface | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/widgets/WidgetIcons.kt` | widget, renderer, scheduling, pinning or surface | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/widgets/WidgetPin.kt` | widget, renderer, scheduling, pinning or surface | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/widgets/WidgetPlacements.kt` | widget, renderer, scheduling, pinning or surface | Detailed source review |
| `app/src/main/java/app/nimbule/widgets/WidgetRefresh.kt` | widget, renderer, scheduling, pinning or surface | Detailed source review |
| `app/src/main/java/app/nimbule/widgets/WidgetSurfaceFactory.kt` | widget, renderer, scheduling, pinning or surface | Detailed source review |
| `app/src/main/java/app/nimbule/widgets/WidgetType.kt` | widget, renderer, scheduling, pinning or surface | Indexed; not line-by-line |
| `app/src/main/java/app/nimbule/workers/CalendarRefreshWorker.kt` | WorkManager worker | Detailed source review |
| `app/src/main/java/app/nimbule/workers/WeatherRefreshWorker.kt` | WorkManager worker | Detailed source review |

## Known coverage limits

- This table establishes file coverage, not proof every branch, API contract, or runtime behavior was understood or exercised.
- Manifest, Gradle scripts, XML resources and tests were inspected separately; this list covers production Kotlin only.
- No tests/builds/device feature tests were run in this M0 documentation pass.
