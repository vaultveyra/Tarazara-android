# شواهد Room Schema Snapshot و CI — TARAZARA

**مرجع مادر:** `MASTER_REFERENCE.md` نسخه 2.4.0  
**شاخه:** `rebuild/product-aligned-foundation`  
**Commit بررسی‌شده:** `79389d2d7854562dc4cb8f23547b40b9573a46e6`  
**تاریخ:** 2026-12-29

## نتیجه بررسی Artifactها

دو Artifact مستقل از همان Commit بررسی شدند:

- Push run: [52435234324](https://github.com/VaultVeyra/Tarazara-android/actions/runs/52435234324)
- Pull Request run: [52435236868](https://github.com/VaultVeyra/Tarazara-android/actions/runs/52435236868)

هر دو Artifact شامل فایل واقعی تولیدشده توسط Room در مسیر زیر بودند:

`schemas/com.tarazara.app.data.TarazaraDatabase/9.json`

اعتبارسنجی مستقیم فایل:
- JSON معتبر است.
- Room schema version: **9**
- identityHash: `48619c4c9d0a699a32d00489f5339560`
- تعداد Entityها: **12**
- تعداد setup queryها: **2**
- SHA-256 فایل در هر دو Artifact یکسان است: `0bf2a1fa1d680ef1d801d20dd1358e7d4d6973246ba78513b561b03b643f6179`

این تطابق نشان می‌دهد خروجی Schema در دو اجرای CI یکسان بوده است. این فایل هنوز در این مرحله به‌عنوان فایل tracked در `app/schemas` مخزن ثبت نشده؛ بنابراین مورد «ثبت snapshot در Git» همچنان باز است و نباید تکمیل‌شده علامت بخورد.

## نتیجه آزمون Instrumentation

- Pull Request run `52435236868`: موفق؛ **24 تست**، صفر failure، صفر error، صفر skipped و exit code صفر.
- دو آزمون مهاجرت نسخه ۱→۹ و ۲→۹ در گزارش XML واقعی وجود دارند و موفق شده‌اند.
- Push run `52435234324`: مرحله Unit Tests و Debug APK موفق بود؛ Instrumentation به علت خطای نصب APK روی Emulator متوقف شد:
  `INSTALL_FAILED_VERIFICATION_FAILURE: Integrity verification timed out`
  همراه با `DELETE_FAILED_INTERNAL_ERROR` هنگام uninstall. گزارش XML این اجرا صفر تست را نشان می‌دهد. بنابراین این اجرا شکست assertion برنامه نیست، بلکه شکست زیرساخت نصب/Emulator است.
- اجرای مجدد job ناموفق Push با Attempt 2 درخواست شده است؛ نتیجه آن باید جداگانه بررسی و ثبت شود.

## وضعیت و اقدامات بعدی

- [x] جمع‌آوری JSON واقعی Room از Artifact.
- [x] اعتبارسنجی ساختار، نسخه، identityHash و تعداد Entityها.
- [x] تطبیق SHA-256 Snapshot در دو اجرای CI.
- [x] تأیید 24 تست موفق در اجرای Pull Request.
- [ ] افزودن فایل واقعی `9.json` به مسیر متناظر `app/schemas` در شاخه کاری؛ بدون بازسازی یا دست‌کاری محتوا.
- [ ] بررسی نتیجه Attempt 2 اجرای Push.
- [ ] بررسی اینکه Snapshotهای نسخه‌های قبلی برای ماتریس مهاجرت کامل در دسترس هستند یا باید از تاریخچه واقعی نسخه‌ها استخراج شوند؛ ساخت فایل تاریخی از روی حدس ممنوع است.
- [ ] بازبینی Diff و آزمون روی گوشی واقعی.

این سند فقط شواهد فنی را ثبت می‌کند و به‌تنهایی به معنای پذیرش نهایی محصول یا مجوز Merge کردن PR نیست.
