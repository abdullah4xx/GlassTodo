# Changelog

All notable changes to GlassTodo are recorded here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project uses [Semantic Versioning](https://semver.org/).

Entries are written from the actual commit history, not from plans. Versions without a tag are marked as such.

## [1.7.0] - 2026-12-12

### Added
- The app updates itself: it asks GitHub for the latest release of this repo (once a day, silently, and never from anywhere else), downloads the APK, refuses it unless it is signed with the same key as the installed app, and opens the system installer, so an update is one tap instead of a manual download. Profile → App updates shows the installed version, the last result and a "Check now" button.
- Duration gains "All day": a task can take its whole day instead of a fixed number of minutes.
- A task can span from one day to another: pick a last day (3 days, a week, or any date) and the task shows up on every day in between. A spanning task has no repeat rule.
- The worker stores `allDay` and `endDate` (migration `0004`), and the web composer sets both, with an "all day" chip and from/last-day date fields; the task card shows the range and "اليوم كله".
- `AppVersion` compares release tags as numbers (with unit tests, `./gradlew test`), so the updater only offers a genuinely newer release.

## [Unreleased]

Nothing shipped under 1.6.0 yet. Work in progress on branches: sync diagnostics on the device and a design-token refactor.

### Added
- The `+` button opens an add field at the top of the home screen: it slides in, the keyboard comes up on its own, and the task is created without leaving the list.
- Checking a task off dissolves its card into dust (the card breaks into cells that crumble and fly off) instead of just fading, and the task moves to the collapsible `Done` section.
- Tapping a task opens a full edit sheet: name, emoji, category, schedule, time and duration.
- Scheduling a task: one day, every day, a set number of days, or chosen days of the week.
- A task's time now raises an on-screen `Due now` bar in the app and a local notification when the app is closed, with a `Mark done` action.
- The worker stores `time`, `repeat` and `durationMin` (migration `0003`), and keeps them when a client that does not send them (the web page) updates a task.
- The web composer sets a task's duration (None, 15, 30, 45, 60, 90 or 120 minutes) and the task card shows it, the same values the Android app offers under Schedule → Duration.


## [1.5.1] - 2026-12-10

### Added
- Sync settings clean the worker URL before saving: whitespace, invisible bidi marks, a missing `https://`, trailing slashes and a pasted `/todos` are all handled, and an invalid URL is rejected with a reason instead of being stored.
- "Test connection" in the sync screen reports one precise outcome with its HTTP code: invalid URL, wrong password (401), 404, timeout, no internet, not-JSON, server error, or connected.
- The sync status keeps the request URL and the HTTP code, so a failure can be read without guessing.

### Fixed
- `worker/wrangler.toml` carries the real D1 database id instead of the placeholder, and `run_worker_first` sends `/todos` to the worker script before the static assets, so the API path cannot be swallowed by the asset layer.
- The API path returns 401 without a token and 204 for OPTIONS instead of a bare 404 from the asset layer.

### Changed
- Release CI fails the job unless the APK verifies with the release certificate.
- The demo recording hides the keyboard before tapping Save, so the new card is actually created.

## [1.5.0] - 2026-12-10

### Added
- Per-task countdown on the task card, with an overdue state.
- Time picker in the composer sheet, alongside the date picker.
- Arabic README and a static landing page in `docs/`.
- Real device screenshots for the README.

### Changed
- Screens split out of one file into their own files, and colours moved into `Palette.kt`.

### Fixed
- Release builds are signed with the release keystore again (v1.5.0 shipped unsigned at first).

## [1.4.0] - 2026-12-10 (commit only, no tag)

### Added
- Widget redesign with a completion ring, category dot and inline time.
- 4x2 and 4x3 widget sizes with a check animation.
- Swipe gestures on the task list: swipe right to complete, left to delete, with undo.
- Background sync through WorkManager every 15 minutes.
- One spacing scale shared by the app and the widget.

## [1.3.0] - 2026-12-10

### Added
- Motion: splash animation, animated list reordering, press feedback.
- Emulator demo recording workflow, and a CI step that launches the app through its exported launcher alias so the recording shows the app.

### Fixed
- Sync reliability fixes.

## [1.2.0] - 2026-12-10

### Added
- TACTO redesign: monochrome dark UI, Urbanist for Latin and IBM Plex Sans Arabic for Arabic, one accent-free colour set.
- Sync client in the app (GET/POST `/todos`) with per-id merge and tombstones.
- Cloudflare Worker with a D1 database and a small web page that shares the same tasks.
- Material 3 theme with selectable variants.

### Changed
- Release builds signed with the release keystore, version bumped to 1.2.0.

[Unreleased]: https://github.com/abdullah4xx/GlassTodo/compare/v1.5.1...HEAD
[1.5.1]: https://github.com/abdullah4xx/GlassTodo/compare/v1.5.0...v1.5.1
[1.5.0]: https://github.com/abdullah4xx/GlassTodo/compare/v1.3.0...v1.5.0
[1.3.0]: https://github.com/abdullah4xx/GlassTodo/compare/v1.2.0...v1.3.0
[1.2.0]: https://github.com/abdullah4xx/GlassTodo/releases/tag/v1.2.0
