# مسبحة النور

تطبيق مسبحة عربي بواجهة خضراء وذهبية مستوحاة من صورتَي التصميم المرفوعتين بتاريخ 30 نوفمبر 2026. النمط الافتراضي مزخرف، ويمكن التبديل إلى نمط بسيط داكن مستوحى من الصورة الثانية.

## المزايا
- عداد تسبيح مع زيادة 1 أو 5 أو 10 أو 33 أو 100، ونقصان وتراجع وتصفير.
- مكتبة أذكار، بحث، مفضلة، وإضافة وتعديل وحذف الأذكار المخصصة.
- ساعة حية وتاريخ ميلادي وهجري وخيار 12/24 ساعة.
- أهداف عامة وخاصة لكل ذكر، وشريط تقدم.
- إجمالي التسبيحات، سجل يومي، نشاط أسبوعي وشهري، وسلاسل الأيام.
- جولات ومؤقت جلسة وسجل جلسات.
- مؤثرات صوتية واهتزاز، وضع التركيز، تكبير الأرقام وملء الشاشة.
- تذكير اختياري وإبقاء الشاشة مضاءة حيث يدعم المتصفح ذلك.
- نسخ احتياطي JSON واستعادة وتصدير CSV.
- حفظ تلقائي محلياً، ودعم العمل دون اتصال بعد أول تحميل عبر Service Worker.

## التشغيل
افتح index.html عبر خادم HTTPS أو عبر GitHub Pages. بعد أول تحميل، يمكن تثبيت التطبيق على الهاتف والعمل به دون اتصال. بعض وظائف المتصفح مثل الإشعارات وWake Lock تحتاج HTTPS وصلاحية الجهاز.

## حد الحجم
ملفات الموقع صغيرة جداً مقارنة بحد 800 KiB. سير العمل يتحقق من حجم الحزمة قبل نشرها ويرفع نسخة ZIP قابلة للتنزيل كـ Artifact.

## البيانات والخصوصية
لا يرسل التطبيق أعدادك أو أذكارك إلى خادم. البيانات محفوظة في تخزين المتصفح على جهازك؛ استخدم النسخ الاحتياطي عند تبديل الجهاز أو المتصفح.

## تفعيل رابط الويب العام (GitHub Pages)

تحتاج صلاحية مالك المستودع لتفعيل Pages للمرة الأولى. من GitHub افتح Settings ثم Pages، واختر GitHub Actions ضمن Build and deployment. بعد ذلك يمكن نشر محتوى `_site` الذي ينشئه سير العمل. صلاحية الربط الآلي المتاحة في هذه الجلسة لا تسمح بإنشاء موقع Pages لأول مرة، لذلك يتم بناء ملف ZIP والتحقق منه ورفعه تلقائياً كـ Artifact من دون الادعاء بأن رابط الويب منشور.


حالة التحقق: تم فحص JavaScript المضمّن من دون أخطاء نحوية. يتم التحقق في GitHub Actions من أن حزمة التطبيق أقل من 800 KiB قبل حفظها كملف تنزيل.


## 100-feature edition

The current edition includes the original 50 quick features and a second set of 50 additions: saved counter profiles, count limits and direction, timed auto-count, speech output, orientation and installation helpers, storage and offline diagnostics, additional exports, sortable dhikr lists, per-dhikr notes, color palettes, font choices, motion reduction, shake counting, target milestones, comparisons and session reports. Browser-dependent options are shown only as supported by the user's device and browser.
