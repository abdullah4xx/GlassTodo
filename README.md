# Glass Todo

A minimal, glass-styled to-do list for Android with a resizable home-screen widget.
Built with **Kotlin** and **Jetpack Compose**, no database — everything lives in `SharedPreferences`.

## Features

- **Four themes** — Glass, OnePlus Dark, AMOLED and Light, applied to both the app and the widget.
- **Four launcher icons** — switch between them at runtime using `activity-alias` components.
- **Home-screen widget** — scrollable list, one-tap toggle, quick-add button, resizable, and a transparency slider (0–100%).
- **Quick-add sheet** — a translucent bottom sheet opened straight from the widget's `+` button.
- **Notes-app icon shortcut** — optionally borrow the icon of an installed ColorOS/OPPO Notes app and pin it as a shortcut.

## App icons

| Glass | OnePlus Dark | AMOLED | Light |
|:---:|:---:|:---:|:---:|
| <img src="docs/icons/prev_glass.png" width="96"> | <img src="docs/icons/prev_oneplus.png" width="96"> | <img src="docs/icons/prev_amoled.png" width="96"> | <img src="docs/icons/prev_light.png" width="96"> |

## Download

Grab the latest APK from the [**Releases**](https://github.com/abdullah4xx/GlassTodo/releases/latest) page.
Every tag `v*` is built by GitHub Actions and attached to a release automatically.

## Build

Requirements: JDK 17 and the Android SDK (platform 34).

```bash
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Tech

| | |
|---|---|
| Language | Kotlin 1.9.24 |
| UI | Jetpack Compose (BOM 2024.06.00) + Material 3 |
| Min / target SDK | 26 / 34 |
| Build | Gradle 8.11.1, AGP 8.5.2 |
| Widget | `AppWidgetProvider` + `RemoteViewsService` |
| Storage | `SharedPreferences` (JSON) |

## Structure

```
app/src/main/java/com/abdullah/glasstodo/
├── MainActivity.kt         # main screen: themes, icons, opacity, list
├── AddTodoActivity.kt      # translucent quick-add bottom sheet
├── Todo.kt                 # Todo model + TodoStore (SharedPreferences)
├── Themes.kt               # four palettes
├── IconStyle.kt            # launcher icon switching via activity-alias
├── NotesIcon.kt            # read a ColorOS Notes icon and pin a shortcut
├── TodoWidgetProvider.kt   # widget root layout, colours, clicks
└── TodoWidgetService.kt    # RemoteViewsFactory for the scrollable list
```
