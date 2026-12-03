# Muse — ایجنت مرورگر وب با هوش مصنوعی

**Muse** یک مرورگر وب خودگردان (Agentic AI) برای اندروید است: هدف را به زبان
فارسی یا انگلیسی می‌گویید، Muse خودش سایت‌ها را باز می‌کند، روی دکمه‌ها کلیک
می‌کند، فرم‌ها را پر می‌کند، با تأیید شما وارد حساب‌هایتان می‌شود و نتیجه را
گزارش می‌دهد — همه داخل یک WebView زنده، با مشاهدهٔ مستقیم صفحه.

> **English summary:** Muse is an autonomous AI web-browser agent for Android.
> Tell it a goal in Persian or English; it navigates real websites, clicks,
> types, logs in with your approval from an encrypted on-device vault, and
> reports back — inside a live WebView, with step-by-step reasoning in your
> language.

## قابلیت‌ها

- **مرورگر زنده (تب ایجنت):** WebView واقعی با اسکن DOM، نشانگرهای شماره‌دار
  روی عناصر، اسکرین‌شات برای تحلیل چندوجهی، حالت دسکتاپ/موبایل و ناوبری کامل.
- **برنامه‌ریز هوش مصنوعی:** Gemini (مدل `gemini-3.8-flash` از مسیر Firebase
  AI Logic، یا `gemini-2.5-flash` از مسیر REST) در هر گام فقط یک مانور اتمی
  انتخاب می‌کند: رفتن به آدرس، کلیک، تایپ، اسکرول، بازگشت، انتظار، ورود امن،
  واگذاری به کاربر یا اتمام با خلاصهٔ نهایی.
- **خزانهٔ ورود (تب خزانه):** نام کاربری و رمز با **AES-256-GCM در Android
  Keystore** رمزنگاری و فقط روی گوشی ذخیره می‌شود. رمز هرگز به مدل هوش مصنوعی
  ارسال نمی‌شود؛ فقط دامنه و نام کاربری ماسک‌شده دیده می‌شود. ورود خودکار فقط
  با تأیید یک‌ضربه‌ای شما انجام می‌شود.
- **مأموریت‌ها (تب مأموریت‌ها):** مأموریت‌های آماده (GitHub، ویکی‌پدیا، تست
  لاگین، Hacker News، پایش قیمت ترب و دیجی‌کالا) + ساخت مأموریت سفارشی +
  تاریخچهٔ اجراها با وضعیت و خلاصه.
- **کنترل دستی:** هر لحظه می‌توانید کنترل مرورگر را بگیرید (کپچا، کد پیامکی،
  پرداخت) و با «ادامه بده» کار را به Muse برگردانید.
- **رابط فارسی:** چیدمان راست‌به‌چپ، متن‌ها فارسی، افکار ایجنت به زبان هدف
  شما.

## نصب سریع (بدون Android Studio)

از تب **Actions** همین ریپو، آخرین اجرای `Android CI` را باز کنید و فایل
**muse-debug-apk** را دانلود کنید. روی گوشی نصب کنید (نصب از منابع ناشناس
را برای همان یک‌بار تأیید کنید).

## راه‌اندازی هوش مصنوعی — دو راه

ایجنت بدون اتصال به Gemini کار نمی‌کند. یکی از دو راه را انتخاب کنید:

### راه A — Firebase (پیش‌فرض، بدون کلید)

