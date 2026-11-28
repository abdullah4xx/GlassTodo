# Glass Todo

A clean Material 3 to-do list for Android with a resizable home-screen widget.
Built with **Kotlin** and **Jetpack Compose**, no database — everything lives in `SharedPreferences`.

## Features

- **Material 3 UI** — two tabs (Tasks / Customize), a progress overview card, filter chips, and an extended FAB. All colours, shapes and typography come from MD3 semantic roles.
- **Four themes** — Glass, OnePlus Dark, AMOLED and Light, applied to both the app and the widget.
- **Four launcher icons** — freshly designed MD3 icons (rounded square + card + checkmark), switchable at runtime using `activity-alias` components.
- **Home-screen widget** — scrollable list, one-tap toggle, quick-add button, resizable, and a transparency slider (0–100%).
- **Quick-add sheet** — a shared Material 3 bottom sheet, opened from the in-app FAB or the widget's `+` button.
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
├── MainActivity.kt         # Material 3 task list + customize tabs
├── AddTodoActivity.kt      # widget quick-add entry point
├── TodoComposerSheet.kt    # shared Material 3 quick-add bottom sheet
├── AppTheme.kt             # MD3 colour schemes derived from the four themes
├── Todo.kt                 # Todo model + TodoStore (SharedPreferences)
├── Themes.kt               # palette bridge for the non-Compose widget
├── IconStyle.kt            # launcher icon switching via activity-alias
├── NotesIcon.kt            # read a ColorOS Notes icon and pin a shortcut
├── TodoWidgetProvider.kt   # widget root layout, colours, clicks
└── TodoWidgetService.kt    # RemoteViewsFactory for the scrollable list
```
