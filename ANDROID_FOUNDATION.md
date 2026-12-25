# زیرساخت اولیه Android — ترازآرا

**وضعیت:** اسکلت اولیه در CI ساخته شده است. Gradle Wrapper رسمی نسخه 9.6.0 در Commit `777ceef01570219508c778b102f9347925cd3b7b` به شاخه کاری اضافه شده و checksum فایل JAR و توزیع Gradle در فرایند تولید کنترل شده است. CI مبتنی بر Wrapper در انتظار اجرای موفق روی همین Commit است؛ موفقیت Build با Wrapper هنوز تأیید نشده است. Buildهای موفق قبلی با نصب مستقیم Gradle انجام شده‌اند. نصب روی دستگاه واقعی و آزمون عملکردی نیز هنوز انجام نشده‌اند.
**شاخه کاری:** `feature/android-foundation`

## تصمیم‌های فنی اولیه
- زبان: Kotlin
- رابط: Jetpack Compose و Material 3
- ساخت: Gradle Kotlin DSL
- معماری هدف: Clean Architecture + MVVM؛ ماژول‌بندی تدریجی پس از تثبیت قراردادهای دامنه
- حداقل Android فعلی: API 23 به‌صورت موقت؛ پیش از انتشار با ماتریس دستگاه‌ها بازبینی می‌شود.
- compile/target SDK فعلی: API 36؛ Compose BOM برابر 2026.04.01 (Compose 1.11) انتخاب شده تا الزام API 37 نسخه 1.12 وارد این مرحله نشود. پس از تثبیت پشتیبانی SDK و CI قابل ارتقاء است.
- JDK: 17
- امضای انتشار: فعلاً پیکربندی نشده؛ این شاخه فقط Build آزمایشی Debug بدون Secret دارد.

## ساختار فعلی
- `app/`: ماژول Android اولیه
- `app/src/main/java/com/tarazara/app`: نقطه ورود Compose
- `.github/workflows/android-ci.yml`: Build آزمایشی بدون امضا
- `settings.gradle.kts` و `build.gradle.kts`: تنظیمات Gradle
- `gradlew`، `gradlew.bat` و `gradle/wrapper/`: Gradle Wrapper رسمی 9.6.0 با checksum توزیع ثابت‌شده

## اجرای محلی
پس از نصب Android Studio و Android SDK سازگار با API 36 و JDK 17:
```bash
./gradlew --no-daemon :app:assembleDebug
```

برای ساخت محلی از Gradle Wrapper ثبت‌شده در مخزن استفاده کنید تا نسخه Gradle بین توسعه‌دهندگان و CI یکسان باشد. پیش از اجرا، JDK 17 و Android SDK API 36 نصب باشند.

## محدودیت‌های این مرحله
- صفحه فعلی صرفاً نقطه ورود فنی است، نه طراحی نهایی داشبورد.
- Room، Hilt، WorkManager، DataStore، چندزبانه‌سازی و منطق حسابداری هنوز اضافه نشده‌اند.
- Buildهای قبلی Debug در CI موفق بوده‌اند، اما با Wrapper جدید هنوز اجرای موفق CI ثبت نشده است.
- موفقیت Build به معنی تأیید معماری نهایی، آزمون روی دستگاه واقعی یا آماده‌بودن برای انتشار نیست.
- کلید امضا و چهار GitHub Actions Secret عمداً ساخته یا استفاده نشده‌اند.
