# زیرساخت اولیه Android — ترازآرا

**وضعیت:** اسکلت اولیه؛ اجرای CI تا مرحله نصب SDK پیش رفته است. بسته نامعتبر API 37 شناسایی شد و تنظیمات موقت Build به API 36 پایدار تغییر کرده و نسخه Compose نیز برای سازگاری با API 36 روی شاخه پایدار 1.11 تنظیم شده؛ نتیجه Build نهایی هنوز تأیید نشده است.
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
- تا زمان اجرای موفق CI، این اسکلت «Build‌شده و تأییدشده» محسوب نمی‌شود.
- کلید امضا و چهار GitHub Actions Secret عمداً ساخته یا استفاده نشده‌اند.
