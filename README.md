# ترازآرا | TARAZARA

نرم‌افزار جامع حسابداری، فاکتور و مدیریت کسب‌وکار برای Android؛ فارسی‌محور، دوزبانه (فارسی و انگلیسی) و Offline-first.

## مرجع حاکم محصول
- **تنها مرجع مادر جاری:** [MASTER_REFERENCE.md](MASTER_REFERENCE.md) — نسخه 2.5.1
- **مخزن رسمی و یگانه:** https://github.com/VaultVeyra/Tarazara-android
- همه اسناد طراحی، معماری، کدنویسی و آزمون تابع سند مادر هستند. اسناد قدیمی یا شاخه‌های قدیمی‌تر مرجع جاری محسوب نمی‌شوند.
- سیاست امنیت و امضای Release در بخش ۴۰ سند مادر ثبت شده است؛ ترازآرا از الگوی Workflow تأییدشده استفاده می‌کند اما کلید امضا و مقادیر Secret مستقل خود را خواهد داشت.

## اسناد کاری
- [ممیزی دامنه و معماری AUDIT-002](docs/engineering/AUDIT-002_DOMAIN_AND_ARCHITECTURE_REVIEW.md)
- [Design System](DESIGN_SYSTEM.md) — پیش‌نویس سیستم طراحی؛ هنوز نیازمند تکمیل و تأیید.
- [اطلس طراحی صفحات](DESIGN_SCREENS.md) — فهرست صفحات و وضعیت تأیید آن‌ها.
- [وضعیت پیاده‌سازی](docs/engineering/IMPLEMENTATION_STATUS.md) — گزارش فنی و وضعیت واقعی ماژول‌ها.
- [REF-08 مدیریت داده‌ها و پشتیبان‌گیری](docs/REF-08_TARAZARA_DATA_MANAGEMENT_v1.1.md) — مرجع تخصصی تابع سند مادر.
- [ممیزی پایه](docs/engineering/AUDIT-001_BASELINE_REBUILD_AUDIT.md)
- [چک‌لیست بازسازی](docs/engineering/REBUILD-001_ACCEPTANCE_CHECKLIST.md)
- [امنیت مخزن](SECURITY.md)
- [تاریخچه تغییرات](CHANGELOG.md)

## وضعیت توسعه
- شاخه کاری بازسازی: `rebuild/product-aligned-foundation`
- وضعیت فعلی: بازسازی کنترل‌شده و آزمون مرحله‌ای؛ هنوز نسخه آماده انتشار یا تأیید نهایی محصول نیست.
- هیچ قابلیت یا صفحه‌ای صرفاً با وجود کد، تکمیل‌شده محسوب نمی‌شود؛ معیارهای پذیرش، CI، آزمون دستگاه و تأییدهای لازم باید ثبت شوند.
