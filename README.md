# AAICLapp

اپ اندروید AAICL — فضای هوشمند شخصی روی گوشی‌های ARM (`armeabi-v7a` و `arm64-v8a`).

اپ پوسته‌ای سبک (Java خالص، بدون کتابخانهٔ native) دور یک رابط وب حرفه‌ای است؛ مدل از طریق سه سرویس پیکربندی‌شده صدا زده می‌شود و همهٔ گفتگوها، فایل‌ها و فضای کاری هر «کلون» روی حافظهٔ خود دستگاه ذخیره می‌شود.

## معماری

```
رابط وب (assets/web)  ⇄  پل بومی NativeBridge  ⇄  WorkspaceStore (حافظهٔ دستگاه)
        │
        └── Router (ترتیب مدل ۱ ← ۲ ← ۳، cooldown، failover) ──► سه سرویس مدل
```

- **رابط:** RTL فارسی، دارک، چت + ابزارها + فضای کاری + وضعیت مدل + تنظیمات.
- **پل بومی:** `AAICLNative.call(id, method, params)` ناهمگام با `window.__aaiclNativeResolve`.
- **ورک‌اسپیس هر کلون:** `filesDir/clones/files/<uuid>/` و متادیتا/گفتگو در `filesDir/clones/meta/<uuid>.json`.
- **قرارداد ابزار محلی:** مدل برای ساخت/خواندن/نوشتن فایل روی دستگاه بلوک `aaicl-tool` با JSON می‌فرستد؛ اپ آن را اجرا می‌کند و نتیجه را به مدل برمی‌گرداند (چند دور در هر پیام).
- **روتر مدل:** ترتیب ۱ → ۲ → ۳؛ ۴۲۹ سهمیه → کنارگذاری تا ۰۰:۰۰ UTC، ۴۲۹ ظرفیت → ۹۰ ثانیه، ۵xx/شبکه → ۶۰ ثانیه، ۴۰۱ → ۱۰ دقیقه. نشانگر بالای صفحه فقط شمارهٔ مدل فعال را نشان می‌دهد.

## امکانات

چت (سه سطح پاسخ، تفکر مدل، حافظه، کپی/خواندن/ارسال مجدد)، ساخت تصویر، تحلیل تصویر، ترجمه، دانش/RAG، جستجوی وب، ماشین‌حساب دقیق، اجرای برنامه (پایتون/جاوااسکریپت/بش)، نوتبوک Colab، گفتار به متن با میکروفون، خواندن پاسخ با موتور صوتی دستگاه، و مرور/ویرایش فایل‌های فضای کاری.

## ساخت (GitHub Actions)

گردش‌کار `.github/workflows/android.yml` در هر push به `main` اجرا می‌شود:

1. `python3 tools/inject_config.py` — از Secret `MODEL_CONFIG` فایل `assets/web/config.json` را می‌سازد.
2. تست‌های منطق (`node tests/app-logic.test.cjs`) و سیاست مسیر (`PathPolicyTest`).
3. `gradle assembleDebug` با کلید امضای `ANDROID_DEBUG_KEYSTORE`.
4. آپلود artifact با نام `AAICL-debug`.

### قالب Secret `MODEL_CONFIG`

مقدار base64 از این JSON:

```json
{
  "format": "aaiicl-config-1",
  "models": [
    { "label": "1", "origin": "https://<model-1-host>", "path": "/api/v1/<token>/chat", "key": "<api-key-1>" },
    { "label": "2", "origin": "https://<model-2-host>", "path": "/api/v1/<token>/chat", "key": "<api-key-2>" },
    { "label": "3", "origin": "https://<model-3-host>", "path": "/api/v1/<token>/chat", "key": "<api-key-3>" }
  ]
}
```

قالب قدیمی آرایه‌ای `[{"url": "...", "key": "..."}, ...]` هم پذیرفته و به همین شکل تبدیل می‌شود. کلیدها هرگز در مخزن ذخیره نمی‌شوند؛ فقط در APK ساخته‌شده قرار می‌گیرند و از تنظیمات اپ هم قابل تغییرند.

## ساخت محلی

```bash
python3 tools/inject_config.py      # با MODEL_CONFIG در محیط
node tests/app-logic.test.cjs
gradle assembleDebug
```

## محدودیت‌ها

- APK حاوی کلیدهای API است (تصمیم و پذیرش کاربر)؛ مخزن عمومی است و کلیدها در سورس نیستند.
- خواندن پاسخ با موتور TTS دستگاه انجام می‌شود؛ کیفیت فارسی به موتور نصب‌شده روی گوشی بستگی دارد.
- ضبط صدا به WebView دستگاه‌های نسبتاً جدید نیاز دارد؛ در غیر این صورت دکمهٔ میکروفون خطای محترمانه می‌دهد.
- گزارش کامل تصمیم‌ها و شواهد در [`Activity and Checkpoint.md`](./Activity%20and%20Checkpoint.md).
