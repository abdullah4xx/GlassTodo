# Changelog

All notable changes to GlassTodo are recorded here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project uses [Semantic Versioning](https://semver.org/).

Entries are written from the actual commit history, not from plans. Versions without a tag are marked as such.

## [1.10.21] - 2026-12-29

The gear opens its own fan.

### Fixed
- The gear's settings opened as a vertical column. It is the anchored fan again: the same
  slot table, springs, stagger and icon treatment as the + menu, opening up and to the left
  out of the gear, one icon and one short label per item.
- The fan was drawn inside a 48dp box, so every item outside that box was visible but could
  not be tapped or read by a screen reader, and its slots pointed down off the bottom of the
  screen. The container now holds the whole arc and the slots follow the + menu's own table.

## [1.10.20] - 2026-12-29

A task checked on the widget now leaves it.

### Fixed
- A task checked from the home-screen widget stayed there for good: the widget's list came
  straight from the store, done tasks included, so the app dropped it and the widget kept it.
  The list now hides anything done unless it was checked on the widget in the last two
  minutes, and the two-minute row is dropped by an alarm instead of waiting for the next
  redraw.
- Checking a task from the widget or a reminder now records when it was finished (`doneAt`)
  and, for repeating tasks, the day it was finished, exactly like checking it in the app.
  Weekly review and stats count those completions now.

### Changed
- One toggle rule (`Todo.toggled`) for the app, the widget and reminders, so the three paths
  can no longer disagree about `done`, `doneAt` and `doneOn`.

## [1.9.2] - 2026-12-21

The radial menu, measured this time.

### Fixed
- The five items did not sit on one circle. Items and button were anchored by their bottom
  edges, so the smaller items were 8dp closer to the button's centre than the button's own
  centre, and the ring read lopsided: measured 217, 236, 239, 254 and 259px from the centre.
  Everything is now centred on the same point, and the measured distances are 238, 242,
  246, 238 and 240px.
- The centre button showed a plus while the menu was open, because the close mark was
  rotated 45 degrees and a rotated close mark is a plus. It now shows the close mark and
  does not rotate.
- The count badge sat over the card behind the item. It now sits on the item's own corner
  with a ring around it.

## [1.9.1] - 2026-12-21

The radial menu fixed, and one sync message that was missing.

### Fixed
- The radial menu, which 1.9.0 shipped broken when open: the items were animated one
  after another so the last one never arrived, the two lower items fell below the bottom
  edge, and the count badge was clipped by the item's circle. The items now open as one
  wave with a small stagger, the button rises while the menu is open so the full circle
  fits, and the badge is drawn outside the circle in grey.
- A throttled sync (HTTP 429 too_many_attempts) now says to wait fifteen minutes instead
  of showing a generic failure.

## [1.9.0] - 2026-12-21

Everything between v1.8.0 and this release: the home screen he asked for, the bugs he
reported, and the first-run experience.

### Fixed
- Ticking a task done could come back undone. The tap was saving, but the next sync
  replaced it with the server's copy whenever the server's timestamp was newer than the
  phone's. A task changed on the phone now keeps its value until its own update reaches
  the server, so a tick stays ticked.
- The home-screen widget's + fired an intent with no task flag and a shared request code,
  which some launchers drop without opening anything. It now starts the composer in its
  own task.

### Added
- A radial menu around the plus: five items 72 degrees apart, the open-task count upper
  left, the composer on top, alerts upper right, profile lower right, home lower left,
  with a spring expansion, a scrim and a grey count badge.
- A profile photo picked from the phone's gallery, cropped square and kept inside the
  app. It is not part of the sync.
- A welcome screen before sign-in, and four first-run steps on the real screen: the first
  task, the week strip, the categories, and the widget offer with a launcher fallback.
  Skip is on every step, and notifications are asked for only after the first task exists.

### Removed
- The bottom navigation bar. Navigation is the menu around the plus. The rail stays on
  wide screens.
- JellyFab. Its public API cannot place five items on a circle, so the motion is built
  directly on Compose's spring APIs.

### Changed
- The demo and README stills are taken from a seeded, signed-in state, so they show the
  app instead of the sign-in screen.



The home screen, after he looked at it: less of it, and the tasks higher up.

### Removed
- The "Nothing here yet" block. An empty day now simply has no tasks under the categories; nothing is drawn in their place.
- The Progress card, its ring and its "0 of 0 tasks done" line. The home no longer counts anything.

### Changed
- The hero is one line at 24sp instead of two lines at 40sp, and it no longer grows and shrinks with the scroll, so the day's tasks sit right under the week strip instead of a third of the way down the screen.
- The pencil emoji is gone from the heading; there is no emoji in the app's design.
- Category chips wrap onto a second row when they do not fit instead of running past the right edge, so a chip is never cut mid-word. They still come from the synced categories.

## [1.8.0] - 2026-12-21

### Changed
- The category chips read the categories that the web page manages: the app pulls `GET /categories` with every sync, keeps them in the same prefs, and shows their names in order. New categories created on the page appear in the app without an app update, the chips scroll sideways when there are more than four, and a worker that has no `/categories` route leaves the old four exactly as they were.

## [2.0.0] - 2026-12-21

The web page and the API, not the Android app: the app keeps syncing exactly as it did.

### Added
- Categories you manage yourself: add, rename, recolour, change the icon, reorder and delete, each stored in D1 with a colour, an icon and a position (migration `0005`, with the four old tags seeded as categories so existing tasks keep their list). The page renders its chips and its sidebar from the database, and the composer picks from the same list.
- A documented HTTP API on the same Worker: `GET`/`POST`/`PATCH`/`DELETE` for tasks, categories, subtasks, tokens and webhooks, with filters (`category`, `status`, `q`, `due_from`, `due_to`, `done`, `with=subtasks`), bulk actions, `GET /stats`, `GET /activity`, `GET`/`POST` `/export` `/import`, and `GET /openapi.json` as an OpenAPI 3.1 document. `/api.html` renders that document as a page you can read on a phone.
- Personal access tokens: `POST /tokens` returns the value once, only its SHA-256 is stored, `read` and `write` scopes are enforced per request, `DELETE /tokens/:id` revokes it, and only the sync password can mint or list them. The sync password keeps full access, so nothing the app or the page does changes.
- `external_id` (or an `Idempotency-Key` header) makes `POST /todos` idempotent: the same task sent twice returns the first one with `X-Idempotent-Replay: true`. A partial unique index backs it up when two requests race.
- Full task fields: `description`, `category`, `dueDate` with `time` and `tz`, `priority`, `status` (`open`/`done`/`archived`), `link`, `reminderMin`, `repeatUntil`, and a `repeat` grammar extended with `daily`, `weekly:1,3` and `monthly:15` (the old `all`, `count:N` and `dow:1,3,5` still work).
- Subtasks: a checklist per task, each step checked on its own, with `GET`/`POST` `/todos/:id/subtasks` and `PATCH`/`DELETE` `/subtasks/:id` (migration `0006`).
- Small attachments on a task (up to 512 KB, stored in D1), served from `/attachments/:id`.
- Webhooks: register a URL, choose the events, and the Worker POSTs each task event with an HMAC-SHA256 signature in `X-GT-Signature`, keeping the last response code.
- A calendar month view, statistics with a completion streak and per-category bars, an activity log, bulk select-and-act, export as JSON or CSV and import that merges without deleting, a light theme next to the dark one, keyboard shortcuts, and a web app manifest so the page installs to a phone home screen.
- A mobile navigation bar: the five views and the settings were reachable only from the desktop sidebar before.

### Changed
- `GET /todos` still returns every task including tombstones when called with no query parameters, which is what the app's sync depends on; with a filter present it returns live tasks only unless `include_deleted=1`.
- The web composer was rebuilt as one sheet that also edits an existing task, with the delete action inside it.

### Fixed
- A task completed from the Android app now reads back as `status: "done"` instead of staying `open`, because the status is derived from `done` unless the task is archived.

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
