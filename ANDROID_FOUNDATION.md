# وضعیت فنی و زیرساخت Android — ترازآرا | TARAZARA

**مرجع محصول:** `MASTER_REFERENCE.md` نسخه 2.4.0  
**مخزن رسمی:** https://github.com/VaultVeyra/Tarazara-android  
**شاخه کاری جاری:** `rebuild/product-aligned-foundation`  
**وضعیت:** زیرساخت و چند ماژول به‌صورت مرحله‌ای پیاده‌سازی شده‌اند؛ بازسازی معماری، تکمیل طراحی، آزمون و پذیرش نهایی همچنان باز است.

## 1. پشته فنی ثبت‌شده در شاخه کاری

- زبان: Kotlin
- رابط: Jetpack Compose و Material 3
- Android Gradle Plugin: 9.5.0
- Gradle Wrapper: 9.6.0
- Kotlin Compose plugin: 2.5.0
- KSP: 2.3.16
- Room: 2.8.5
- AndroidX Lifecycle: 2.11.0
- Compose BOM: 2026.04.01
- JDK: 17
- `minSdk = 23`
- `compileSdk = 37` with `minorApiLevel = 0` (SDK package `platforms;android-37.0`)
- `targetSdk = 36`

افزایش compileSdk به 37 برای سازگاری زمان کامپایل کتابخانه‌های Lifecycle 2.11.0 است؛ targetSdk عمداً 36 باقی می‌ماند تا تغییر رفتار runtime ناشی از هدف‌گیری API جدید، بدون تحلیل و تصمیم مستقل اعمال نشود.

## 2. معماری و وضعیت واقعی پیاده‌سازی

- `TarazaraApplication` نقش composition root برنامه را دارد و `TarazaraAppContainer` وابستگی‌های فعلی را فراهم می‌کند؛ در این مرحله DI دستی است و Hilt نصب نشده است.
- ماژول کالا/خدمات دارای قرارداد Repository، پیاده‌سازی Room-backed، `CatalogViewModel`، `CatalogUiState` مبتنی بر StateFlow و جمع‌آوری Lifecycle-aware در Compose است.
- برای ViewModel کاتالوگ، آزمون واحد Repository state، نتیجه ذخیره و مدیریت خطا اضافه شده است.
- این الگو هنوز به همه ماژول‌ها گسترش نیافته است. ممیزی، دسترسی مستقیم بعضی Composableها به Context/Room/DAO را در صفحات اسناد و انبار ثبت کرده است؛ جداسازی آن‌ها همچنان باز است.
- پایگاه داده Room و مهاجرت‌های موجود حفظ می‌شوند تا پیش از هر تغییر مدل داده، ممیزی و آزمون رگرسیون انجام شود.

## 3. UI و Design System

- توکن‌های رنگ برند و تم روشن/تیره در `TarazaraTheme` متمرکز شده‌اند.
- فونت فارسی اختصاصی هنوز انتخاب و به برنامه اضافه نشده است؛ کد فعلی از `FontFamily.Default` استفاده می‌کند.
- نوار ناوبری فعلی مسیر موقت دسترسی به ماژول‌های موجود است و تأیید نهایی نقشه ناوبری محسوب نمی‌شود.
- تکمیل آیکون‌های یکپارچه، تایپوگرافی فارسی، شناسنامه صفحات، حالت‌های خطا/خالی/بارگذاری، دسترس‌پذیری و آزمون بصری RTL/LTR باز است.
- وجود Compose screen به‌معنی تأیید بصری یا پذیرش محصول نیست.

## 4. Build و CI

**آخرین اجراهای بررسی‌شده:** [52334165192](https://github.com/VaultVeyra/Tarazara-android/actions/runs/52334165192) و [52337036738](https://github.com/VaultVeyra/Tarazara-android/actions/runs/52337036738).  
**نتیجه:** اجرای نخست در `:app:checkDebugAarMetadata` به‌علت نیاز Lifecycle 2.11.0 به compileSdk 37 شکست خورد؛ اجرای دوم هنگام نصب SDK شکست خورد، چون نام بسته `android-37` وجود ندارد و پلتفرم با شناسه `android-37.0` منتشر شده است. در هر دو اجرا تست واحد و Emulator اجرا نشدند.

علت و اصلاح: Lifecycle 2.11.0 به compileSdk 37 نیاز دارد. بسته رسمی SDK برای این سطح `platforms;android-37.0` است، نه `platforms;android-37`. تنظیم دقیق `compileSdk { version = release(37) { minorApiLevel = 0 } }` و شناسه درست بسته در CI اعمال شده‌اند؛ نتیجه اجرای بعدی باید جداگانه بررسی شود.

دستور محلی پس از نصب Android SDK platform 37 و JDK 17:

```bash
./gradlew --no-daemon :app:testDebugUnitTest :app:assembleDebug
```

تست Room روی Emulator در CI جداگانه اجرا می‌شود. هیچ نتیجه موفقی پیش از مشاهده اجرای جدید ثبت نمی‌شود.

## 5. امنیت و انتشار

- مخزن عمومی است؛ تمام Commitها باید بدون Secret، Token، داده واقعی کاربر و فایل Keystore باشند.
- Build فعلی Debug و unsigned است.
- کلید انتشار و GitHub Actions Secrets هنوز برای این شاخه پیکربندی نشده‌اند.
- ساخت APK آزمایشی، نصب و آزمون روی گوشی، صحت مالی و آمادگی انتشار را اثبات نمی‌کند.

## 6. منابع فنی بررسی‌شده

- AndroidX Lifecycle release notes: https://developer.android.com/jetpack/androidx/releases/lifecycle
- Android Gradle Plugin 9.5.0 compatibility: https://developer.android.com/build/releases/agp-9-5-0-release-notes
- Android Gradle Plugin / Gradle compatibility: https://developer.android.com/build/releases/about-agp
- Android app architecture: https://developer.android.com/topic/architecture
