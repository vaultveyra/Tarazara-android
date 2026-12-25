# زیرساخت اولیه Android — ترازآرا

**وضعیت:** اسکلت Android، پایه UI، کامپوننت‌های مشترک و ورودی مبلغ صحیح پیاده‌سازی شده‌اند؛ نیازمند آزمون دستگاه و بازبینی بصری.
**شاخه کاری:** \`feature/android-foundation\`
**آخرین CI موفق:** https://github.com/VaultVeyra/Tarazara-android/actions/runs/51812000390
**CI مربوط به Pull Request:** https://github.com/VaultVeyra/Tarazara-android/actions/runs/51812005099
**Commit تأییدشده:** \`e1c5426435813d6923bf1ca51cfbac81664db51f\`

## تصمیم‌های فنی اولیه
- زبان: Kotlin
- رابط: Jetpack Compose و Material 3
- ساخت: Gradle Kotlin DSL و Gradle Wrapper 9.6.0
- معماری هدف: Clean Architecture + MVVM؛ ماژول‌بندی تدریجی پس از تثبیت قراردادهای دامنه
- حداقل Android فعلی: API 23 به‌صورت موقت؛ پیش از انتشار با ماتریس دستگاه‌ها بازبینی می‌شود.
- compile/target SDK فعلی: API 36؛ Compose BOM برابر 2026.04.01 (Compose 1.11).
- JDK: 17
- امضای انتشار: پیکربندی نشده؛ Build آزمایشی Debug بدون Secret است.

## ساختار و اجزای پایه
- \`app/\`: ماژول Android اولیه
- \`MainActivity.kt\`: صفحه پایه معرفی محصول
- \`TarazaraTheme.kt\`: توکن‌های رنگ، تم روشن/تاریک، تایپوگرافی و جهت RTL/LTR
- \`ui/components/TarazaraComponents.kt\`: دکمه‌ها، کارت، عنوان بخش و نشان وضعیت
- \`ui/components/TarazaraAmountField.kt\`: ورودی مبلغ صحیح با رقم‌های فارسی/عربی‌هندی/لاتین و مقدار canonical لاتین
- \`app/src/test/.../AmountInputTest.kt\`: پنج آزمون واحد منطق نرمال‌سازی و تبدیل مبلغ
- \`res/values/strings.xml\`: منابع فارسی
- \`res/values-en/strings.xml\`: منابع انگلیسی
- \`res/xml/locales_config.xml\`: فهرست زبان‌های برنامه
- \`.github/workflows/android-ci.yml\`: تست واحد و Build آزمایشی بدون امضا
- \`gradlew\`، \`gradlew.bat\` و \`gradle/wrapper/\`: Wrapper رسمی

## ساخت و آزمون محلی
پس از نصب Android Studio، Android SDK API 36 و JDK 17:
\`\`\`bash
./gradlew --no-daemon :app:testDebugUnitTest :app:assembleDebug
\`\`\`

## شواهد و حدود تأیید
- اجرای Push CI با شناسه \`51812000390\` و اجرای PR CI با شناسه \`51812005099\` هر دو موفق شدند.
- هر دو Job مرحله تست واحد و ساخت APK و بارگذاری APK را با موفقیت گذراندند.
- Artifact با نام \`tarazara-debug\` و شناسه \`17858327703\` ایجاد شد؛ اندازه ZIP برابر 11,234,168 بایت و اندازه APK داخلی 11,703,569 بایت است.
- پنج آزمون واحد ورودی مبلغ در CI اجرا شدند؛ CI سبز، نصب و اجرای واقعی روی دستگاه، آزمون UI، صحت محاسبات مالی یا آمادگی انتشار را اثبات نمی‌کند.
- ورودی مبلغ فعلی فقط مبلغ صحیح غیرمنفی را پشتیبانی می‌کند؛ اعشار، ارزهای متعدد، قالب‌بندی هزارگان هنگام تایپ و منطق مالیاتی خارج از دامنه آن هستند.
- فونت فارسی اختصاصی، انتخاب زبان درون برنامه، Room، Hilt، WorkManager، DataStore، معماری داده و منطق حسابداری هنوز اضافه نشده‌اند.
- کلید امضا و چهار GitHub Actions Secret عمداً ساخته یا استفاده نشده‌اند.


## ماژول کالا و خدمات — وضعیت پیاده‌سازی اولیه
- صفحه فهرست و فرم تعریف قلم با Jetpack Compose افزوده شده است.
- سه نوع قلم با نمایش شرطی تنظیمات انبار پیاده‌سازی شده‌اند.
- مدل دامنه اولیه و اعتبارسنجی واحد در آزمون‌های JUnit اضافه شده است.
- داده‌های صفحه فعلاً در حافظه نشست هستند؛ اتصال Room و تست نصب روی دستگاه فیزیکی هنوز انجام نشده است.
- هیچ موجودی فعلی از فرم دریافت نمی‌شود و محاسبه موجودی به گردش‌های انبار موکول است.
