<div align="center">

<img src="docs/img/widget.png" width="360" alt="ودجت GlassTodo">

# GlassTodo

**مهامك، بهدوء.** تطبيق مهام أندرويد بسيط: شاشة واحدة، ودجت على الشاشة الرئيسية، ومزامنة بين الموبايل والويب.

[![أندرويد](https://img.shields.io/badge/Android-8.0%2B-0A0A0B?style=flat-square&logo=android&logoColor=EDEDED)](#التركيب)
[![Kotlin](https://img.shields.io/badge/Kotlin-Compose-0A0A0B?style=flat-square&logo=kotlin&logoColor=EDEDED)](#البناء-من-المصدر)

[تحميل آخر إصدار](https://github.com/abdullah4xx/GlassTodo/releases/latest) · [صفحة الهبوط](docs/index.html)

</div>

---

## الشاشات

<table>
<tr>
<td><img src="docs/img/home.png" alt="الرئيسية"></td>
<td><img src="docs/img/lists.png" alt="كل القوائم"></td>
<td><img src="docs/img/add.png" alt="إضافة مهمة"></td>
</tr>
<tr>
<td align="center">الرئيسية</td>
<td align="center">كل القوائم</td>
<td align="center">إضافة مهمة</td>
</tr>
</table>

## المميزات

- **إضافة سريعة**: شيت واحد للاسم والتصنيف والتاريخ والوقت، والحقل بيفتح لوحده.
- **عدّاد لكل مهمة**: المهمة اللي ليها وقت بيعدّ نازل (ساعة:دقيقة، وتحت الدقيقة ثانية:ثانية)، وبعد الوقت بتبان **متأخر** بالأحمر.
- **سحب للتنفيذ**: سحب يمين يخلّص المهمة، شمال يمسحها، ومعاك **تراجع** بعد المسح.
- **ودجت 4×2 و4×3**: مهام النهارده، علامة تنفيذ رفيعة، نقطة لون لكل تصنيف، وزرار + للإضافة.
- **مزامنة في الخلفية** كل ربع ساعة، والودجت بيتحدث أول ما البيانات تتغير.
- **حالة مزامنة هادية**: سطر واحد في الرئيسية، وبيبقى واضح بس لو فيه خطأ حقيقي.
- **ثيمات**: أسود صافي، رمادي، وفاتح، بنفس اللغة البصرية.
- **عربي كامل** مع دعم RTL، وخط Plex Arabic للنصوص العربية.

## التركيب

1. افتح [آخر إصدار](https://github.com/abdullah4xx/GlassTodo/releases/latest) ونزّل ملف `GlassTodo-*.apk`.
2. على الموبايل: اسمح بالتثبيت من مصدر غير معروف لو طلب منك.
3. ثبّت وافتح التطبيق. مفيش حساب ومفيش تسجيل.

> التطبيق بيشتغل لوحده من غير إنترنت. المزامنة اختيارية.

## المزامنة (اختياري)

المزامنة بتخليك تضيف مهام من صفحة ويب وتلاقيها على الموبايل. محتاجة Cloudflare Worker واحد وقاعدة D1، والخطة المجانية كفاية.

```bash
cd worker
npm install
npx wrangler d1 create glasstodo
npx wrangler d1 migrations apply glasstodo
npx wrangler deploy
```

بعد النشر هتاخد رابط الـ Worker وتوكن، وتحطهم في التطبيق: **الملف الشخصي ← Sync ← الصق الرابط والتوكن ← حفظ**.

الصفحة بتفتح من نفس رابط الـ Worker، وبتشتغل على أي متصفح.

## البناء من المصدر

محتاج **JDK 17** و**Android SDK 34**.

```bash
git clone https://github.com/abdullah4xx/GlassTodo
cd GlassTodo
./gradlew assembleDebug
```

الملف بيطلع في `app/build/outputs/apk/debug/`.

## الموقع

صفحة الهبوط في مجلد [`docs/`](docs/) — HTML واحد، خطوط محلية، من غير أي اعتماديات خارجية. تقدر تشغلها من `main` عن طريق GitHub Pages.

## هيكل المشروع

```
app/        تطبيق أندرويد (Kotlin + Compose)
worker/     Cloudflare Worker: الـ API وصفحة الويب
docs/       صفحة الهبوط
scripts/    سكربت تسجيل الديمو على المحاكي
```

