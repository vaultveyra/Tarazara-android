# زیرساخت اولیه Android — ترازآرا

**وضعیت:** اسکلت Android و پایه اولیه رابط کاربری در شاخه کاری پیاده‌سازی شده‌اند.
**شاخه کاری:** `feature/android-foundation`
**آخرین CI موفق پیش از تغییرات UI:** https://github.com/VaultVeyra/Tarazara-android/actions/runs/51805744804
**Commit آن CI:** `2cb9a5ddde579fbfe30dbc1cc21d7af22b1ac8f3`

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
- `app/`: ماژول Android اولیه
- `MainActivity.kt`: صفحه پایه معرفی محصول
- `TarazaraTheme.kt`: توکن‌های رنگ، تم روشن/تاریک، تایپوگرافی و جهت RTL/LTR
- `res/values/strings.xml`: منابع فارسی
- `res/values-en/strings.xml`: منابع انگلیسی
- `res/xml/locales_config.xml`: فهرست زبان‌های برنامه
- `.github/workflows/android-ci.yml`: Build آزمایشی بدون امضا
- `gradlew`، `gradlew.bat` و `gradle/wrapper/`: Wrapper رسمی

## ساخت محلی
پس از نصب Android Studio، Android SDK API 36 و JDK 17:
```bash
./gradlew --no-daemon :app:assembleDebug
```

## شواهد و حدود تأیید
- CI مبتنی بر Wrapper با موفقیت اجرا شده است؛ آخرین اجرای موفق پیش از تغییرات UI در Commit `2cb9a5d` بود.
- تغییرات تازه UI باید در اجرای بعدی CI کامپایل و بسته‌بندی شوند؛ تا آن زمان این کد تأییدشده محسوب نمی‌شود.
- Build موفق فقط کامپایل و بسته‌بندی APK را تأیید می‌کند؛ نصب، اجرای واقعی، آزمون رابط، آزمون مالی و آزمون دستگاه فیزیکی جداگانه لازم‌اند.
- فونت فارسی اختصاصی، انتخاب زبان درون برنامه، Room، Hilt، WorkManager، DataStore، معماری داده و منطق حسابداری هنوز اضافه نشده‌اند.
- کلید امضا و چهار GitHub Actions Secret عمداً ساخته یا استفاده نشده‌اند.
