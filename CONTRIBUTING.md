# Contributing to GlassTodo

Thanks for taking a look. This is a personal project, but issues and pull requests are welcome. Keep changes small and focused, and follow the existing design language: monochrome, restrained motion, one spacing scale.

## Build the app

Requirements: JDK 17 and the Android SDK (compileSdk 34, minSdk 26).

```bash
git clone https://github.com/abdullah4xx/GlassTodo
cd GlassTodo
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew :app:assembleDebug        # APK at app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest    # unit tests
./gradlew :app:lintDebug            # Android Lint, report at app/build/reports/
```

Release builds read the keystore from the environment (`GLASSTODO_KEYSTORE`, `GLASSTODO_KEYSTORE_PASSWORD`). Without them the release build is unsigned; debug builds need nothing.

## Run the worker locally

```bash
cd worker
npm install
npx wrangler d1 create glasstodo-db          # once, copy the id into wrangler.toml
npx wrangler d1 migrations apply glasstodo-db --local
npx wrangler secret put API_TOKEN            # any value locally
npx wrangler dev                             # serves the API and the web page
```

Then point the app at the local URL (Profile → Sync) with the same token. Deploy with `npx wrangler deploy` from `worker/` only; the landing page in `docs/` belongs to GitHub Pages and must not be used as the worker's asset root.

## Branches and commits

- Branch from `main`: `feat/short-name`, `fix/short-name`, `docs/short-name`, `refactor/short-name`.
- Commits are imperative and scoped: `fix: keep local tasks when sync fails`, `docs: add privacy and terms pages`.
- One topic per pull request. Say what changed and why, and include a screenshot for anything visual.
- Do not bump `versionCode`/`versionName` in a pull request; releases are cut separately.

## Before you open a pull request

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Lint must report zero errors. Fix warnings where they are real; if a warning is deliberate, explain it in the pull request.

## Style

- Kotlin, Compose, Material 3. No new third-party SDKs without discussing it first.
- Colours, spacing and shape values come from the shared tokens; do not hardcode them in screens.
- Strings that the user reads are bilingual where the screen already is; Arabic uses IBM Plex Sans Arabic.
- Keep the visual language: true black, greys, no accent colour, quiet motion.

## Reporting bugs and asking for features

Use the issue templates. For a bug, include the app version, the Android version and device, and the exact steps. If it involves sync, include the sync status line (it shows the request URL and HTTP code) but never your token.

---

## بالعربي

المساهمة مرحّب بيها، بس خلّي التغيير صغير ومركّز. شغّل `./gradlew :app:assembleDebug` و`./gradlew :app:testDebugUnitTest` قبل ما تفتح pull request. الألوان والمسافات بتيجي من التوكنز المشتركة مش أرقام في الشاشات، والتصميم يفضل زي ما هو: أسود، رمادي، بدون لون أساسي، وحركة هادية. انشر الـ Worker من فولدر `worker/` بس، وصفحة `docs/` بتاعة GitHub Pages. متغيّرش رقم الإصدار في الـpull request.
