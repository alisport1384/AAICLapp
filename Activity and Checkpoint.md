# Activity and Checkpoint — ساخت اپ AAICL برای Android (ARM)

> این فایل گزارش کامل فعالیت‌ها، شواهد، تصمیم‌ها، دلیل رد یا تأیید هر فرضیه و چک‌پوینت‌ها است. هیچ مقدار محرمانه‌ای (کلید API، رمز پنل، توکن گیت‌هاب، مسیر کامل محرمانه) در این فایل ثبت نمی‌شود.

## ۰) درخواست کاربر (چک‌پوینت کامل درخواست)

1. اپ اندروید بسازد که روی `armeabi-v7a` و `arm64-v8a` اجرا شود و مدل را «ران» کند.
2. رابط کاربری حرفه‌ای، بدون توضیحات مسخره و اضافه.
3. اپ توانایی کلون‌کردن داشته باشد: وقتی مدل می‌خواهد کلون بسازد، اپ روی هارد آن کلون را ذخیره کند و هر کلون «ورک‌اسپیس» مخصوص خود داشته باشد؛ هر اطلاعاتی که مدل برای فراخوانی لازم دارد باید از طریق اپ روی حافظه دستگاه ذخیره/خوانده شود. خلاصه: «ورک‌اسپیس ذخیره از طریق اپ فراهم بشه».
4. ساخت و تغییرات فقط در مخزن `alisport1384/AAICLapp` (بدون حق تغییر در `alisport1384/AAICL`).
5. اپ باید در GitHub Actions بیلد شود؛ نسخه قبلی تأیید نمی‌شود و از صفر ساخته شود.
6. اپ سه مدل (سه سرویس کلون‌شده از یک مدل) دارد: ترتیب ۱ → ۲ → ۳. تا وقتی مدل ۱ آنلاین/محدودنشده است، ۲ و ۳ استفاده نشوند؛ با محدودشدن ۱، مدل ۲ جایگزین شود؛ با محدودشدن ۲، مدل ۳.
7. اپ هرگز به کاربر نمی‌گوید از مدل‌های مختلف استفاده می‌کند؛ فقط یک نشانگر موقت «وضعیت مدل» در بالای صفحه، شماره مدل فعال (۱/۲/۳) را نشان می‌دهد.
8. تمام امکانات مدل‌ها در اپ بیاید (مدل‌ها کپی هم‌اند، پس امکانات مشترک است).
9. اپ مثل یک اپ هوش مصنوعی حرفه‌ای دیده شود.
10. قاعده فرایند: «اول کاملاً جستجوی وب، بعد سعی در رد کردن با مثال نقض؛ اگر رد نشد تحلیل و انجام؛ اگر رد شد دوباره جستجو». هر فعالیت و علت تایید/رد در همین فایل نوشته شود. فایل اگر وجود داشت اول خوانده و سپس تکمیل شود.
11. کاربر صریحاً اعلام کرد توکن/کلیدها با آگاهی خودش فرستاده شده و دستیار حق دخالت یا هشدار درباره باطل‌کردن آن‌ها را ندارد. (این دستور رعایت شد؛ هیچ هشدار یا درخواست باطل‌سازی در این گزارش ثبت نمی‌شود.)

## ۱) وضعیت فایل گزارش
- پیش از شروع، workspace بررسی شد؛ فایل `Activity and Checkpoint.md` در `/home/user` وجود نداشت، پس این فایل از نو ساخته شد.
- فایل گزارش قدیمی داخل مخزن `AAICLapp` روی شاخه `main` (نسخه ۴۴cb47d) خوانده شد و نسخهٔ شاخه `agent/workspace-bridge` هم برای تاریخچه بررسی شد؛ طبق درخواست، نسخه قبلی اپ تأیید نمی‌شود و از نو ساخته می‌شود، اما درس‌های آن (پل فایل، مسئله امضا، رفتار APIها) در طراحی لحاظ شد.

## ۲) خواندن مخزن مرجع `AAICL` (فقط خواندنی — بدون هیچ تغییر)

