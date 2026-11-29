# إعداد محركات AI HUB المتعددة

## ما الذي يفعله الربط؟
يدعم الخادم محركات OpenAI وGoogle Gemini وAnthropic Claude. خيار «متعدد تلقائي» يجربها بهذا الترتيب: OpenAI ثم Gemini ثم Claude، وينتقل للمحرك التالي عند غياب المفتاح أو فشل الطلب.

## النشر على Cloudflare Workers
1. أنشئ Worker جديداً في حساب Cloudflare.
2. انسخ محتوى `ai-hub-worker/worker.js` إلى محرر Worker وانشره.
3. من Worker > Settings > Variables and Secrets أضف الأسرار التالية (Secrets):
   - `APP_PASSWORD`: رمز طويل عشوائي تستخدمه أنت عند فتح الدردشة.
   - `OPENAI_API_KEY`: مفتاح OpenAI API.
   - `GEMINI_API_KEY`: مفتاح Google AI Studio.
   - `ANTHROPIC_API_KEY`: مفتاح Anthropic.
4. أضف متغيرات اختيارية للنماذج:
   - `OPENAI_MODEL` (الافتراضي gpt-5.5)
   - `GEMINI_MODEL` (الافتراضي gemini-2.5-flash)
   - `ANTHROPIC_MODEL` (الافتراضي claude-sonnet-4-5)
5. احفظ وأعد نشر Worker. عنوانه يكون مثل `https://اسمك.workers.dev/api/chat`.
6. افتح دردشة AI HUB، اختر المحرك، والصق عنوان الخادم ورمز APP_PASSWORD.

## حماية المفاتيح
لا تضع مفاتيح المزودين في HTML أو JavaScript أو مستودع GitHub. يجب أن تبقى في Cloudflare Secrets. رمز APP_PASSWORD هو رمز دخول إلى الخادم وليس مفتاح مزود؛ لا تشاركه. يمكن ضبط `ALLOWED_ORIGIN` كمتغير عادي إلى أصل موقع الويب المنشور لتقييد CORS. واجهة Android التي تعمل من file:// قد تحتاج إعداد CORS مناسباً؛ أبقِ APP_PASSWORD مفعلاً.

## ملاحظة
هذا المستودع لا يحتوي حالياً على خادم منشور أو مفاتيح API. إضافة الملفات تجهز الكود، لكنها لا تعني أن المحركات أصبحت متصلة قبل نشر Worker وإضافة الأسرار. استخدام واجهات API قد يترتب عليه دفع حسب أسعار المزودين.


## النشر التلقائي من GitHub Actions
أُضيف سير العمل `.github/workflows/deploy-ai-hub-worker.yml`. من المستودع افتح Settings > Secrets and variables > Actions > New repository secret وأضف:
- `CLOUDFLARE_API_TOKEN`: رمز Cloudflare API بصلاحية إدارة Workers.
- `CLOUDFLARE_ACCOUNT_ID`: معرّف حساب Cloudflare.
- `AIHUB_APP_PASSWORD`: كلمة مرور قوية خاصة بدخول API.
- واحداً أو أكثر من `OPENAI_API_KEY` و`GEMINI_API_KEY` و`ANTHROPIC_API_KEY`.

بعد حفظ الأسرار شغّل workflow باسم **Deploy AI HUB Multi-Provider Worker** من تبويب Actions > Run workflow. سيُنشر العامل باسم `aihub-multi-worker`، وسيضبط أسرار المزودين الموجودة. رابط API الناتج:
`https://aihub-multi-worker.<your-subdomain>.workers.dev/api/chat`
استبدل <your-subdomain> بنطاق Workers الفعلي الظاهر في Cloudflare. لا ترسل المفاتيح السرية في المحادثة.
