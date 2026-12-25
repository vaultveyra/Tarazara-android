# زیرساخت اولیه Android — ترازآرا

**وضعیت:** اسکلت اولیه با موفقیت در GitHub Actions ساخته شد. اجرای Debug build (unsigned) روی JDK 17 و Android API 36 با نتیجه `success` پایان یافت و Artifact با نام `tarazara-debug` بارگذاری شد. این نتیجه فقط Build خودکار را تأیید می‌کند؛ نصب روی دستگاه واقعی و آزمون عملکردی هنوز انجام نشده است.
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

## اجرای محلی
پس از نصب Android Studio و Android SDK سازگار با API 36 و JDK 17:
```bash
gradle :app:assembleDebug
```

این مخزن هنوز Gradle Wrapper ندارد؛ در گام بعدی Wrapper رسمی تولید و Commit می‌شود. CI در حال حاضر از Gradle 9.6.0 استفاده می‌کند؛ Wrapper رسمی در گام بعدی اضافه می‌شود.

## محدودیت‌های این مرحله
- صفحه فعلی صرفاً نقطه ورود فنی است، نه طراحی نهایی داشبورد.
- Room، Hilt، WorkManager، DataStore، چندزبانه‌سازی و منطق حسابداری هنوز اضافه نشده‌اند.
- Build خودکار Debug در CI موفق است؛ با این حال این موضوع به معنی تأیید معماری نهایی، آزمون روی دستگاه واقعی یا آماده‌بودن برای انتشار نیست.
- کلید امضا و چهار GitHub Actions Secret عمداً ساخته یا استفاده نشده‌اند.
