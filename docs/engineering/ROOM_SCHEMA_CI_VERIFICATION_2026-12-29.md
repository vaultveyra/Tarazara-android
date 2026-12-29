# تکمیل شواهد CI روی HEAD فعلی — TARAZARA

**مرجع:** `MASTER_REFERENCE.md` نسخه 2.5.1  
**شاخه:** `rebuild/product-aligned-foundation`  
**Commit:** `a9968cfa32e25a4394df1160ae82c68cc9726060`  
**تاریخ بررسی:** 2026-12-29

## نتیجه دو اجرای CI مستقل

هر دو اجرا روی همان Commit دقیقاً یکسان تکمیل شدند و نتیجه نهایی `success` دارند:

- Push run [52524774463](https://github.com/VaultVeyra/Tarazara-android/actions/runs/52524774463)
- Pull Request run [52524782949](https://github.com/VaultVeyra/Tarazara-android/actions/runs/52524782949)

در هر دو اجرا، مراحل اعتبارسنجی Gradle Wrapper، راه‌اندازی JDK 17 و Android SDK، ساخت Debug و Unit Tests، و اجرای Room DAO tests روی Android Emulator موفق شدند. بارگذاری Artifactهای Diagnostics و Debug APK نیز موفق بود.

## بررسی گزارش XML

گزارش XML واقعی هر دو Artifact تشخیصی به‌صورت مستقل بررسی شد:

| اجرا | تست‌ها | Failure | Error | Skipped |
|---|---:|---:|---:|---:|
| Push 52524774463 | 24 | 0 | 0 | 0 |
| Pull Request 52524782949 | 24 | 0 | 0 | 0 |

در هر دو گزارش، این دو آزمون مهاجرت حضور دارند و موفق شده‌اند:

- `migrationFromVersion1PreservesCatalogAndCreatesAllVersion9Tables`
- `migrationFromVersion2PreservesCatalogAndCreatesInventoryLedger`

فایل `test-result-exit-code.txt` در هر دو Artifact مقدار صفر دارد.

## تطبیق Room Schema نسخه 9

فایل واقعی تولیدشده توسط Room در هر دو Artifact بررسی شد:

- مسیر Artifact: `schemas/com.tarazara.app.data.TarazaraDatabase/9.json`
- اندازه: **41,848 bytes**
- نسخه: **9**
- identityHash: `48619c4c9d0a699a32d00489f5339560`
- تعداد Entityها: **12**
- SHA-256 در هر دو Artifact: `0bf2a1fa1d680ef1d801d20dd1358e7d4d6973246ba78513b561b03b643f6179`

یکسان بودن SHA-256 نشان می‌دهد محتوای فایل در دو اجرای مستقل byte-identical است.

## Artifact IDs

- Push diagnostics: `18146833376`
- Push Debug APK: `18147746783`
- Pull Request diagnostics: `18148880975`
- Pull Request Debug APK: `18148453089`

## تطبیق با کد فعلی و وضعیت باقی‌مانده

Commit تولیدکننده Artifact یعنی `a9968cfa32e25a4394df1160ae82c68cc9726060` با HEAD مستنداتی فعلی `0192d4700df3ad41485969ec6508b05f3cda96d7` از نظر تمام فایل‌های زیرشاخه `app/src/` و فایل `app/build.gradle.kts` تطبیق داده شد: هر ۵۹ فایل دقیقاً blob SHA یکسان دارند. بنابراین Schema تولیدشده با کد برنامه در HEAD مستنداتی فعلی هم‌خوان است.

بااین‌حال فایل Schema هنوز در Git ثبت نشده است. در زمان بررسی، پوشه `app/schemas` فقط `.gitkeep` دارد. انتقال فایل واقعی به Git همچنان باز است و نباید با ساخت دستی یا حدس جایگزین شود. اجرای CI مستنداتی با Run `52540867915` روی Commit `0192d470` در نهایت `cancelled` شد: Unit Tests و ساخت Debug APK موفق بودند، اما اجرای Room DAO tests روی Emulator لغو شد. این Run روی HEAD مستنداتی فعلی `4c757efc` نبود و موفقیت کامل برای آن ادعا نمی‌شود؛ برای HEAD جدید هنوز CI کامل تأیید نشده است.

همچنین موفقیت Emulator CI جایگزین آزمون روی گوشی واقعی یا بازبینی کامل Diff نیست. PR شماره 4 باید Draft و ادغام‌نشده باقی بماند تا بررسی‌ها و پذیرش مالک محصول تکمیل شوند.

## اصلاح سابقه اجرای قدیمی

Attempt 2 اجرای Push قدیمی `52435234324` در ادامه cancelled شد و تست Instrumentation در آن Attempt اجرا نشد. بنابراین نباید آن را اجرای موفق 24 تست گزارش کرد. دو اجرای موفق بالا مربوط به Commit جدید `a9968cfa` هستند و شواهد مستقل و تازه محسوب می‌شوند.
