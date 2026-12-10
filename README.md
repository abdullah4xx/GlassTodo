# GlassTodo

**A quiet Android to-do app: one list, a home-screen widget, and optional sync between the phone and the web.**

[English](README.md) · [العربية](#ar)

[![Latest release](https://img.shields.io/github/v/release/abdullah4xx/GlassTodo?label=release&color=EDEDED&labelColor=0A0A0B)](https://github.com/abdullah4xx/GlassTodo/releases/latest)
[![Build](https://github.com/abdullah4xx/GlassTodo/actions/workflows/build.yml/badge.svg)](https://github.com/abdullah4xx/GlassTodo/actions/workflows/build.yml)
[![Platform](https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)](#build-from-source)
[![Kotlin](https://img.shields.io/badge/Kotlin-1.9.24-7F52FF?logo=kotlin&logoColor=white)](#tech-stack)

<p align="center">
  <img src="docs/img/home.png" width="26%" alt="Home screen">
  <img src="docs/img/lists.png" width="26%" alt="All lists">
  <img src="docs/img/add.png" width="26%" alt="Add task sheet">
</p>
<p align="center">
  <img src="docs/img/widget.png" width="62%" alt="Home-screen widget at 4x2">
</p>

## Contents

- [Overview](#overview)
- [Features](#features)
- [How sync works](#how-sync-works)
- [Install](#install)
- [Build from source](#build-from-source)
- [Project structure](#project-structure)
- [Tech stack](#tech-stack)
- [Contributing](#contributing)
- [License](#license)

## Overview

GlassTodo is a single-screen task list for Android, built with Kotlin and Jetpack Compose. It keeps the surface small: one list, a home-screen widget, and no account to create. Tasks live on the device and the app works fully offline.

Sync is optional. A small Cloudflare Worker with a D1 database stores the same tasks, serves a web page, and lets tasks added in the browser appear on the phone within fifteen minutes.

A static landing page for the project lives in [`docs/index.html`](docs/index.html).

## Features

| Feature | What it does |
| --- | --- |
| **Countdown per task** | A task with a due time counts down on the card: `1:30`, then `0:59` under a minute, then a red **Overdue**. The ticker is driven by the target timestamp, so it is still correct after the screen has been off. |
| **Home-screen widget** | A 4×2 or 4×3 widget with today's tasks, a thin completion circle, a category dot and an inline time. The check mark animates in, and the widget shows a live countdown. |
| **Optional sync** | Cloudflare Worker + D1. The app pulls in the foreground and every fifteen minutes in the background through WorkManager. |
| **Gestures** | Swipe right to complete, swipe left to delete, with an undo snackbar. Long lists stay in place thanks to stable keys and item placement animations. |
| **Design system** | One dark, monochrome language: 8/16/24 spacing scale, Urbanist for Latin text, Plex Arabic for Arabic, and a single set of status colours. |
| **Arabic and RTL** | Full right-to-left layout with Arabic strings, including the web page and the landing site. |

## How sync works

The Worker exposes a small JSON API and serves the web page from the same origin:

| Method | Route | Purpose |
| --- | --- | --- |
| `GET` | `/todos` | All tasks, including deleted tombstones |
| `POST` | `/todos` | Upsert by client-generated id |
| `PATCH` | `/todos/:id` | Partial update (`text`, `done`) |
| `DELETE` | `/todos/:id` | Tombstone delete |

Authentication is a single shared token. It is stored as a Worker secret and compared in constant time; the app and the web page each ask for it once and keep it locally. There are no user accounts.

Deletes travel as tombstones with a 30-day lifetime, so a delete made on one device reaches the other instead of being resurrected by the next push.

**Deploy the Worker:**

```bash
cd worker
npm install
npx wrangler d1 create glasstodo-db        # copy the database_id into wrangler.toml
npx wrangler d1 migrations apply glasstodo-db
npx wrangler secret put API_TOKEN          # choose a long random token
npx wrangler deploy
```

**Connect the app:** Profile → Sync → paste the Worker URL and the token → Save. The Home screen then shows a single quiet line with the last successful sync, and turns into a visible error card only when something is actually wrong.

## Install

1. Open the [latest release](https://github.com/abdullah4xx/GlassTodo/releases/latest).
2. Download `GlassTodo-<version>.apk`.
3. Allow installation from this source if Android asks.
4. Open the app. No account, no sign-in, no network required.

The app targets Android 14 (API 34) and runs on Android 8.0 (API 26) and later.

## Build from source

Requirements: JDK 17 and Android SDK 34.

```bash
git clone https://github.com/abdullah4xx/GlassTodo.git
cd GlassTodo
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`.

Two GitHub Actions workflows build the project: `build.yml` builds and attaches the APK on every push and tag, and `demo.yml` boots an emulator, records a short screen capture of the app and uploads it as an artifact.

## Project structure

```text
app/
  src/main/java/com/abdullah/glasstodo/
    MainActivity.kt          app shell, navigation, state
    HomeScreen.kt            main list, week strip, sync line
    AllListsScreen.kt        grouped list with swipe actions
    NotificationsScreen.kt   reminders view
    ProfileScreen.kt         theme, widget settings, sync setup
    TaskDetailDialog.kt      task editor
    TodoComposerSheet.kt     add-task sheet with date and time pickers
    Tacto.kt                 shared design components
    Palette.kt               status colours and spacing scale
    Countdown.kt             shared clock and countdown formatting
    Motion.kt                shared animations and transitions
    Todo.kt / TodoStore.kt   model and local persistence
    TodoRepository.kt        sync client
    SyncSettings.kt          sync URL and token form
    SyncWorker.kt            periodic background sync
    TodoWidgetProvider.kt    widget provider
    TodoWidgetService.kt     widget row factory
  src/main/res/              layouts, drawables, animations, fonts
worker/                      Cloudflare Worker: API, migrations, web page
docs/                        static landing page
scripts/                     emulator recording script
```

## Tech stack

| Layer | Technology |
| --- | --- |
| Language | Kotlin 1.9.24 |
| UI | Jetpack Compose, Material 3 (Compose BOM 2024.06.00) |
| Build | Gradle 8.11.1, Android Gradle Plugin 8.5.2 |
| Background work | WorkManager 2.9.0 (15-minute periodic sync) |
| Widget | RemoteViews, AppWidgetProvider, RemoteViewsService |
| Storage | SharedPreferences (JSON), no database on the device |
| Backend | Cloudflare Workers, D1 (SQLite), Wrangler |
| Web | Static HTML, CSS and JavaScript, no framework |

## Contributing

Issues and pull requests are welcome. Please keep changes small and focused, run `./gradlew assembleDebug` before opening a pull request, and follow the existing design language: monochrome, restrained motion, and one spacing scale.

## License

The repository has no license file yet, which means all rights are reserved. If you want to use the code, add a `LICENSE` file at the root (MIT or Apache-2.0 fit an Android project like this one) and update this section.

---

<a id="ar"></a>

<div dir="rtl">

# GlassTodo

**تطبيق مهام أندرويد هادي: قائمة واحدة، وِدجت على الشاشة الرئيسية، ومزامنة اختيارية بين الموبايل والويب.**

[English](README.md) · [العربية](#ar)

<p align="center">
  <img src="docs/img/home.png" width="26%" alt="الشاشة الرئيسية">
  <img src="docs/img/lists.png" width="26%" alt="كل القوائم">
  <img src="docs/img/add.png" width="26%" alt="إضافة مهمة">
</p>
<p align="center">
  <img src="docs/img/widget.png" width="62%" alt="الوِدجت بحجم 4×2">
</p>

**المحتويات**

- [نظرة عامة](#ar-overview)
- [المميزات](#ar-features)
- [طريقة المزامنة](#ar-sync)
- [التركيب](#ar-install)
- [البناء من المصدر](#ar-build)
- [هيكل المشروع](#ar-structure)
- [التقنيات](#ar-stack)
- [المساهمة](#ar-contributing)
- [الترخيص](#ar-license)

<a id="ar-overview"></a>
## نظرة عامة

GlassTodo قائمة مهام بشاشة واحدة، مكتوبة بـ Kotlin و Jetpack Compose. الشاشة بسيطة عن قصد: قائمة واحدة، وِدجت على الشاشة الرئيسية، ومن غير أي حساب. المهام محفوظة على الجهاز والتطبيق شغال من غير إنترنت.

المزامنة اختيارية. Cloudflare Worker صغير مع قاعدة D1 بيحفظ نفس المهام، وبيقدّم صفحة ويب، وبيخلي أي مهمة تضيفها من المتصفح توصل للموبايل في حدود ربع ساعة.

وفيه صفحة هبوط ثابتة للمشروع في [`docs/index.html`](docs/index.html).

<a id="ar-features"></a>
## المميزات

| الميزة | التفاصيل |
| --- | --- |
| **عدّاد لكل مهمة** | المهمة اللي ليها وقت بيعدّ نازل على الكارت: `1:30`، وتحت الدقيقة `0:59`، وبعد كده **متأخر** بالأحمر. العدّاد متبني على وقت الاستحقاق نفسه، فبيبقى صح حتى بعد ما الشاشة تقفل. |
| **وِدجت الشاشة الرئيسية** | وِدجت 4×2 أو 4×3 بمهام النهارده، دايرة تنفيذ رفيعة، نقطة لون لكل تصنيف، ووقت على نفس السطر. علامة الصح بتدخل بأنيميشن، والوقت بيعدّ نازل جوه الوِدجت. |
| **مزامنة اختيارية** | Cloudflare Worker + D1. التطبيق بيسحب في المقدمة، وكل ربع ساعة في الخلفية عن طريق WorkManager. |
| **الإيماءات** | سحب يمين يخلّص المهمة، وشمال يمسحها، مع خيار تراجع. القوايم الطويلة بتفضل في مكانها بفضل المفاتيح الثابتة وأنيميشن الترتيب. |
| **نظام تصميم واحد** | لغة واحدة داكنة وأحادية اللون: مسافات 8/16/24، خط Urbanist للإنجليزي و Plex Arabic للعربي، ومجموعة ألوان حالة واحدة بس. |
| **عربي و RTL** | دعم كامل للاتجاه من اليمين لليسار، في التطبيق والصفحة والموقع. |

<a id="ar-sync"></a>
## طريقة المزامنة

الـ Worker بيقدّم API صغير للـ JSON، وبيقدّم صفحة الويب من نفس العنوان:

| الطريقة | المسار | الوظيفة |
| --- | --- | --- |
| `GET` | `/todos` | كل المهام، بما فيها المحذوفة |
| `POST` | `/todos` | إضافة أو تحديث بمعرّف من العميل |
| `PATCH` | `/todos/:id` | تعديل جزئي (`text`, `done`) |
| `DELETE` | `/todos/:id` | حذف (tombstone) |

المصادقة بتوكن واحد مشترك، بيتخزن كـ secret في الـ Worker وبيتقارن بطريقة ثابتة الوقت. التطبيق والصفحة بيطلبوه مرة واحدة وبيحتفظوا بيه محليًا. مفيش حسابات مستخدمين.

الحذف بيتنقل كـ tombstone عمره 30 يوم، علشان الحذف من جهاز يوصل للجهاز التاني ومايرجعش تاني مع أول رفع.

**نشر الـ Worker:**

```bash
cd worker
npm install
npx wrangler d1 create glasstodo-db        # انسخ database_id في wrangler.toml
npx wrangler d1 migrations apply glasstodo-db
npx wrangler secret put API_TOKEN          # اختار توكن طويل وعشوائي
npx wrangler deploy
```

**ربط التطبيق:** الملف الشخصي ← Sync ← الصق رابط الـ Worker والتوكن ← حفظ. بعدها الشاشة الرئيسية بتعرض سطر واحد هادي بآخر مزامنة ناجحة، وبيتحول لكارت خطأ واضح بس لما يكون فيه مشكلة حقيقية.

<a id="ar-install"></a>
## التركيب

1. افتح [آخر إصدار](https://github.com/abdullah4xx/GlassTodo/releases/latest).
2. نزّل ملف `GlassTodo-<version>.apk`.
3. اسمح بالتثبيت من المصدر ده لو أندرويد طلب منك.
4. افتح التطبيق. مفيش حساب ولا تسجيل دخول ولا حاجة لإنترنت.

التطبيق بيستهدف أندرويد 14 (API 34) وبيشتغل على أندرويد 8.0 (API 26) وأحدث.

<a id="ar-build"></a>
## البناء من المصدر

محتاج JDK 17 و Android SDK 34.

```bash
git clone https://github.com/abdullah4xx/GlassTodo.git
cd GlassTodo
./gradlew assembleDebug
```

الملف بيطلع في `app/build/outputs/apk/debug/`.

فيه اتنين GitHub Actions: `build.yml` بيبني المشروع ويرفع الـ APK مع كل push و tag، و`demo.yml` بيشغّل محاكي ويسجل فيديو قصير للتطبيق ويرفعه كـ artifact.

<a id="ar-structure"></a>
## هيكل المشروع

```text
app/        تطبيق أندرويد (Kotlin + Compose)
  src/main/java/com/abdullah/glasstodo/
    MainActivity.kt          الهيكل والتنقل والحالة
    HomeScreen.kt            القائمة الرئيسية وشريط الأسبوع وسطر المزامنة
    AllListsScreen.kt        القوايم المجمعة مع السحب
    NotificationsScreen.kt   شاشة التنبيهات
    ProfileScreen.kt         الثيم وإعدادات الوِدجت والمزامنة
    TaskDetailDialog.kt      تعديل المهمة
    TodoComposerSheet.kt     شيت الإضافة مع اختيار التاريخ والوقت
    Tacto.kt                 مكونات التصميم المشتركة
    Palette.kt               ألوان الحالة ومقياس المسافات
    Countdown.kt             الساعة المشتركة وتنسيق العد التنازلي
    Todo.kt / TodoStore.kt   الموديل والتخزين المحلي
    TodoRepository.kt        عميل المزامنة
    SyncWorker.kt            المزامنة الدورية في الخلفية
    TodoWidgetProvider.kt    مزوّد الوِدجت
    TodoWidgetService.kt     صفوف الوِدجت
worker/     Cloudflare Worker: الـ API والترحيلات وصفحة الويب
docs/       صفحة الهبوط الثابتة
scripts/    سكربت تسجيل الديمو على المحاكي
```

<a id="ar-stack"></a>
## التقنيات

| الطبقة | التقنية |
| --- | --- |
| اللغة | Kotlin 1.9.24 |
| الواجهة | Jetpack Compose و Material 3 (Compose BOM 2024.06.00) |
| البناء | Gradle 8.11.1 و Android Gradle Plugin 8.5.2 |
| العمل في الخلفية | WorkManager 2.9.0 (مزامنة كل 15 دقيقة) |
| الوِدجت | RemoteViews و AppWidgetProvider و RemoteViewsService |
| التخزين | SharedPreferences (JSON)، من غير قاعدة بيانات على الجهاز |
| الخادم | Cloudflare Workers و D1 (SQLite) و Wrangler |
| الويب | HTML و CSS و JavaScript، من غير أي framework |

<a id="ar-contributing"></a>
## المساهمة

الـ issues والـ pull requests مرحّب بيها. خلّي التغيير صغير ومركّز، وشغّل `./gradlew assembleDebug` قبل ما تفتح pull request، والتزم بلغة التصميم الحالية: أحادي اللون، حركة هادية، ومقياس مسافات واحد.

<a id="ar-license"></a>
## الترخيص

المشروع مفيهوش ملف ترخيص لحد الآن، وده معناه إن كل الحقوق محفوظة لأصحابه. لو عايز ترخيص مفتوح المصدر، أضف `LICENSE` في الجذر (MIT أو Apache-2.0 هما الأنسب لمشروع أندرويد زي ده) وحدّث القسم ده.

</div>
