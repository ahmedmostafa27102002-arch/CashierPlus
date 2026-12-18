# Cashier Plus (كاشير بلس)

تطبيق أندرويد مفتوح المصدر لإنشاء الفواتير تلقائياً أو يدوياً مع حساب الضريبة القابلة للتخصيص، وإعادة توزيع الأصناف تلقائياً عند تعديل أو قفل أي صنف.

An open-source Android app for generating and managing receipts with automatic budget distribution, item locking/rebalancing, customizable tax rates, and a local item catalog.

---

## المميزات (Features)
- **التقفيل التلقائي (Auto Bill Generation):** إدخال المبلغ الإجمالي المستهدف والأصناف لتوزيع الكميات والأسعار تلقائياً مع مراعاة الوحدات (`كجم`، `لتر`، `عدد`، `قطعة`).
- **قائمة أصناف تفاعلية (Interactive Item List):** تعديل الكمية/السعر/الوحدة، قفل أو فتح أي صنف، أو حذفه مع إعادة موازنة باقي الفاتورة تلقائياً.
- **ضريبة قابلة للتخصيص (Configurable Tax):** تفعيل/إيقاف الضريبة وتعديل نسبتها (الافتراضي 14%).
- **كتالوج محلي (Local Catalog):** إضافة وتعديل وحذف الأصناف وأسعارها الافتراضية وحفظها على الجهاز.
- **الإدخال اليدوي (Manual Entry):** إضافة أصناف مخصصة مباشرة إلى الفاتورة.
- **النسخ والمشاركة (Copy & Share):** نسخ نص الفاتورة أو مشاركته مباشرة عبر واتساب وتطبيقات المراسلة.
- **دعم الوضع الليلي وتدوير الشاشة:** بفضل `ViewModel` و `ViewBinding` وملفات الألوان المخصصة للوضع الليلي (`values-night`).

---

## البنية التقنية (Tech Stack)
- **Language:** Kotlin
- **UI:** Android XML Layouts + Material 3 + `ViewBinding` (RTL & Dark Mode support)
- **Architecture:** `MainViewModel` + `BillCalculator` (pure Kotlin logic) + `CatalogManager`
- **Testing:** JUnit 4 (`BillCalculatorTest`, `MainViewModelTest`)

---

## التشغيل والبناء (Build & Test)

1. افتح المشروع في **Android Studio**.
2. أو شغّل الأوامر التالية من الطرفية:

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

---

## المطور والتواصل (Author & Contact)
- **الاسم (Name):** Ahmed Mostafa
- **البريد الإلكتروني (Email):** ahmedmostafa27102002@gmail.com
- **الهاتف (Phone):** 01143861773

---

## الرخصة (License)
هذا المشروع مرخص بموجب رخصة **MIT** — راجع ملف [LICENSE](LICENSE) للتفاصيل.