- مخزن کلون و خط‌به‌خط بررسی شد: `flash-agent/src/index.ts` (۱۳۹۸ خط)، `panel.ts` (۱۲۵۲)، `security.ts` (۱۷۵)، `colab.ts` (۱۹۸)، `config.ts`، `wrangler.jsonc`، `docs/cloudflare-flash-agent-guide.md`، `README.md`، `Activity and Checkpoint.md`، `.github/workflows/exec-code.yml`.
- معماری واقعی سرویس: Cloudflare Worker روی Workers AI با مدل چت `@cf/zai-org/glm-4.7-flash`، امبدینگ `@cf/baai/bge-m3` + Vectorize (`flash-docs`)، بینایی `@cf/moondream/moondream3.1-9B-A2B`، تصویر `@cf/black-forest-labs/flux-1-schnell`، گفتار `@cf/openai/whisper-large-v3-turbo`، جستجو (EdgeSearch → Tavily)، اجرای برنامه در sandbox گیت‌هاب، KV برای نوت‌بوک Colab.
- **نکته کلیدی معماری:** مدل روی سرور (Cloudflare) اجرا می‌شود، نه روی گوشی. «ران‌کردن مدل روی ARM» در این معماری یعنی اپ اندروید (کد Java/DEX، بدون کتابخانه native) روی هر دو ABI `armeabi-v7a` و `arm64-v8a` اجرا شود و مدل را از طریق API صدا بزند و نتیجه را روی دستگاه مدیریت کند. این تفسیر با سابقه گزارش قبلی مخزن اپ (که کاربر تأیید کرده بود «محل اجرای مدل: ابری Cloudflare») هم‌خوان است.
- احراز هویت واقعی Worker: تابع `hasApiKey` هدر `X-API-Key` یا `Authorization: Bearer` را با `APP_API_KEY` / `PRIMARY` / `SECONDARY` مقایسه می‌کند؛ مسیر چت طولانی `API_PATH` در `src/config.ts` تعریف شده و **فقط** روی همان مسیر `hasValidApiKey` اعمال می‌شود؛ سایر مسیرها (`/ingest`، `/translate`، `/analyze-image`، `/generate-image`، `/transcribe`، `/connection-status`، `/debug-*`) با `authorized = panelSession || apiKeyAuthorized` محافظت می‌شوند، یعنی **کلید API روی همه آن‌ها هم معتبر است** و `/analyze-image` و `/generate-image` هم اگر کلید معتبر ببینند از قید `Origin` معاف‌اند.
- حلقهٔ ایجنت سمت سرور اجرا می‌شود و ابزارهای `rag_search`, `web_search`, `run_code`, `run_program`, `translate`, `create_colab_notebook` (فقط در حالت obedient و فقط اگر پیام صریحاً Colab بخواهد) را صدا می‌زند. `history` فقط نقش‌های `user` و `assistant` را می‌پذیرد (سقف ۱۶ پیام، هرکدام ۲۰۰۰ نویسه). خروجی `/chat` و `API_PATH`: `{answer, tools, mode, thinking, codes, notebooks}` و در صورت تشخیص درخواست تصویر: `{answer, image, tools:["generate_image"], ...}`.
- نتیجه‌گیری مهم: سرور ابزار محلی «فایل روی دستگاه» ندارد. برای «کلون‌کردن و ذخیره روی هارد توسط مدل» باید یک «قرارداد ابزار محلی» بین مدل و اپ طراحی شود که بدون تغییر در Workerهای موجود کار کند.

## ۳) جستجوی وب انجام‌شده (قاعده اجباری قبل از هر تصمیم)