1. در [Firebase Console](https://console.firebase.google.com) یک پروژه بسازید
   و اپ اندروید با package name `com.aistudio.museagent.kxqvrt` را ثبت کنید.
2. فایل `google-services.json` را دانلود و در پوشهٔ `app/` بگذارید.
   (این فایل در گیت نیست و نباید کامیت شود.)
3. در Firebase، **App Check** را با reCAPTCHA فعال کنید. کلید سایت reCAPTCHA
   در `app/src/main/res/values/firebase_applet_config.xml` قرار می‌گیرد
   (کلید سایت عمومی است و محرمانه نیست).

### راه B — کلید Gemini API (ساده‌تر، بدون Firebase)

1. از [Google AI Studio](https://aistudio.google.com/apikey) یک کلید رایگان
   بگیرید.
2. فایل `.env` را از روی `.env.example` بسازید و بگذارید:
   `GEMINI_API_KEY=کلید_شما`
3. اگر Firebase پیکربندی نشده باشد، برنامه‌ریز خودکار به REST API گوگل
   (`gemini-2.5-flash`) برمی‌گردد. کلید فقط در هدر درخواست به گوگل فرستاده
   می‌شود و هرگز لاگ یا ذخیرهٔ دیگری نمی‌شود.

> بدون هیچ‌کدام از دو راه، اجرای مأموریت با پیام خطای واضح متوقف می‌شود و
> برنامه از کار نمی‌افتد.

## بیلد از سورس

```bash
./gradlew :app:assembleDebug   # APK در app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest
```

نیاز: JDK 17 و Android SDK (API 36). فایل `gradle/wrapper/gradle-wrapper.jar`
در ریپو نیست؛ در CI از `gradle/actions/setup-gradle` استفاده می‌شود و روی
سیستم خودتان `gradle` نصب‌شده یا wrapper را کامل کنید.

نسخهٔ Release با signing config موجود در `app/build.gradle.kts` ساخته می‌شود
و به keystore و متغیرهای `KEYSTORE_PATH` / `STORE_PASSWORD` /
`KEY_PASSWORD` نیاز دارد (در CI تنظیم نشده است).

## ساختار پروژه

```
app/src/main/java/com/example/
├── MainActivity.kt            # سه تب + نگهداری WebView بین تب‌ها
├── agent/                     # موتور WebView، اسنپ‌شات DOM، مدل‌های ایجنت
│   ├── MuseBrowserEngine.kt   # کنترل WebView، نشانگرها، اسکرین‌شات، مانورها
│   └── MuseModels.kt          # PageSnapshot، PlannedAction، فازها و لاگ‌ها
├── ai/
│   ├── MuseAiPlanner.kt       # برنامه‌ریز Firebase AI Logic + بازگشت به REST
│   ├── GeminiRestPlanner.kt   # کلاینت مستقیم Gemini REST API
│   └── AppCheckHelper.kt      # راه‌اندازی Firebase App Check
├── data/                      # Room: خزانه، مأموریت‌ها، تاریخچه
├── security/VaultCrypto.kt    # رمزنگاری AES-256-GCM با Keystore
├── ui/                        # سه صفحه + تم (راست‌به‌چپ، تیره)
└── viewmodel/MuseViewModel.kt # حلقهٔ خودگردان ۱۶ گامه، تأیید ورود، واگذاری
```

## امنیت

- رمزها فقط در Keystore سخت‌افزاری گوشی رمزنگاری می‌شوند و در دیتابیس Room
  به‌صورت رمزنگاری‌شده ذخیره می‌شوند.
- رمز عبور هرگز به سرور هوش مصنوعی، لاگ یا اینترنت ارسال نمی‌شود؛ فقط
  هنگام تأیید شما، مستقیم داخل DOM همان صفحه تزریق می‌شود.
- کپچا، کد تأیید پیامکی/دوعاملی و تأیید پرداخت همیشه به شما واگذار می‌شود.
- `google-services.json` و `.env` در `.gitignore` هستند؛ هرگز کامیتشان نکنید.

## نکتهٔ دارایی‌ها (فونت و عکس)

خروجی اصلی AI Studio چند فایل باینری داشت (فونت‌های Vazirmatn و Space
Grotesk و JetBrains Mono، عکس Hero و آیکون لانچر). چون این ریپو فقط محتوای
متنی را می‌پذیرد، این دارایی‌ها با جایگزین متنی عوض شده‌اند: فونت‌های
سیستمی دستگاه (فارسی با فونت سیستم کاملاً درست نمایش داده می‌شود)، کارت
Hero با گرادیان و آیکون در Compose، و آیکون لانچر برداری (Vector). برای
بازگرداندن دارایی‌های اصلی، فایل‌ها را از خروجی Drive در `res/font/` و
`res/drawable/` و `res/mipmap-*/` بگذارید و ارجاع‌ها را در `Type.kt` و
`MissionsScreen.kt` برگردانید.

## نسخه‌ها

- **1.1** — بازگشت خودکار به Gemini REST با `GEMINI_API_KEY` (بدون نیاز به
  Firebase)، مأموریت‌های پایش قیمت ترب/دیجی‌کالا، CI برای APK دیباگ، تست‌های
  واحد واقعی، اصلاح تست نمونهٔ Robolectric.
- **1.0** — خروجی اولیهٔ AI Studio: مرورگر زنده، برنامه‌ریز Firebase، خزانه،
  مأموریت‌ها.

## لایسنس

MIT — فایل `LICENSE` را ببینید.

## امنیت و حریم خصوصی

- کلیدهای API و رمزهای ورود با **Android Keystore (AES‑256‑GCM)** رمزنگاری می‌شوند و فقط روی دستگاه می‌مانند.
- هیچ دادهٔ برنامه (دیتابیس، تنظیمات، کلیدها) در بک‌آپ ابری یا انتقال دستگاه گنجانده نمی‌شود.
- WebView به فایل‌های محلی و content provider دسترسی ندارد.
