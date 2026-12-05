# تشغيل خادم FreeAIGateway وربطه بتطبيق Android

التطبيق عميل فقط. يجب تشغيل FreeAIGateway على جهاز أو خادم متاح عبر الشبكة.

## 1. تشغيل الخادم

على جهاز Linux/VPS موثوق مع Docker وDocker Compose:

```bash
git clone --recurse-submodules https://github.com/azd103307-bot/SHADOW-Xx.git
cd SHADOW-Xx/tools/FreeAIGateway

ENCRYPTION_KEY="$(openssl rand -hex 32)"
printf "ENCRYPTION_KEY=%s\nPORT=3001\nDASHBOARD_ORIGINS=https://localhost\n" "$ENCRYPTION_KEY" > .env

docker compose up -d
```

افتح لوحة التحكم محلياً على الخادم، أضف مفاتيح مزودي الخدمة التي تملكها، ثم انسخ unified API key من صفحة المفاتيح. لا تضع هذا المفتاح في GitHub.

## 2. إتاحة الخادم للتطبيق

- استخدم نطاق HTTPS وشهادة TLS صحيحة.
- اجعل reverse proxy يمرر الطلبات إلى المنفذ الداخلي 3001.
- اضبط `DASHBOARD_ORIGINS=https://localhost` في بيئة الخادم للسماح بأصل تطبيق Capacitor على Android.
- أعد تشغيل الحاوية بعد تعديل متغيرات البيئة.
- لا تفتح منفذ 3001 مباشرة للإنترنت ولا تستخدم `HOST_BIND=0.0.0.0` على خادم عام. المشروع الأصلي مصمم لمستخدم واحد؛ ضع reverse proxy مع TLS وقيود وصول إضافية، ولا تشارك مفتاح البوابة.

## 3. إعداد التطبيق

في تطبيق SHADOW AI أدخل:
- عنوان الخادم، مثل `https://ai.example.com`
- unified API key الذي نسخته من لوحة الخادم

اضغط «اتصال وتحميل النماذج». عند النجاح ستظهر النماذج المتاحة.

## 4. حدود مهمة

- الخادم يحتاج اتصال إنترنت للوصول إلى مزودي النماذج.
- مفاتيح المزودين والحصص المجانية أو المدفوعة تتبع حساباتك لدى كل مزود؛ لا تنتقل مع ملفات المشروع.
- لا تشارك unified API key؛ من يملكه يستطيع استهلاك موارد الخادم.
- لا تعتبر الاتصال آمناً على شبكة عامة دون HTTPS وحماية وصول مناسبة.
