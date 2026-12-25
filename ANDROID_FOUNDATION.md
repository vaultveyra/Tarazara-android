# زیرساخت اولیه Android — ترازآرا

**وضعیت:** اسکلت اولیه Android با Gradle Wrapper رسمی در CI با موفقیت ساخته و Artifact آن بارگذاری شده است.
**شاخه کاری:** `feature/android-foundation`
**Commit تأییدشده:** `d362f15c442f31357224f8e96fea5b6b457884f6`
**اجرای CI:** https://github.com/VaultVeyra/Tarazara-android/actions/runs/51805124024
**Artifact:** `tarazara-debug` — حدود 11.2 MB — شناسه `17855987601`

## تصمیم‌های فنی اولیه
- زبان: Kotlin
- رابط: Jetpack Compose و Material 3
- ساخت: Gradle Kotlin DSL
- معماری هدف: Clean Architecture + MVVM؛ ماژول‌بندی تدریجی پس از تثبیت قراردادهای دامنه
- حداقل Android فعلی: API 23 به‌صورت موقت؛ پیش از انتشار با ماتریس دستگاه‌ها بازبینی می‌شود.
- compile/target SDK فعلی: API 36؛ Compose BOM برابر 2026.04.01 (Compose 1.11).
- JDK: 17
- Gradle Wrapper: نسخه 9.6.0؛ اعتبارسنجی Wrapper و Build در CI موفق بوده‌اند.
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

برای ساخت محلی از Gradle Wrapper ثبت‌شده در مخزن استفاده کنید تا نسخه Gradle بین توسعه‌دهندگان و CI یکسان باشد.

## شواهد و حدود تأیید
- اعتبارسنجی Gradle Wrapper: موفق.
- راه‌اندازی JDK 17 و Android SDK: موفق.
- اجرای `./gradlew --no-daemon :app:assembleDebug`: موفق.
- بارگذاری Artifact با نام `tarazara-debug`: موفق.
- این نتیجه فقط کامپایل و بسته‌بندی APK آزمایشی Debug را تأیید می‌کند؛ نصب، اجرای واقعی، آزمون رابط، آزمون مالی و آزمون روی دستگاه‌های فیزیکی هنوز انجام نشده‌اند.
- صفحه فعلی صرفاً نقطه ورود فنی است، نه طراحی نهایی داشبورد.
- Room، Hilt، WorkManager، DataStore، چندزبانه‌سازی اجرایی و منطق حسابداری هنوز اضافه نشده‌اند.
- کلید امضا و چهار GitHub Actions Secret عمداً ساخته یا استفاده نشده‌اند.
