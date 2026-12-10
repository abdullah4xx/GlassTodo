# Security Policy

## Reporting a vulnerability

Please do not open a public issue for a security problem.

Report it privately through GitHub's [private vulnerability reporting](https://github.com/abdullah4xx/GlassTodo/security/advisories/new) on this repository. If that is not available to you, email **abdullah684u@gmail.com** with the subject line `GlassTodo security`.

Include what you can: the affected part (Android app, worker, web page, widget), the app version, the steps to reproduce, and what an attacker could do with it. Do not include real tokens, real tasks, or anyone else's data.

You can expect an acknowledgement within a few days. This is a personal project maintained in spare time, so there is no bug bounty and no formal SLA, but reports are taken seriously and fixed as soon as they can be.

## What is in scope

- The Android app in this repository (including the widget and the background sync worker).
- The Cloudflare Worker and the web page it serves.
- Credential handling: how the sync token and the Google ID token are stored, sent and cleared.

## What is not in scope

- Your own deployment: the D1 database, the `API_TOKEN` secret and the Cloudflare account are yours to secure. A leaked token is not a vulnerability in this project; rotate it with `wrangler secret put API_TOKEN` and re-enter it in the app.
- Reports that need physical access to an unlocked device.
- Findings from automated scanners with no working exploit described.

## How the app handles secrets today

- The sync token (or the Google ID token) is stored in the app's private `SharedPreferences` and sent only to the worker URL you configured, in an `Authorization: Bearer` header.
- The web page stores the token in `localStorage` for its own origin and talks only to the same worker.
- Nothing is logged. There is no analytics and no third-party SDK.
- The worker compares the token against a secret in constant time, and verifies Google ID tokens (signature, audience, issuer, expiry) before trusting them.

## Supported versions

Only the latest release receives fixes. Older APKs are not patched; install the newest release from the [releases page](https://github.com/abdullah4xx/GlassTodo/releases/latest).

---

## بالعربي

لو لقيت ثغرة، **متبلّغهاش في Issue عام**. استخدم الإبلاغ الخاص على GitHub من صفحة Security في الريبو، أو ابعت على **abdullah684u@gmail.com** بموضوع `GlassTodo security`. اكتب الجزء المتأثر (التطبيق، الـWorker، الصفحة، الودجت)، وإزاي تتكرر المشكلة، وإيه اللي ممكن يحصل. متبعتش توكنات حقيقية ولا مهام حد. مفيش مكافآت مالية، بس البلاغات بتتعامل بجدية وبتتصلّح في أقرب وقت. آخر إصدار بس هو اللي بياخد إصلاحات.