جستجوها و نتایج کلیدی:
1. **Workers AI errors** — [مستندات رسمی Cloudflare](https://developers.cloudflare.com/workers-ai/platform/errors/): `3036` + HTTP 429 = «سهمیه روزانه ۱۰,۰۰۰ نورون تمام شد»، `3040` + 429 = «کمبود ظرفیت موقت»، `invalid model` = 404/3042، `Account limited` 429. یک گزارش مستقل (Issue #326) نشان می‌دهد کد `4006` + 429 هم در عمل برای پایان سهمیه دیده می‌شود. → **تصمیم:** تشخیص «محدودیت» در اپ بر اساس HTTP 429 (هر کد بدنه) + وجود خطای upsteam + پیام‌های حاوی quota/neuron/limited، و برای «کمبود ظرفیت موقت ۳۰۴۰» رفتار متفاوت (cooldown کوتاه) در نظر گرفته شود.
2. **rejectIfBusy / capacity** — [مستندات](https://developers.cloudflare.com/workers-ai/features/reject-if-busy/): 429/3040 سیگنال ظرفیت است نه سهمیه؛ retry کورکورانه توصیه نمی‌شود. → **تصمیم:** برای خطاهای ۵xx/شبکه/ظرفیت، ابتدا مدل بعدی امتحان شود و مدل معیوب cooldown کوتاه (۶۰ ثانیه) بگیرد؛ برای ۴۲۹ سهمیه‌ای، cooldown تا ریست نیمه‌شب UTC (۰۰:۰۰ UTC) با حاشیه امن.
3. **Cloudflare error 1010** (از تاریخچه مخزن) — درخواست بدون User-Agent معتبر با ۴۰۳/۱۰۱۰ رد می‌شود. → **تصمیم:** اپ همیشه `User-Agent: AAICLapp/x.y` بفرستد (در WebView عملاً UA مرورگر ارسال می‌شود، که همان هم قابل قبول است؛ در هر صورت در تست‌ها تأیید شد).
4. **GitHub Actions secrets API** — [مستندات رمزنگاری secrets](https://github.com/github/docs/blob/main/content/rest/guides/encrypting-secrets-for-the-rest-api.md) و [PUT secret](https://skmtc.dev/github/apis/rest/revisions/f47d4224828f/docs/repos/:owner/:repo/actions/secrets/:secret_name/put): مقدار secret باید با libsodium SealedBox و کلید عمومی مخزن رمز شود. → **تصمیم:** پیکربندی سه مدل در Secret مخزن `MODEL_CONFIG` (base64) قرار می‌گیرد و workflow هنگام بیلد آن را به `assets/config.json` تزریق می‌کند؛ هیچ کلیدی در سورس عمومی نوشته نمی‌شود.
5. **Android WebView و `speechSynthesis`** — چند گزارش مستقل （[Issue #1625](https://github.com/paulgsc/some-ui/issues/1625)، [Issue #4066](https://github.com/Mikecranesync/MIRA/issues/4066)، [PR #1725](https://github.com/shiaho777/web-to-app/pull/1725)） نشان می‌دهد System WebView اندروید پیاده‌سازی قابل‌استفاده‌ای از Web Speech Synthesis ندارد (`undefined` یا stub بدون voice). → **فرضیه «TTS با speechSynthesis در WebView کار می‌کند» با مثال نقض رد شد.** → **تصمیم:** خواندن پاسخ با **TextToSpeech بومی اندروید** از طریق پل JS انجام شود؛ و طبق [مستندات TextToSpeech](https://developer.android.com/reference/android/speech/tts/TextToSpeech) و [رفتار Android 11](https://developer.android.com/about/versions/11/behavior-changes-11)، عنصر `<queries>` با اکشن `android.intent.action.TTS_SERVICE` در Manifest لازم است.
6. **WebView و میکروفون/`getUserMedia`** — [مستندات Compose+WebView](https://developer.android.com/develop/ui/compose/migrate/interoperability-apis/wrap-webview-in-compose) و گزارش‌های NativePHP: بدون `WebChromeClient.onPermissionRequest` و بدون مجوز runtime `RECORD_AUDIO` و بدون `setMediaPlaybackRequiresUserGesture(false)` ضبط صدا رد می‌شود؛ همچنین `MODIFY_AUDIO_SETTINGS` برای مسیریابی صدا لازم دیده شده. → **تصمیم:** هر چهار مورد در اپ اعمال شود؛ در صورت پشتیبانی‌نشدن دستگاه، دکمه ضبط به‌جای خطا مخفی/غیرفعال می‌شود.
7. **بارگذاری امن asset در WebView** — [توصیه OWASP MASTG-BEST-0011](https://mas.owasp.org/MASTG/best-practices/MASTG-BEST-0011/) و الگوی [WebViewAssetLoader](https://stackoverflow.com/questions/71595660/android-webview-file-urls-with-samesite-cookies): محتوای محلی باید با `https://` بارگذاری شود نه `file://`، و `setAllowFileAccess(false)` بماند. → **تصمیم:** اپ asset‌ها را روی origin `https://appassets.androidplatform.net/` با `shouldInterceptRequest` خودمان سرو می‌کند (بدون وابستگی androidx)؛ مزیت: `Origin` معتبر HTTPS برای CORS سرویس‌ها.
8. **ذخیره‌سازی اپ** — [App-specific storage](https://developer.android.com/training/data-storage/app-specific): پوشه `filesDir` ماندگار است تا حذف اپ. → **تصمیم:** ورک‌اسپیس هر کلون در `filesDir/workspaces/<uuid>/` و تاریخچهٔ گفتگو در `filesDir/conversations/<uuid>.json`؛ پشتیبان‌گیری خروجی/ورودی JSON در تنظیمات.
9. **GitHub Actions برای Android** — [مستندات ساخت Java با Gradle](https://docs.github.com/actions/guides/building-and-testing-java-with-gradle): الگوی setup-java + setup-gradle + assembleDebug تأیید شد. (ادامه جزئیات بیلد در بخش ۹.)

## ۴) بررسی زندهٔ سه سرویس (شواهد واقعی، بدون حدس)

سه آدرس داده‌شده به ترتیب ۱، ۲، ۳ آزمایش شدند (رمز پنل از فایل ارسالی و کلیدهای API از تب API خود پنل هر سرویس خوانده شد؛ مقادیر در گزارش ثبت نمی‌شوند):
- `GET /panel` هر سه: ۴۰۱ + فرم ورود (یعنی محافظت نشست فعال است)؛ `POST /panel/login` با رمز داده‌شده هر سه: ۲۰۰ + نشست امضاشده.
- با نشست پنل، HTML سه پنل گرفته شد: هر سه هم‌کد (اندازه ~۵۶KB)، ۷ تب (چت، ساخت تصویر، اسناد، ترجمه، جستجوی وکتوری، API، وضعیت اتصال)، **بدون** تب «ساخت ویدیو» (هم‌راستا با حذف ویدیو در commit `8e94e80` مخزن AAICL).
- کلیدهای API هر سه از متغیر `__API_INFO_JSON__` همان HTML خوانده شد: هر سه یک مسیر چت طولانی مشترک دارند؛ سرویس ۱ فقط یک کلید (`APP_API_KEY`) و سرویس ۲ و ۳ هر سه کلید را معرفی می‌کنند. کلید یکسان بین هر سه تکرار شده است.
- **CORS واقعی با Origin شبیه WebView اپ** (`Origin: https://appassets.androidplatform.net`) روی هر سه: `OPTIONS` → ۲۰۰ با `Access-Control-Allow-Origin` برابر همان Origin، `Allow-Headers: Content-Type, Authorization, X-API-Key, ...`، `Allow-Methods: GET, POST, OPTIONS`. → **تأیید شد که WebView اپ می‌تواند مستقیم و بدون پروکسی با هر سه سرویس کار کند.**
- تست عملی هر endpoint با کلید API روی **هر سه سرویس**:
  - `POST API_PATH /chat` (حالت normal، حالت obedient با history) → ۲۰۰ با `answer` و `thinking`.
  - `POST /translate` → ۲۰۰ (`Hello World`).
  - `GET /connection-status` → ۲۰۰ برای هر سه (چک‌های worker/ai_chat/ai_embedding/vectorize/edgesearch/tavily/github).
  - `POST /generate-image` → ۲۰۰ با تصویر base64 (JPEG) — این بار روی **هر سه** سرویس (برخلاف گزارش قبلی که ۵۰۲ بود).
  - `POST /analyze-image` با PNG واقعی ۶۴×۶۴ → ۲۰۰ + متن پاسخ (مدل بینایی Warbled/ناقص پاسخ داد ولی endpoint و مسیر سالم است).
  - `POST /ingest` → ۲۰۰ `{ok:true, inserted:1}`؛ `POST /debug-rag` → ۲۰۰ (سرویس ۱ و ۲ هیت برگرداندند؛ سرویس ۳ برای همان سند هیت نداد — نشان می‌دهد ایندکس Vectorize سرویس ۳ وضعیت متفاوتی دارد).
  - `POST /debug-search` → ۲۰۰ `{source:"edgesearch", results:[...]}` روی هر سه.
  - `POST /debug-code` → ۲۰۰ `{result:"9.722"}` روی هر سه.
  - `POST /debug-exec` → ۲۰۰ `{out:"stdout:\n42..."}` روی هر سه (اجرای واقعی در sandbox گیت‌هاب).
  - `POST /transcribe` با WAV تست → ۴۲۲ «گفتاری تشخیص داده نشد» (زیرساخت و احراز هویت سالم؛ چون فایل تست فقط سینوس ۴۴۰Hz بود، متن نداشت — رفتار درست).
- **نتیجه:** هر سه سرویس از نظر قرارداد API هم‌سان و زنده‌اند و همه امکانات از بیرون با کلید API قابل فراخوانی است؛ پس همه امکانات در اپ قابل پیاده‌سازی است و برای «ران‌کردن مدل» به هیچ تغییر سمت سرور نیاز نیست. هیچ Write روی سرویس‌ها انجام نشد (به‌جز یک سند تست موقت در RAG در هر سه سرویس که برای تست ingest/rag لازم بود).

## ۵) بررسی مخزن مقصد `AAICLapp` و وضعیت بیلدهای قبلی

- مخزن با توکن ارسالی کلون و با API گیت‌هاب بررسی شد: عمومی، شاخه پیش‌فرض `main`، دسترسی `admin/push` فعال، scopes توکن شامل `repo`, `workflow`, `write:packages` → **امکان push, تغییر workflow و ثبت Secrets وجود دارد.**
- محتوای فعلی `main`: اپ مقدماتی تک‌فایلی Java (WebView نبود؛ ویوهای بومی LinearLayout)، `config.json` تزریقی از Secret، بدون پل فایل، بدون آیکون، بدون امکانات واقعی مدل‌ها. شاخه `agent/workspace-bridge` یک نسخهٔ نیمه‌کاره با پچ پایتونی Worker (که Worker را تغییر می‌داد) دارد که طبق درخواست شما تأیید نمی‌شود و **آن مسیر (تغییر Worker) کنار گذاشته شد** چون API فعلی بدون تغییر Worker جواب می‌دهد.
- Secrets موجود مخزن (فقط نام‌ها خوانده شد): `ANDROID_DEBUG_KEYSTORE`, `MODEL_CONFIG`. اجرای آخرین workflow (`50457136015`) موفق بود و APK با امضای کلید debug ذخیره‌شده در `ANDROID_DEBUG_KEYSTORE` ساخته شد (تطابق گواهی در گزارش قبلی ثبت شده و در این کار هم همان کلید استفاده می‌شود تا نسخه جدید روی نصب قبلی قابل ارتقا باشد).
- **تصمیم بیلد:** نسخه جدید از پایه روی `main` با WebView + پل بومی + رابط وب حرفه‌ای ساخته می‌شود؛ `MODEL_CONFIG` با قالب جدید سه‌مدلی به‌روزرسانی می‌شود؛ از همان Secret کلید امضا استفاده می‌شود.

## ۶) فرضیه‌های رد یا تأییدشده (با مثال نقض)

| فرضیه | مثال نقض / سنجش | نتیجه |
|---|---|---|
| «برای کلون‌کردن با مدل باید Worker را تغییر داد» | API فعلی `/chat` و `API_PATH` هر سه سرویس با `history` و `mode` کار می‌کنند و خروجی آزاد مدل برمی‌گردد؛ با یک قرارداد متنی `aaiicl-tool` می‌توان درخواست ابزار را از مدل گرفت. **تست زنده:** مدل درخواست `ws_write` را دقیق و با JSON معتبر برگرداند. | **رد شد**؛ Worker تغییر نمی‌کند (و طبق دستور، AAICL هم اصلاً تغییر نمی‌کند). |
| «مدل را می‌توان روی پردازنده ARM گوشی اجرا کرد» | مدل GLM-4.7-Flash ده‌ها میلیارد پارامتر است؛ Cloudflare فقط inference ابری می‌دهد و کاتالوگ آن اجازهٔ آپلود GGUF/مدل دلخواه را نمی‌دهد (مستندات مخزن AAICL بخش ۹). | **رد شد**؛ اپ روی ARM اجرا می‌شود و مدل ابری صدا زده می‌شود. |
| «TTS با speechSynthesis داخل WebView کافی است» | شواهد وب (بخش ۳ بند ۵): در System WebView وجود ندارد. | **رد شد**؛ TextToSpeech بومی. |
| «مدل ۱ تا ابد پایدار است پس failover لازم نیست» | گزارش قبلی و تست‌های زنده نشان می‌دهد سرویس‌ها به‌طور موقت ۵۰۲/محدودیت می‌دهند و کد `30second` ظرفیت هم وجود دارد؛ هر مدل سهمیه نورون روزانه جدا دارد. | **تأیید failover** با طبقه‌بندی خطا و cooldown. |
| «ارسال کورکورانهٔ مجدد در timeout امن است» | پاسخی نیامده، اما عملیات سمت سرور ممکن است اجرا شده باشد (مثلاً ingest یا ساخت نوتبوک)؛ تکرار کورکورانه می‌تواند دوباره‌کاری کند. | **رد شد**؛ در timeout برای عملیات دارای اثر جانبی، تکرار خودکار انجام نمی‌شود؛ برای چت (بی‌اثر) failover مجاز است. |
| «یک کلید مشترک برای هر سه سرویس کافی است» | کلید APP_API_KEY در هر سه یکسان است ولی هر سرویس می‌تواند کلیدهای اختصاصی داشته باشد؛ تست زنده نشان داد همان کلید روی هر سه کار می‌کند اما در پیکربندی، کلید هر مدل جدا نگه داشته می‌شود تا چرخش کلید یک سرویس، بقیه را نشکند. | **تأیید پیکربندی جداگانه** (مقدار اولیه از تب API هر سرویس). |
| «قرارداد ابزار محلی مدل را گیج می‌کند» | تست زنده: در حالت normal مدل ابتدا `run_program` سمت سرور را صدا زد ولی در نهایت بلوک `aaiicl-tool` را هم تولید کرد؛ در حالت obedient دقیقاً `ws_write` با JSON سالم تولید شد. | **تأیید با محدودیت**: قرارداد باید در هر نوبت به‌عنوان مقدمه تزریق شود و اپ چند دور ابزار را مدیریت کند؛ اجرای ابزار سمت سرور در فاصلهٔ حلقه ممکن است رخ دهد (هزینهٔ نورون) که با پرامپت «برای فایل‌ها فقط از بلوک ابزار استفاده کن» کاهش می‌یابد. |

## ۷) طراحی نهایی اپ (تصمیم‌های معماری)

- **پوسته:** WebView با رابط تک‌صفحه‌ای فارسی/RTL و طراحی دارک حرفه‌ای (سایدبار در تبلت/دسکتاپ، ناوبری پایین و شیت در موبایل)، بارگذاری asset از `https://appassets.androidplatform.net/`.
- **لایهٔ بومی (Java خالص، بدون کتابخانه native → سازگار با `armeabi-v7a` و `arm64-v8a`):**
  - `MainActivity`: WebView، سرو asset، مجوزها، انتخاب فایل، TTS، دکمه بازگشت، ثبت پل.
  - `NativeBridge`: `AAICLNative.call(id, method, params)` ناهمگام با پاسخ از طریق `window.__aaiclNativeResolve(id, payload)`؛ فقط برای صفحهٔ خودمان.
  - `WorkspaceStore`: ساخت/حذف/تغییرنام کلون، خواندن/نوشتن/الحاق/جابه‌جایی/حذف/جستجوی فایل، ذخیره/خواندن گفتگو، خروجی و ورودی پشتیبان، ذخیرهٔ باینری (تصویر).
  - `PathPolicy`: فقط مسیر نسبی داخل همان کلون؛ رد `..`، مسیر مطلق، کاراکترهای کنترلی، نام‌های رزرو؛ سقف اندازه فایل؛ هیچ خروجی از پوشهٔ کلون.
- **روتر مدل:** آرایهٔ سه مدل از `assets/config.json`؛ `active` و `cooldown` در حافظه؛ اجرای ترتیب ۱→۲→۳؛ طبقه‌بندی خطا: سهمیه (۴۲۹/سهمیه‌ای → cooldown تا ۰۰:۰۰ UTC)، ظرفیت موقت (۴۲۹ با پیام capacity/۳۰۴۰ → ۶۰ ثانیه)، ۵xx/شبکه → ۶۰ ثانیه، ۴۰۱ → مدل معیوب علامت‌گذاری و عبور. نمایش فقط به‌صورت قرص کوچک «وضعیت مدل ۱|۲|۳» بالای صفحه.
- **قرارداد ابزار محلی مدل:** بلوک ````
aaiicl-tool` (JSON)؛ ابزارها: `ws_new_clone`, `ws_list`, `ws_read`, `ws_write`, `ws_append`, `ws_mkdir`, `ws_delete`, `ws_move`, `ws_search`؛ حداکثر ۶ دور در هر پیام؛ نتیجهٔ هر ابزار به‌صورت بلوک `aaiicl-result` به مدل برمی‌گردد؛ بلوک‌ها در UI به‌صورت chip ابزار نمایش داده می‌شوند و متن قابل‌نمایش نهایی تمیز می‌ماند.
- **امکانات (همه به‌صورت ابزار داخل اپ):** چت (۳ سطح پاسخ، تفکر مدل، حافظه، پیام‌ها: کپی/ویرایش/ارسال مجدد/حذف)، پیوست تصویر و تحلیل آن، ساخت تصویر (با ذخیره در ورک‌اسپیس)، ترجمه، جستجوی وب، دانش/RAG (ذخیره سند + جستجو با امتیاز)، ماشین‌حساب دقیق، اجرای برنامه (پایتون/JS/بش در sandbox)، گفتار→متن (ضبط میکروفون + `/transcribe`)، خواندن پاسخ با TTS بومی و انتخاب صدا، نوتبوک Colab (حالت مطیع)، وضعیت اتصال سرویس، ورک‌اسپیس (مرور/ویرایش/ساخت/حذف فایل، خروجی و پشتیبان‌گیری).
- **پیکربندی:** `tools/inject_config.py` در CI از Secret `MODEL_CONFIG` (base64 JSON) فایل `assets/config.json` را می‌سازد؛ اپ در نبود آن صفحهٔ «پیکربندی» با ورود دستی نشانی/کلید در SharedPreferences دارد (برای چرخش کلید بدون بیلد مجدد).
- **تست‌ها:** تست‌های Node برای قرارداد ابزار، پارس پاسخ مدل، طبقه‌بندی خطا و روتر؛ تست Java برای `PathPolicy`؛ اجرای typecheck-like (strict) در CI؛ بیلد APK debug در Actions و آپلود artifact.

## ۸) چک‌پوینت‌های اجرا
- ✔ تحقیق و بررسی کامل (این سند تا اینجا).
- ⏳ ساخت پروژه از پایه در `AAICLapp` و ثبت پیکربندی در Secret.
- ⏳ بیلد در Actions و دریافت APK و بررسی ساختاری.
- ⏳ تست‌های نهایی و جمع‌بندی.


## ۹) چک‌پوینت ساخت اپ (نسخه ۲٫۰ از صفر)

### ۹٫۱ تصمیم‌های پیاده‌سازی
- **پوسته:** WebView + رابط وب فارسی RTL؛ asset‌ها از origin امن `https://appassets.androidplatform.net/` با `shouldInterceptRequest` خودمان سرو می‌شوند (بدون وابستگی androidx؛ `setAllowFileAccess(false)`).
- **لایهٔ بومی (Java خالص، بدون کتابخانه native → روی هر دو ABI `armeabi-v7a`/`arm64-v8a` اجرا می‌شود):** `MainActivity`، `NativeBridge`، `WorkspaceStore`، `PathPolicy`.
- **ورک‌اسپیس کلون:** `filesDir/clones/files/<uuid>/` + `filesDir/clones/meta/<uuid>.json` با `AtomicFile`؛ سقف ۲ مگابایت/فایل، ۴۰۰ فایل و ۲۴ مگابایت/فضا؛ خروجی/ورودی پشتیبان JSON.
- **امنیت مسیر:** `PathPolicy` (تست‌شده) — رد `..`، مسیر مطلق، درایو ویندوز، کاراکتر کنترلی، نام‌های رزرو، فایل‌های نقطه‌دار، عمق/طول بیش از حد؛ `resolve()` با `getCanonicalFile` تایید containment.
- **قرارداد ابزار محلی:** بلوک `aaiicl-tool` (پذیرش هر دو نگارش `aaicl-tool` و `aaiicl-tool`) با ابزارهای `ws_new_clone/ws_list/ws_read/ws_write/ws_append/ws_mkdir/ws_delete/ws_move/ws_search`؛ هر دور یک ابزار، حداکثر ۶ دور، نتیجه به‌صورت `aaiicl-result` برمی‌گردد.
- **روتر مدل:** ترتیب ۱→۲→۳؛ تشخیص سهمیه (۴۲۹/۳۰۳۶/۴۰۰۶ → تا ۰۰:۰۰ UTC)، ظرفیت (۴۲۹/۳۰۴۰ → ۹۰ ثانیه)، ۵xx/شبکه (۶۰ ثانیه)، ۴۰۱/۴۰۳ (۱۰ دقیقه)، ۴۰۰ بدون cooldown؛ نشانگر بالای صفحه فقط «وضعیت مدل: ۱|۲|۳».
- **امکانات اپ:** چت (سه سطح، تفکر، حافظه)، ساخت تصویر، تحلیل تصویر، ترجمه، دانش/RAG، جستجوی وب، ماشین‌حساب، اجرای برنامه، نوتبوک Colab، ضبط صدا→متن، خواندن با TTS بومی، مرور/ویرایش فایل‌ها، وضعیت سرویس، پشتیبان‌گیری.
- **TTS:** موتور `TextToSpeech` اندروید با `<queries>` اکشن `TTS_SERVICE`؛ فهرست صداها با reflection خوانده می‌شود (کلاس تودرتوی `TextToSpeech.Voice` در android.jar اندروید ۳۵ وجود ندارد — متن بیلد اول به همین دلیل شکست خورد).
- **میکروفون:** مجوز `RECORD_AUDIO` + `MODIFY_AUDIO_SETTINGS` + `onPermissionRequest` + `setMediaPlaybackRequiresUserGesture(false)`.

### ۹٫۲ تست‌ها و شواهد
- `tests/app-logic.test.cjs`: ۲۴ بررسی (پارس بلوک ابزار، طبقه‌بندی خطا، مارک‌داون امن، نرمال‌سازی پیکربندی، گارد تصویر، عدم اجرای نتیجهٔ echo‌شده) — همه موفق.
- `test/java/com/aaicl/app/PathPolicyTest.java`: ۲۵ بررسی — همه موفق (`javac`+`java` محلی).
- شبیه‌سازی DOM با jsdom: ۲۶ بررسی UI (بوت، ساخت فضا، همه تب‌ها، همه پنل‌های ابزار، فهرست فایل، تنظیمات) — بدون خطا.
- تست سرتاسری با سرویس واقعی (jsdom + `Router` + پل شبیه‌سازی‌شده): مدل واقعاً `ws_write` و `ws_list` خواست؛ اپ نوشت و برگرداند؛ پاسخ نهایی فارسی درست تولید شد.
- تست failover واقعی: مدل ۱ با کلید نامعتبر (۴۰۱) → مدل ۲ با میزبان ناموجود → مدل ۳ آنلاین؛ پاسخ رسید، نشانگر به «۳» تغییر کرد، cooldownها ثبت شدند.
- کامپایل کامل Java با `android.jar` پلتفرم ۳۵ محلی: ۱۰ کلاس، بدون خطا.

### ۹٫۳ باگ‌های واقعی که در تست پیدا و رفع شدند
1. **برچسب بلوک ابزار:** مدل `aaicl-tool` می‌نویسد نه `aaiicl-tool`؛ در نسخه اول فقط fallback آزاد آن را می‌گرفت. اکنون هر دو نگارش با regex پذیرفته می‌شود.
2. **`TextToSpeech.Voice` در android.jar ۳۵ موجود نیست** → بیلد اول شکست خورد؛ فهرست صداها با reflection بازنویسی شد.
3. **`JSONException`های گرفته‌نشده** در `MainActivity`/`NativeBridge` → بیلد شکست خورد؛ رفع شد.
4. **خطای `countFiles(File)`** امضای اشتباه → رفع شد.
5. **تلهٔ تشخیص تصویر سرویس:** Worker یک regex سراسری روی کل پیام دارد (`عکس|تصویر|نقاشی|طرح|پوستر` + `بساز|ساخت|...` و معادل انگلیسی). هر پاسخ معمولی که «طرح کسب‌وکار» و «ساخت» داشته باشد به ساخت تصویر منحرف می‌شود. آزمایش زنده: پیام خام → `image:true, tools:["generate_image"]`؛ همان پیام با جداکنندهٔ نامرئی → پاسخ متنی درست. → اپ درخواست‌های تصویری واقعی را تشخیص می‌دهد و بقیهٔ متن (بیرون بلوک کد) را با ZWNJ/ZWSP خنثی می‌کند؛ درخواست واقعی تصویر دست‌نخورده می‌ماند.
6. **تکرار ابزار از روی نتیجهٔ echo‌شده:** مدل گاهی `aaiicl-result` را بازگو می‌کرد و پارسر آزاد آن را دوباره اجرا می‌کرد؛ اکنون ابتدا همهٔ بلوک‌های کد حذف می‌شوند و بعد fallback آزاد اعمال می‌شود.
7. **پیام کاربر دوبار در history** و **نتیجهٔ بینایی که به مدل نمی‌رسید** در نسخهٔ اول → رفع شد (نتیجهٔ بینایی به‌عنوان بافت به مدل داده می‌شود).
8. **پاسخ خالی نهایی**: یک بار مدل پاسخ خالی داد؛ اکنون یک یادآوری/تلاش مجدد و سپس پیام جایگزین («انجام شد: …») وجود دارد.

### ۹٫۴ وضعیت بیلد و تحویل
- کامیت `8673d97` (نسخه اول کامل) → Actions run `50538916329` → **failure** در `compileDebugJavaWithJavac` (خطاهای Java بالا).
- کامیت `4ce1f9a` (رفع خطاهای کامپایل) → Actions run `50539095659` → **success**؛ artifact `AAICL-debug` (۸۲۸۴۹ بایت) دریافت و بررسی شد:
  - `assets/web/config.json` با سه مدل و مسیر چت هر سه سرویس؛ `assets/web/{index.html,app.js,style.css,preview.js}`؛ `res/mipmap-anydpi-v26` آیکون adaptive.
  - Manifest (خوانده‌شده از APK): `INTERNET`, `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS`, `<queries>` با `android.intent.action.TTS_SERVICE`, Activity `com.aaicl.app.MainActivity`, `supportsRtl`.
  - گواهی: `CN=Android Debug` (همان کلید Secret `ANDROID_DEBUG_KEYSTORE`، معتبر تا ۲۰۵۴) → نسخه روی نصب‌های قبلی قابل ارتقاست.
  - کلاس‌های dex: `MainActivity`, `NativeBridge`, `PathPolicy`, `WorkspaceStore` (بدون کتابخانه native → سازگار با هر دو ABI).
- کامیت `6b7a2f7` (سخت‌سازی حلقه چت + گارد تصویر) → Actions run `50539933542` در حال اجرا.
