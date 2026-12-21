# GlassTodo

**A quiet task list for Android: one list, a home-screen widget, and optional sync between the phone and the web.**

[العربية](#ar) · [Install](#install) · [Build from source](#build-from-source) · [The web app and the API](#the-web-app-and-the-api)

[![Latest release](https://img.shields.io/github/v/release/abdullah4xx/GlassTodo?label=release&color=EDEDED&labelColor=0A0A0B)](https://github.com/abdullah4xx/GlassTodo/releases/latest)
[![Build](https://github.com/abdullah4xx/GlassTodo/actions/workflows/build.yml/badge.svg)](https://github.com/abdullah4xx/GlassTodo/actions/workflows/build.yml)
[![License](https://img.shields.io/badge/license-MIT-EDEDED?labelColor=0A0A0B)](LICENSE)

<p align="center">
  <img src="docs/img/home.png" width="24%" alt="Today">
  <img src="docs/img/add.png" width="24%" alt="Adding a task">
  <img src="docs/img/edit.png" width="24%" alt="Editing a task">
  <img src="docs/img/lists.png" width="24%" alt="All lists">
</p>

## What it is

GlassTodo is a task list for one person's phone. It opens on today, you add a task in one line at the top, and that is most of it. There is no account, no onboarding and no network requirement: tasks live on the device and the app works fully offline.

It is built with Kotlin and Jetpack Compose, Arabic works through the whole app (Arabic text, the Arabic font and a full right-to-left layout, including the widget), and it ships a home-screen widget. Sync is optional: a small Cloudflare Worker with a D1 database stores the same tasks and serves a web page, so a task added in the browser shows up on the phone.

Every screenshot in this README is taken from the real APK by the emulator workflow in [`.github/workflows/demo.yml`](.github/workflows/demo.yml), so the pictures cannot drift from the app.

## What it does

**Capture**
- The `+` button opens an add field at the top of the list, not a separate screen: it slides in, the keyboard comes up on its own, and the task is created without leaving today.
- Under the field: an emoji, a date (today, tomorrow or a picker), a time, a repeat, and a category.
- Tap any task to open the full edit sheet: name, emoji, category, schedule, time, duration. `Mark done` and `Delete` are in the same sheet.

**Schedule**
- One day, every day, a set number of days, or chosen days of the week.
- A task can also last: one day, three days, a week, or up to a last day you pick, and it shows on every day in between.
- An optional time and an optional duration (15, 30, 45, 60, 90 or 120 minutes), or the whole day.
- The card shows what you set: date, time, repeat, and a countdown that ticks towards the task's time and turns into a red **متأخر** once it passes. The countdown is driven by the target timestamp, so it is still right after the screen has been off.

**Reminders**
- When a task's time arrives the app raises a `Due now` bar with a `Done` button, and a local notification with a `Mark done` action if the app is closed.
- Alarms use exact timing when the system allows it and fall back to inexact otherwise; nothing is silently dropped.

**Updates**
- The app updates itself: once a day it asks GitHub for the newest release of this repo (and nowhere else), downloads the APK, refuses anything not signed with the same key as the installed app, and hands it to the system installer. Profile → App updates shows the installed version, the last result and a `Check now` button.

**Finish**
- Tapping the ring on a card completes the task and the card dissolves into dust instead of just fading, then moves to the collapsible `Done` section.
- Swipe right to complete, swipe left to delete, with an undo snackbar. Long lists keep their place.

**Widget**
- A 4×2 or 4×3 widget with today's tasks, a completion ring, a category dot and an inline time, and a check animation when you tick something off.

**Look and layout**
- One dark, monochrome design language: an 8/16/24 spacing scale, Urbanist for Latin text and IBM Plex Sans Arabic for Arabic.
- Five themes (TACTO, Glass, OnePlus Dark, AMOLED, Light) and five launcher icons, switched from Profile.
- On tablets and in landscape the bottom bar becomes a navigation rail with the open task beside the list, instead of the phone layout stretched wide.

## Screenshots

<p align="center">
  <img src="docs/img/due.png" width="24%" alt="Due now bar">
  <img src="docs/img/profile.png" width="24%" alt="Profile, themes and sync">
  <img src="docs/img/widget.png" width="24%" alt="Home-screen widget">
</p>

<p align="center">
  <img src="docs/img/wide.png" width="86%" alt="Tablet and landscape layout">
</p>

## The web app and the API

The Worker serves the web app and the API from the same origin. The page is a full client for the same tasks as the app:

- **Today and all tasks**, a week strip, and category chips that come from the database rather than a hard-coded list.
- **A task sheet** with title, notes, category, date, time and time zone, duration or all day, a repeat rule with an end date, priority, status, a link, subtasks and small attachments.
- **Categories you manage**: add, rename, recolour, change the icon, reorder, delete. Each one lives in D1 with a colour and an icon, and the app and the page both read the same list.
- **Calendar, statistics (including a completion streak), an activity log, bulk actions, search, export/import and webhooks.**
- A **light or dark** theme, keyboard shortcuts (`N` new, `/` search, `1`-`5` views, `Esc` close) and an installable PWA manifest.

The API is documented by the Worker itself: `GET /openapi.json` (no token needed) is the OpenAPI 3.1 document, and `/api.html` renders it as a readable page.

| Method | Route | What it does |
| --- | --- | --- |
| `GET` | `/todos` | Every task, tombstones included, so a delete can travel between devices. Filters: `category`, `status`, `q`, `due_from`, `due_to`, `done`, `include_deleted`, `with=subtasks`, `limit`, `offset` |
| `POST` | `/todos` | Upsert by the id the client generated, or create with `external_id` |
| `GET` `PATCH` `DELETE` | `/todos/:id` | Read, partial update, tombstone delete |
| `POST` | `/todos/bulk` | `complete`, `uncomplete`, `archive`, `delete`, `move`, `update`, or a `create`/`update` list |
| `GET` `POST` | `/todos/:id/subtasks` | A task's checklist |
| `PATCH` `DELETE` | `/subtasks/:id` | Update or remove one step |
| `GET` `POST` | `/categories` | The categories, in order |
| `PATCH` `DELETE` | `/categories/:id` | Rename, recolour, re-icon, or delete (with `?reassign=` to move its tasks) |
| `POST` | `/categories/reorder` | `{"order": ["id", …]}` |
| `GET` `POST` | `/tokens` | List tokens, or mint one. Sync password only |
| `DELETE` | `/tokens/:id` | Revoke a token |
| `GET` | `/stats` | Totals, completion rate, streak, per-day and per-category counts |
| `GET` | `/activity` | The activity log |
| `GET` `POST` | `/export` `/import` | Backup as JSON or CSV, and merge a backup back in |
| `GET` `POST` `DELETE` | `/webhooks` `/webhooks/:id` | URLs that receive task events with an HMAC signature |

A task carries `id`, `text`, `description`, `category`, `done`, `deleted`, `status` (`open`, `done`, `archived`), `priority` (`0`-`3`), `createdAt`, `updatedAt`, `dueDate`, `endDate`, `allDay`, `time`, `tz`, `reminderMin`, `emoji`, `repeat`, `repeatUntil`, `link`, `externalId` and `subtasks`.

## Accounts: one list per person

GlassTodo is made for a household, not one person. Anyone creates an account on the web page with a username and password, and each account sees only its own data: tasks, categories, subtasks, attachments, activity, tokens and webhooks.

| Method | Route | What it does |
| --- | --- | --- |
| `POST` | `/auth/signup` | `{"username", "password", "displayName"}` — a new account, with its own default categories |
| `POST` | `/auth/login` | Sign in. Add `"token": true` to get a token for the app in the same reply |
| `POST` | `/auth/logout` | End the session |
| `GET` | `/auth/me` | Who is signed in, and how |
| `POST` | `/auth/password` | `{"current", "new"}` — revokes every token and every other session |

**How the isolation holds.** Every row carries a `user_id` and every query filters on it in SQL, so nothing is filtered after loading. `todos` and `categories` are keyed on `(user_id, id)`, so a task id from one account cannot overwrite a task in another, and `external_id` is unique per user, so an idempotency key never hands one person another person's task. Tokens belong to a user and expire; a token can never read or write another account's data, and cannot mint more tokens.

**Passwords** are PBKDF2-SHA256 with a random salt per user and a secret pepper held as a Worker secret (`PASS_PEPPER`), so a database dump alone cannot be cracked. The web page holds a session cookie (`HttpOnly`, `Secure`, `SameSite=Lax`) and every write checks `Origin`. Wrong passwords are throttled per account and IP.

**The app** opens on a sign-in screen asking only for username and password; the Worker address is built in, and the token it receives is kept in encrypted preferences. An install from before accounts keeps working: its existing sync password opens the owner account, and every task already in the database was moved onto it.

**Tokens for tools.** `POST /tokens` with `{"name": "claude", "scopes": ["read","write"]}` still mints a personal token, now owned by the account that made it and with an expiry. `read` refuses every write, `DELETE /tokens/:id` revokes one, `POST /tokens/revoke-all` revokes them all.

**Notifications.** The app schedules the reminder on the phone itself, so it fires with the app closed and costs nothing. The web app uses Web Push (VAPID, no Firebase): Settings → notifications subscribes the browser, a cron trigger on the Worker runs every minute, and a service worker shows the reminder even when the page is closed. It needs the page installed as an app and the browser's notification permission.

**No duplicate tasks.** Send `external_id` in the body (or an `Idempotency-Key` header). The same value twice returns the same task with `X-Idempotent-Replay: true` instead of creating a second one; a unique index backs it up under concurrent requests.

**Deploy the Worker:**

```bash
cd worker
npm install
npx wrangler d1 migrations apply glasstodo-db --remote   # 0001 through 0008
npx wrangler secret put API_TOKEN                        # the old sync password, still accepted
npx wrangler secret put PASS_PEPPER                      # long random string; passwords are hashed with it
npx wrangler secret put VAPID_PRIVATE_JWK                # Web Push key (private, JWK)
npx wrangler secret put VAPID_PUBLIC_KEY                 # the matching public key, base64url
npx wrangler deploy                                      # also registers the every-minute cron
```

**Connect the app:** it opens on a sign-in screen — username and password, nothing else. Profile → Sync still accepts a Worker URL and a token by hand for a self-hosted Worker. The Home screen shows one quiet line with the last successful sync and only turns into an error card when something is actually wrong. The app pulls in the foreground and every fifteen minutes in the background through WorkManager.

The landing page lives in [`docs/index.html`](docs/index.html) and is served from GitHub Pages.

## Install

1. Open the [latest release](https://github.com/abdullah4xx/GlassTodo/releases/latest).
2. Download `GlassTodo-<version>.apk`.
3. Allow installation from this source if Android asks.
4. Open the app. No account, no sign-in, no network needed.

Android 8.0 (API 26) and later; built and tested against Android 14 (API 34). Not on Google Play, and there is no iOS version. After the first install the app can update itself from this repo's releases: Profile → App updates.

## Build from source

Requirements: JDK 17 and Android SDK 34.

```bash
git clone https://github.com/abdullah4xx/GlassTodo.git
cd GlassTodo
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`. Release builds are signed with the keystore in the repository secrets, and a tag builds and publishes the signed APK.

Two workflows run in CI: [`build.yml`](.github/workflows/build.yml) builds the debug APK on every push and the signed release on a tag, and [`demo.yml`](.github/workflows/demo.yml) boots an API 34 emulator, takes the screenshots above and records a short clip of the app.

## Tests

`./gradlew test` runs the unit tests: the repeat rules (`RepeatTest`), the dust animation's model (`DustModelTest`), the sync URL cleanup (`SyncUrlTest`) and the release-tag comparison behind the updater (`AppVersionTest`).

## Project structure

```text
app/src/main/java/com/abdullah/glasstodo/
  MainActivity.kt          app shell, navigation, state, wide layouts
  HomeScreen.kt            today: week strip, cards, progress, Due now bar
  InlineComposer.kt        the add field that opens under the header
  TaskEditSheet.kt         the full edit sheet
  Schedule.kt              repeat, date, time and duration controls
  Reminders.kt             alarms, notifications and their actions
  Dust.kt / DustModel.kt   the check-off dust animation and its model
  AllListsScreen.kt        grouped list with swipe actions
  NotificationsScreen.kt   what is due today, coming up, missed or finished
  ProfileScreen.kt         themes, icons, widget settings, sync
  Tacto.kt / Palette.kt    shared components, colours, spacing
  Todo.kt / TodoStore.kt   model, repeat rules, local persistence
  TodoRepository.kt        sync client
  SyncSettings.kt / SyncUrl.kt  sync form and URL cleanup
  SyncWorker.kt            the 15-minute background sync
  Updater.kt / AppVersion.kt  the self-updater and release-tag comparison
  TodoWidgetProvider.kt    widget provider
  TodoWidgetService.kt     widget rows
app/src/test/              unit tests
worker/                    Cloudflare Worker: API, D1 migrations, web app
docs/                      landing page, privacy and terms, screenshots
scripts/                   the emulator screenshot and demo script
```

## Tech stack

| Layer | Technology |
| --- | --- |
| Language | Kotlin 1.9.24 |
| UI | Jetpack Compose, Material 3 (Compose BOM 2024.06.00) |
| Build | Gradle 8.11.1, Android Gradle Plugin 8.5.2, JDK 17 |
| Background work | WorkManager 2.9.0 (15-minute periodic sync) |
| Widget | RemoteViews, AppWidgetProvider, RemoteViewsService |
| Storage | SharedPreferences (JSON), no database on the device |
| Backend | Cloudflare Workers, D1 (SQLite), Wrangler |
| Web | Static HTML, CSS and JavaScript, no framework |

## Status

This is a personal project: it is the task list I use, and it is shaped around one phone rather than around every case. A few things are deliberate and worth knowing before you rely on it:

- Sync is one shared password, not multi-user accounts. Run your own Worker if you want your own data.
- Reminders need the notification permission; exact timing depends on the system granting it.
- The interface chrome is in English while Arabic text, the Arabic font and RTL layout work everywhere; the web app and the landing page are in Arabic.
- The APK is the release channel. There is no Play Store listing.

Issues and pull requests are welcome. Please keep changes small and focused, run `./gradlew assembleDebug` and `./gradlew test` before opening a pull request, and follow the existing design language: monochrome, restrained motion, one spacing scale.

## License

MIT. See [LICENSE](LICENSE).

---

<a id="ar"></a>

<div dir="rtl">

# GlassTodo

**تطبيق مهام أندرويد هادي: قائمة واحدة، وِدجت على الشاشة الرئيسية، ومزامنة اختيارية بين الموبايل والويب.**

[English](README.md) · [التركيب](#ar-install) · [البناء من المصدر](#ar-build) · [صفحة الويب والـ API](#ar-api)

<p align="center">
  <img src="docs/img/home.png" width="24%" alt="النهارده">
  <img src="docs/img/add.png" width="24%" alt="إضافة مهمة">
  <img src="docs/img/edit.png" width="24%" alt="تعديل مهمة">
  <img src="docs/img/lists.png" width="24%" alt="كل القوائم">
</p>

## الفكرة

GlassTodo قائمة مهام لموبايل واحد. بتفتح على النهارده، بتكتب المهمة في سطر فوق، وده أغلب الشغل. مفيش حساب ولا تسجيل ولا حاجة لإنترنت: المهام محفوظة على الجهاز والتطبيق شغال أوفلاين بالكامل.

مكتوب بـ Kotlin و Jetpack Compose، والعربي شغال في كل حاجة (نص عربي، خط عربي، واتجاه كامل من اليمين لليسار، والوِدجت كمان)، وفيه وِدجت على الشاشة الرئيسية. المزامنة اختيارية: Cloudflare Worker صغير مع قاعدة D1 بيحفظ نفس المهام وبيقدّم صفحة ويب، فأي مهمة تضيفها من المتصفح توصل للموبايل.

كل صورة في الـ README مأخوذة من الـ APK نفسه عن طريق الـ workflow اللي بيشغّل محاكي في [`.github/workflows/demo.yml`](.github/workflows/demo.yml)، فالصور مابتفرقش عن التطبيق.

## بيعمل إيه

**الإضافة**
- زرار `+` بيفتح خانة إضافة فوق القايمة، مش شاشة لوحدها: بتطلع بأنيميشن، الكيبورد بيفتح لوحده، والمهمة بتتعمل من غير ما تسيب شاشة النهارده.
- تحت الخانة: إيموجي، وتاريخ (النهارده، بكرة، أو من التقويم)، ووقت، وتكرار، وتصنيف.
- أي مهمة تدوس عليها تفتح شيت التعديل الكامل: الاسم، الإيموجي، التصنيف، الجدولة، الوقت، المدة. و`Mark done` و`Delete` في نفس الشيت.

**الجدولة**
- يوم واحد، أو كل يوم، أو عدد أيام محدد، أو أيام محددة من الأسبوع.
- والمهمة كمان تقدر تمتد: يوم، أو 3 أيام، أو أسبوع، أو لحد يوم معين تختاره، وبتظهر في كل يوم بينهم.
- وقت اختياري ومدة اختيارية (15 / 30 / 45 / 60 / 90 / 120 دقيقة)، أو اليوم كله.
- الكارت بيوري اللي اخترته: التاريخ والوقت والتكرار، وعدّاد نازل ناحية معاد المهمة وبيبقى **متأخر** بالأحمر لما يعدّي. العدّاد متبني على وقت الاستحقاق نفسه، فبيبقى صح حتى بعد ما الشاشة تقفل.

**التنبيه**
- لما معاد المهمة يجي، شريط `Due now` بيطلع في التطبيق ومعاه زرار `Done`، ولو التطبيق مقفول بيجي إشعار على الشاشة فيه `Mark done`.
- الألارم بيستخدم التوقيت المضبوط لو النظام سامح، وبيرجع لتوقيت عادي لو مش سامح، ومفيش حاجة بتتبلع في صمت.

**التحديث**
- التطبيق بيحدّث نفسه: مرة في اليوم بيسأل GitHub على آخر إصدار من الريبو ده (ومش من أي مكان تاني)، بينزّل الـ APK، بيرفض أي ملف مش موقّع بنفس المفتاح بتاع التطبيق المثبت، وبعدها بيسلّمه لمثبّت النظام. من البروفايل ← App updates بيبان الإصدار المثبت وآخر نتيجة وزرار `Check now`.

**التعليم**
- دوسة على الدايرة اللي على الكارت بتعلّم المهمة خلصت، والكارت بيتحوّل غبار بدل ما يختفي، وبعدها بيروح لقسم `Done` اللي بيتقفل ويفتح.
- سحب يمين يخلّص، وشمال يمسح، ومعاه خيار تراجع. القوايم الطويلة بتفضل في مكانها.

**الوِدجت**
- وِدجت 4×2 أو 4×3 بمهام النهارده، دايرة تنفيذ، نقطة لون للتصنيف، ووقت على نفس السطر، وعلامة الصح بتدخل بأنيميشن.

**الشكل والتخطيط**
- لغة تصميم واحدة داكنة وأحادية اللون: مسافات 8/16/24، وخط Urbanist للإنجليزي و IBM Plex Sans Arabic للعربي.
- خمس ثيمات (TACTO / Glass / OnePlus Dark / AMOLED / Light) وخمس أيقونات، بتتغير من البروفايل.
- على التابلت وفي الوضع الأفقي الشريط السفلي بيتحول لريل على الجنب والمهمة المفتوحة بتظهر جنب القايمة، مش نفس شكل الموبايل ممدود.

## صور

<p align="center">
  <img src="docs/img/due.png" width="24%" alt="شريط Due now">
  <img src="docs/img/profile.png" width="24%" alt="البروفايل والثيمات والمزامنة">
  <img src="docs/img/widget.png" width="24%" alt="الوِدجت">
</p>

<p align="center">
  <img src="docs/img/wide.png" width="86%" alt="تخطيط التابلت والوضع الأفقي">
</p>

<a id="ar-api"></a>
## صفحة الويب والـ API

الـ Worker بيقدّم صفحة الويب والـ API من نفس العنوان. الصفحة بقت عميل كامل لنفس المهام:

- **النهارده وكل المهام**، شريط أسبوع، وتصنيفات بتيجي من الداتابيز مش قايمة ثابتة.
- **شيت المهمة**: عنوان، ملاحظات، تصنيف، تاريخ ووقت ومنطقة زمنية، مدة أو اليوم كله، تكرار بتاريخ نهاية، أولوية، حالة، رابط، خطوات، ومرفقات صغيرة.
- **تصنيفات بتديرها بنفسك**: ضيف، غيّر الاسم، اللون، الأيقونة، رتّب، امسح. كل تصنيف في D1 بلون وأيقونة، والتطبيق والصفحة بيقروا نفس القايمة.
- **تقويم، إحصائيات (وفيها سلسلة إنجاز)، سجل نشاط، تعديل جماعي، بحث، تصدير واستيراد، وويبهوكس.**
- **وضع فاتح أو غامق**، اختصارات كيبورد (`N` مهمة جديدة، `/` بحث، `1`-`5` تنقّل، `Esc` اقفل)، وملف PWA تقدر تثبته على الموبايل.

الـ API موثّق من الـ Worker نفسه: `GET /openapi.json` (من غير توكن) هو ملف OpenAPI 3.1، و`/api.html` بيعرضه صفحة مقروءة.

| الطريقة | المسار | الوظيفة |
| --- | --- | --- |
| `GET` | `/todos` | كل المهام، بما فيها المحذوفة، علشان الحذف يوصل بين الأجهزة. فلترة: `category`, `status`, `q`, `due_from`, `due_to`, `done`, `include_deleted`, `with=subtasks`, `limit`, `offset` |
| `POST` | `/todos` | إضافة أو تحديث بمعرّف من العميل، أو إنشاء بـ `external_id` |
| `GET` `PATCH` `DELETE` | `/todos/:id` | قراءة، تعديل جزئي، حذف (tombstone) |
| `POST` | `/todos/bulk` | `complete` أو `uncomplete` أو `archive` أو `delete` أو `move` أو `update`، أو قايمة `create`/`update` |
| `GET` `POST` | `/todos/:id/subtasks` | خطوات المهمة |
| `PATCH` `DELETE` | `/subtasks/:id` | تعديل أو حذف خطوة |
| `GET` `POST` | `/categories` | التصنيفات بالترتيب |
| `PATCH` `DELETE` | `/categories/:id` | تعديل أو حذف (ومعاه `?reassign=` لنقل مهامه) |
| `POST` | `/categories/reorder` | `{"order": ["id", …]}` |
| `GET` `POST` | `/tokens` | عرض التوكنات أو إنشاء واحد — بكلمة سر المزامنة بس |
| `DELETE` | `/tokens/:id` | إلغاء توكن |
| `GET` | `/stats` | الإجماليات ونسبة الإنجاز والسلسلة وحساب كل يوم وكل تصنيف |
| `GET` | `/activity` | سجل النشاط |
| `GET` `POST` | `/export` `/import` | نسخة احتياطية JSON أو CSV، وإرجاعها |
| `GET` `POST` `DELETE` | `/webhooks` `/webhooks/:id` | روابط بتستقبل أحداث المهام بتوقيع HMAC |

المهمة فيها `id` و`text` و`description` و`category` و`done` و`deleted` و`status` (`open`/`done`/`archived`) و`priority` (`0`-`3`) و`createdAt` و`updatedAt` و`dueDate` و`endDate` و`allDay` و`time` و`tz` و`reminderMin` و`emoji` و`repeat` و`repeatUntil` و`link` و`externalId` و`subtasks`.

## حسابات: كل واحد ليه قايمته

GlassTodo معمول لبيت، مش لشخص واحد. أي حد بيعمل حساب من صفحة الويب باسم مستخدم وكلمة سر، وكل حساب بيشوف بياناته هو بس: مهامه وتصنيفاته وخطواته ومرفقاته وسجل نشاطه وتوكناته وويبهوكسه.

| المسار | بيعمل إيه |
| --- | --- |
| `POST /auth/signup` | `{"username", "password", "displayName"}` — حساب جديد بتصنيفاته الافتراضية |
| `POST /auth/login` | دخول. ضيف `"token": true` ويرجع توكن للتطبيق في نفس الرد |
| `POST /auth/logout` | خروج |
| `GET /auth/me` | مين داخل، وبإيه |
| `POST /auth/password` | `{"current", "new"}` — بيلغي كل التوكنات وكل الجلسات التانية |

**العزل إزاي مضمون.** كل صف فيه `user_id` وكل استعلام بيفلتر بيه في SQL، مش بعد ما البيانات تتحمّل. `todos` و`categories` مفتاحهم `(user_id, id)`، فمعرّف مهمة من حساب مش قادر يكتب فوق مهمة حساب تاني، و`external_id` فريد لكل حساب، فمفتاح منع التكرار عمره ما بيرجّع مهمة حد لحد تاني. التوكنات تابعة لحساب وبتنتهي، والتوكن مش قادر يقرا أو يكتب بيانات حساب تاني، ومش قادر يعمل توكنات تانية.

**الباسوردات** PBKDF2-SHA256 بملح عشوائي لكل حساب وpepper سري في secret الـWorker (`PASS_PEPPER`)، فتسريب قاعدة البيانات لوحده مش كفاية. صفحة الويب بتشيل كوكي جلسة (`HttpOnly`, `Secure`, `SameSite=Lax`) وكل كتابة بتتحقق من `Origin`. المحاولات الغلط محدودة لكل حساب ولكل IP.

**التطبيق** بيفتح على شاشة دخول باسم المستخدم وكلمة السر بس؛ رابط الـWorker مدمج جواه، والتوكن بيتحفظ مشفّر على الجهاز. أي تثبيت قديم بيفضل شغال: كلمة سر المزامنة القديمة بتفتح حساب صاحبه، وكل المهام اللي كانت في قاعدة البيانات اتنقلت عليه.

**توكنات للأدوات.** `POST /tokens` بجسم `{"name": "claude", "scopes": ["read","write"]}` لسه بيعمل توكن شخصي، بس بقى تابع للحساب اللي عمله وليه تاريخ انتهاء. `read` بترفض أي كتابة، `DELETE /tokens/:id` بيلغي واحد، و`POST /tokens/revoke-all` بيلغيهم كلهم.

**الإشعارات.** التطبيق بيظبط التذكير على الموبايل نفسه، فبيوصل والتطبيق مقفول ومن غير أي فلوس. صفحة الويب بتستخدم Web Push (VAPID، من غير Firebase): من الإعدادات ← الإشعارات بتشترك المتصفح، والـWorker عنده كرون كل دقيقة، والـservice worker بيعرض التذكير وانت قافل الصفحة. محتاجة الصفحة مثبتة كتطبيق وإذن الإشعارات من المتصفح.

**مفيش مهام مكررة.** ابعت `external_id` في الجسم (أو هيدر `Idempotency-Key`). نفس القيمة مرتين بترجع نفس المهمة مع `X-Idempotent-Replay: true` بدل ما تعمل نسخة تانية، وفيه unique index بيحمي من التكرار لو الطلبات جت في نفس اللحظة.

**نشر الـ Worker:**

```bash
cd worker
npm install
npx wrangler d1 migrations apply glasstodo-db --remote   # من 0001 لـ 0006
npx wrangler secret put API_TOKEN                        # كلمة سر المزامنة القديمة، لسه مقبولة
npx wrangler secret put PASS_PEPPER                      # نص عشوائي طويل؛ الباسوردات بتتشفّر بيه
npx wrangler secret put VAPID_PRIVATE_JWK                # مفتاح Web Push (خاص، JWK)
npx wrangler secret put VAPID_PUBLIC_KEY                 # المفتاح العام المقابل، base64url
npx wrangler deploy
```

**ربط التطبيق:** بيفتح على شاشة دخول — اسم المستخدم وكلمة السر، مش أكتر. والبروفايل ← Sync لسه بيقبل رابط Worker وتوكن بإيدك لو بتستضيفه بنفسك. الشاشة الرئيسية بتعرض سطر واحد هادي بآخر مزامنة ناجحة، وبتتحول لكارت خطأ بس لما يكون فيه مشكلة حقيقية. التطبيق بيسحب في المقدمة وكل ربع ساعة في الخلفية عن طريق WorkManager.

صفحة الهبوط في [`docs/index.html`](docs/index.html) وبتتقدم من GitHub Pages.

<a id="ar-install"></a>
## التركيب

1. افتح [آخر إصدار](https://github.com/abdullah4xx/GlassTodo/releases/latest).
2. نزّل `GlassTodo-<version>.apk`.
3. اسمح بالتثبيت من المصدر ده لو أندرويد طلب منك.
4. افتح التطبيق. مفيش حساب ولا تسجيل ولا حاجة لإنترنت.

أندرويد 8.0 (API 26) وأحدث، ومتبني ومتجرب على أندرويد 14 (API 34). مش على Google Play، ومفيش نسخة iOS. وبعد أول تثبيت التطبيق بيحدّث نفسه من إصدارات الريبو: البروفايل ← App updates.

<a id="ar-build"></a>
## البناء من المصدر

محتاج JDK 17 و Android SDK 34.

```bash
git clone https://github.com/abdullah4xx/GlassTodo.git
cd GlassTodo
./gradlew assembleDebug
```

الملف بيطلع في `app/build/outputs/apk/debug/`. نسخ الـ release بتتوقّع بالـ keystore اللي في أسرار الريبو، والـ tag بيبني وينشر الـ APK الموقّع.

فيه workflow‑ين في CI: [`build.yml`](.github/workflows/build.yml) بيبني نسخة الديبج مع كل push والـ release الموقّع مع الـ tag، و[`demo.yml`](.github/workflows/demo.yml) بيشغّل محاكي API 34 وبياخد الصور اللي فوق ويسجل مقطع قصير للتطبيق.

## الاختبارات

`./gradlew test` بيشغّل اختبارات الوحدة: قواعد التكرار (`RepeatTest`)، وموديل أنيميشن الغبار (`DustModelTest`)، وتنضيف رابط المزامنة (`SyncUrlTest`)، ومقارنة أرقام الإصدارات اللي التحديث بيعتمد عليها (`AppVersionTest`).

## هيكل المشروع

```text
app/src/main/java/com/abdullah/glasstodo/
  MainActivity.kt          الهيكل والتنقل والحالة والتخطيطات الواسعة
  HomeScreen.kt            النهارده: شريط الأسبوع والكروت والتقدّم وشريط Due now
  InlineComposer.kt        خانة الإضافة اللي بتطلع تحت الهيدر
  TaskEditSheet.kt         شيت التعديل الكامل
  Schedule.kt              التكرار والتاريخ والوقت والمدة
  Reminders.kt             الألارم والإشعارات وأزرارها
  Dust.kt / DustModel.kt   أنيميشن الغبار وموديله
  AllListsScreen.kt        القوايم المجمعة مع السحب
  NotificationsScreen.kt   اللي مستحق النهارده واللي جاي واللي فات واللي خلص
  ProfileScreen.kt         الثيمات والأيقونات والوِدجت والمزامنة
  Tacto.kt / Palette.kt    المكونات والألوان والمسافات
  Todo.kt / TodoStore.kt   الموديل وقواعد التكرار والتخزين
  TodoRepository.kt        عميل المزامنة
  SyncSettings.kt / SyncUrl.kt  فورم المزامنة وتنضيف الرابط
  SyncWorker.kt            مزامنة الخلفية كل ربع ساعة
  Updater.kt / AppVersion.kt  التحديث الذاتي ومقارنة أرقام الإصدارات
  TodoWidgetProvider.kt    مزوّد الوِدجت
  TodoWidgetService.kt     صفوف الوِدجت
app/src/test/              اختبارات الوحدة
worker/                    Cloudflare Worker: الـ API والترحيلات وصفحة الويب
docs/                      صفحة الهبوط والخصوصية والشروط والصور
scripts/                   سكربت المحاكي للصور والديمو
```

## التقنيات

| الطبقة | التقنية |
| --- | --- |
| اللغة | Kotlin 1.9.24 |
| الواجهة | Jetpack Compose و Material 3 (Compose BOM 2024.06.00) |
| البناء | Gradle 8.11.1 و Android Gradle Plugin 8.5.2 و JDK 17 |
| العمل في الخلفية | WorkManager 2.9.0 (مزامنة كل 15 دقيقة) |
| الوِدجت | RemoteViews و AppWidgetProvider و RemoteViewsService |
| التخزين | SharedPreferences (JSON)، من غير قاعدة بيانات على الجهاز |
| الخادم | Cloudflare Workers و D1 (SQLite) و Wrangler |
| الويب | HTML و CSS و JavaScript، من غير أي framework |

## الوضع الحالي

ده مشروع شخصي: ده التطبيق اللي بستخدمه أنا، ومتبني حوالين موبايل واحد مش حوالين كل الحالات. فيه حاجات مقصودة ومحتاج تعرفها قبل ما تعتمد عليه:

- المزامنة بباسورد واحد مشترك، مش حسابات مستخدمين. شغّل Worker بتاعك لو عايز بياناتك لوحدك.
- التنبيه محتاج إذن الإشعارات، والتوقيت المضبوط بيتوقف على موافقة النظام.
- واجهة التطبيق نفسها بالإنجليزي، والعربي شغال في النصوص والخط والاتجاه في كل حاجة، وصفحة الويب وصفحة الهبوط بالعربي.
- الـ APK هو قناة النشر. مفيش Google Play.

الـ issues والـ pull requests مرحّب بيها. خلّي التغيير صغير ومركّز، وشغّل `./gradlew assembleDebug` و`./gradlew test` قبل ما تفتح pull request، والتزم بلغة التصميم الحالية: أحادي اللون، حركة هادية، ومقياس مسافات واحد.

## الترخيص

MIT. شوف [LICENSE](LICENSE).

</div>
