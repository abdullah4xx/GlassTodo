# إعداد GlassTodo الجديد + المزامنة (خطوة خطوة)

الفكرة: Worker على Cloudflare بيخزن المهام في D1، والصفحة بتتقدم من نفس الـWorker، والتطبيق بيزامن معاه ويفضل شغال أوفلاين.

محتاج: Git، و Node 18 أو أحدث، وحساب Cloudflare (مجاني يكفي)، وحساب GitHub متسجل دخول على جهازك.

## الخطوة 1) جيب الباتش على فرع جديد
حط ملف `glasstodo-TACTO-full.patch` برّه فولدر الريبو (مثلًا في Downloads)، وبعدين من فولدر الريبو:
```bash
git checkout main
git pull
git checkout -b tacto-redesign
git apply ~/Downloads/glasstodo-TACTO-full.patch   # عدّل المسار لو الملف في مكان تاني
```
بعد الأمر ده هيظهر فولدر `worker` في الريبو. الباتش فيه الخطوط والأيقونات، فاستخدمه هو، مش النسخ اليدوي.

## الخطوة 2) جهّز الـWorker
من فولدر الريبو:
```bash
cd worker
npm install
npx wrangler login
```
المتصفح هيفتح، سجّل دخول بحساب Cloudflare ووافق.

## الخطوة 3) اعمل قاعدة البيانات
```bash
npx wrangler d1 create glasstodo-db
```
هيطبعلك `database_id`. افتح `worker/wrangler.toml` وبدّل `PUT-YOUR-DATABASE-ID-HERE` بالقيمة دي. الـdatabase_id مش سر، عادي يتحط في الريبو.

## الخطوة 4) طبّق الميجريشن
```bash
npx wrangler d1 migrations apply glasstodo-db --remote
```
بيطبّق `0001` (الجدول) و`0002` (التاريخ والتصنيف والإيموجي). اكتب `y` لما يسألك.

## الخطوة 5) التوكن (سر، متبعتوش لحد)
```bash
openssl rand -hex 32
```
انسخ الناتج واحفظه في مكان خاص بيك (مدير باسوردات مثلًا). ممنوع تبعته في أي شات ولا تحطه في ملف جوه الريبو ولا ترفعه على GitHub. بعدها:
```bash
npx wrangler secret put API_TOKEN
```
الصق التوكن لما يسألك (مش هيظهر وانت بتلصق، ده طبيعي).

## الخطوة 6) انشر
```bash
npx wrangler deploy
```
هيطبع الرابط: `https://glasstodo.<حسابك>.workers.dev`. اختبار سريع (غيّر الرابط والتوكن، وماتسيبش الأمر ده في سجل مشترك):
```bash
curl -H "Authorization: Bearer التوكن" https://glasstodo.<حسابك>.workers.dev/todos
```
لازم يرجّع `[]`.

> **تنبيه مهم:** انشر من فولدر `worker/` بس. صفحة الهبوط (`docs/`) بتترفع على GitHub Pages وخلاص. لو رفعتها كـassets للـWorker، طبقة الملفات الثابتة بترد على `/todos` بـ404 فاضي، والتطبيق يقول «Wrong URL» وهو مش غلطان. بعد النشر اتأكد:
> - `curl -i https://<الرابط>/todos` من غير توكن → لازم `401` (مش 404)
> - `curl -i -X OPTIONS https://<الرابط>/todos` → لازم `204`

## الخطوة 7) جرّب الصفحة
افتح نفس الرابط في المتصفح، الصق التوكن، دخول. تقدر تضيف وتعلّم وتحذف. التوكن بيتحفظ على الجهاز ده بس.

## الخطوة 8) ارفع الفرع (من غير merge)
ارجع لفولدر الريبو:
```bash
cd ..
git status        # اتأكد إن مفيش ملف اسمه .dev.vars أو فيه التوكن ضمن اللي هيترفع
git add -A
git commit -m "feat: TACTO redesign + sync API + web page"
git push -u origin tacto-redesign
```

## الخطوة 9) ابني الـAPK من GitHub
1. افتح الريبو على GitHub، تبويب **Actions**.
2. اختار الـworkflow **Build APK** من القايمة اللي على الشمال.
3. دوس **Run workflow**، واختار الفرع `tacto-redesign`، وبعدين **Run workflow**.
4. استنى لحد ما يخلص (علامة خضرا)، افتح التشغيل، ونزّل من **Artifacts** الملف `GlassTodo-debug-apk`.

مش لازم تعمل merge للـmain. لو البناء فشل، ابعت سجل الخطأ (من غير أي توكن) وهنصلحه.

## الخطوة 10) ثبّت التطبيق واربطه
ثبّت الـAPK، افتح تبويب **Profile**، افتح **Sync & Account**، حط رابط الـWorker (لازم https) والتوكن، واضغط **Save & sync now**. بعد كده بيزامن لوحده لما تفتح التطبيق وبعد كل تعديل، والودجت كمان.

## ملاحظات
- الثيم الجديد TACTO هو الافتراضي، والثيمات الأربعة القديمة لسه موجودة في Profile > Appearance. أول تشغيل بيحوّل أي ثيم محفوظ قبل كده لـTACTO مرة واحدة.
- الخطوط (Urbanist + IBM Plex Sans Arabic) متضمنة في الباتش، مش محتاج تنزل حاجة.
- المهام القديمة (بأرقام) بتتحول لنص تلقائي ومبتضيعش.
- لو التوكن اتسرّب أو عاوز تغيّره: `npx wrangler secret put API_TOKEN` من فولدر `worker`، وبعدين حدّثه في التطبيق والصفحة.
- المحذوفات بتتخزن 30 يوم كـtombstone علشان الحذف يتزامن، وبعدها بتتمسح.
- الـAPK debug وفيه تحذير بلاي بروتكت معروف، مش اتغيّر.
