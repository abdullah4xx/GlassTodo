/**
 * tend.abdullah684u.workers.dev — واجهة تانية لنفس الوركر.
 *
 * الـworkers.dev بيدّي كل سكربت اسم واحد بس، فمفيش طريقة تخلي glasstodo يرد على
 * اسمين. السكربت ده بيمرّر الطلب زي ما هو (نفس المسار والهيدرز والبودي) للوركر
 * الأصلي عن طريق service binding، فالرد بيبقى هو هو: الصفحة على / والـAPI على
 * /todos و/auth/login وباقي المسارات، ومفيش نسخة تانية من الكود ولا أسرار مكررة.
 */
export default {
  fetch(request, env) {
    return env.APP.fetch(request);
  },
};
