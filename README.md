<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/unbar-logo-dark.png">
    <img src="assets/unbar-logo-light.png" alt="Unbar" width="320">
  </picture>
  <img src="assets/break-the-barriers-logo.png" alt="Break The Barriers" width="110">
</p>


<div dir="rtl" lang="fa">

# آنبار (Unbar)

**[فارسی](#فارسی) | [English](#english)**

---

<a id="فارسی"></a>

**آنبار™** یک کلاینت VPN تونل DNS برای اندروید و iOS است، بر پایهٔ [**Soar**](https://github.com/getlantern/soar)، از **Break The Barriers**.

> ساخته‌شده برای قطعی‌های کامل اینترنت،
> زمانی که DNS تنها راه خروج است.

آنبار ترافیک اینترنت شما را داخل کوئری‌های DNS جاسازی می‌کند و از طریق سرور خودتان عبور می‌دهد؛ بنابراین وقتی دسترسی مستقیم به اینترنت قطع شده اما DNS هنوز جواب می‌دهد، اتصال برقرار می‌ماند. آنبار هیچ سرور پیش‌فرضی ندارد و بدون سرور شما کار نمی‌کند — سرور را خودتان اضافه می‌کنید.

<p align="center">
  <a href="https://github.com/viahamed/unbar/releases/latest"><img src="assets/badges/get-it-on-github.png" alt="Get it on GitHub" height="80"></a>
  <a href="https://f-droid.org/packages/com.breakthebarriers.unbar/"><img src="assets/badges/get-it-on-fdroid.png" alt="Get it on F-Droid" height="80"></a>
</p>

- وب‌سایت: [unbar.cc](https://unbar.cc).
- کانال تلگرام: [@Unbarapp](https://t.me/Unbarapp).
- نسخهٔ فعلی: **1.0.5** (بیلد 62) — اندروید و iOS.

### تازه‌های 1.0.5

- **تست شبکه:** در تنظیمات > اتصال، قدم‌به‌قدم بررسی می‌کند روی شبکهٔ فعلی DNS معمولی، رسیدن DNS به سرور شما و دست‌دهی واقعی تونل کار می‌کند یا نه، و حالت TCP و دقیقاً همان اندازهٔ جوابی را پیشنهاد می‌دهد که تونل به آن رسید (مثلاً ۱۰۸۸ بایت؛ نتیجهٔ ۱۲۳۲ یعنی پیشنهاد «خودکار»، نه ۱۲۳۲ دستی). «استفاده برای این شبکه» آن‌ها را فقط برای همان شبکه ذخیره می‌کند (حداکثر ۱۶ شبکه، با «فراموش کن»). در iOS هم DNS خود شبکه تست می‌شود.
- **«انتخاب سریع‌ترین» و «تعویض خودکار»:** دو دکمهٔ کنار هم در صفحهٔ سرورها. «انتخاب سریع‌ترین» (پیش‌فرض خاموش) در هر اتصال سرورها را تست می‌کند و سریع‌ترین را به کار می‌برد. «تعویض خودکار» (پیش‌فرض روشن) اگر سرور متصل حدود ۴۵ ثانیه پاسخ امضاشده ندهد، دوباره وصل می‌شود یا به سرور سالم دیگری می‌رود.
- **محافظت: Kill switch و VPN همیشه روشن:** بخش تازهٔ «محافظت» در تنظیمات. Kill switch (پیش‌فرض روشن، حالت VPN) اگر اتصال بدون قطع شما از کار بیفتد، ترافیک را تا اتصال دوباره مسدود می‌کند و صفحهٔ خانه آن را با رنگ نارنجی نشان می‌دهد. در اندروید یک دکمه تنظیمات VPN سیستم را باز می‌کند؛ در iOS «VPN همیشه روشن» کلیدی در خود برنامه است و ترافیک IPv6 هم داخل تونل می‌ماند.
- **برچسب وضعیت صادقانه:** کنار نام سرور در صفحهٔ خانه، وضعیت واقعی اتصال دیده می‌شود: «محافظت‌شده»، «در حال اتصال» یا «ترافیک مسدود است». برنامه دیگر وقتی تونل هنوز احراز هویت نشده، «محافظت‌شده» نشان نمی‌دهد.
- **اشتراک اتصال (فقط اندروید):** لپ‌تاپ، تلویزیون یا گوشی دیگری روی هات‌اسپات یا وای‌فای شما بدون روت از آنبار استفاده می‌کند: SOCKS5 و HTTP روی یک پورت (پیش‌فرض 8090)، رمز همیشه لازم، و کد QR برای تلگرام، لینک socks5 یا تنظیم دستی.
- **عبور مستقیم ایران کامل‌تر:** رنج IPهای تازه و فهرست بزرگی از سایت‌های ایرانیِ بدون ‎.ir‎ از [FDeghy/Iran-v2ray-rules](https://github.com/FDeghy/Iran-v2ray-rules) ‏(GPL-3.0). فهرست‌ها همراه برنامه نیستند تا حجم آن کم بماند: وقتی عبور مستقیم ایران روشن و اتصال برقرار است از داخل تونل دانلود و روزی یک بار خودکار به‌روز می‌شوند؛ دکمهٔ «به‌روزرسانی فایل‌های جغرافیایی» هم برای به‌روزرسانی دستی هست. نسخه و تاریخ آخرین به‌روزرسانی در همان بخش دیده می‌شود و خطای دانلود با پیامی کوتاه و روشن نمایش داده می‌شود. این گزینه در نصب تازه روشن است و انتخاب قبلی کاربر تغییر نمی‌کند.
- **اعلان تازه (اندروید):** عنوان اعلان نام سروری است که خودتان داده‌اید (هرگز IP) و زیر آن سرعت زندهٔ آپلود و دانلود.
- **حریم خصوصی:** وقتی وصل هستید، بررسی به‌روزرسانی، تازه‌سازی اشتراک و دانلود فهرست‌ها از داخل تونل انجام می‌شوند؛ شبکه‌ها فقط با هش کلیددار شناخته می‌شوند؛ و داده‌های آنبار در پشتیبان‌گیری اندروید یا انتقال به گوشی جدید نمی‌روند. وقتی تونل هنوز در حال وصل شدن است، ترافیک خود برنامه مستقیم بیرون نمی‌رود.
- **اندازهٔ جواب DNS:** وقتی «خودکار» انتخاب شده و وصل هستید، زیر گزینه‌ها نوشته می‌شود خودکار همین الآن چند بایت استفاده می‌کند. عددهای گزینه‌های MTU و اندازهٔ جواب در فارسی با رقم فارسی نمایش داده می‌شوند.
- **آپلودها دیگر گیر نمی‌کنند:** ارسال فایل، مثلاً در تلگرام، و آپلودهای بزرگ حالا کامل می‌شوند و در میانهٔ راه نمی‌ایستند.
- **هستهٔ Soar ‏v0.2.6 و پل تونل hev-socks5-tunnel ‏2.21.0:** تونل و پل آن به آخرین نسخه‌ها به‌روز شدند.
- **ظاهر:** لوگوی تازه در صفحهٔ خانه، صفحهٔ «درباره»ٔ بازطراحی‌شده، توضیح یک‌خطی برای حالت TCP، ‏MTU و اندازهٔ جواب، و آموزش‌های به‌روز در اندروید و iOS، به فارسی و انگلیسی. برنامه زیر نوار وضعیت و ناوبری تمام‌صفحه می‌شود، نوار بالا شفاف است، منوی شناور کپسولی دارد، و نام کاربری و رمز SOCKS پشت یک کلید پنهان شده‌اند تا صفحه خلوت‌تر باشد. راهنمای داخل برنامه هم با زبان ساده بازنویسی شد.
- **iOS هم‌تراز با اندروید:** ویجت، Live Activity، آموزش‌ها و کارت وضعیت iOS با اندروید یکی شدند.

### بهینه‌سازی‌ها

- آپلودها سریع‌تر و پایدارتر شدند و دیگر در میانهٔ راه گیر نمی‌کنند.
- پل تونل hev-socks5-tunnel به آخرین نسخهٔ آن، 2.21.0، به‌روز شد.
- کارت‌های آمار صفحهٔ خانه حالا جدا از هم به‌روز می‌شوند و برنامه روان‌تر حس می‌شود.
- لاگ‌های عیب‌یابی خلوت‌تر شدند و فضای ذخیره‌سازی و باتری کمتری می‌گیرند.

## اسکرین‌شات‌ها

<p align="center">
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/1.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/1.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/2.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/2.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/3.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/3.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/4.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/4.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/5.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/5.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/6.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/6.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/7.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/7.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/8.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/8.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/9.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/9.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/10.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/10.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/11.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/11.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/12.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/12.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/13.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/13.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/14.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/14.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/15.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/15.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/16.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/16.png" width="180"></a>
</p>

## آنبار چیست

آنبار یک VPN معمولی نیست. به‌جای اتصال مستقیم به یک سرور VPN، تونل Soar ترافیک را به‌صورت کوئری‌های DNS به یک zone (دامنهٔ) اختصاصی روی سرور شما می‌فرستد و داده‌ها در پاسخ‌های DNS برمی‌گردند. در گوشی، ترافیک از طریق پل hev-socks5-tunnel وارد تونل می‌شود. به همین دلیل آنبار در شرایطی کار می‌کند که VPNهای معمولی کاملاً از کار می‌افتند: قطعی کامل اینترنت، وقتی فقط DNS باز است.

مثل هر VPN، سروری که به آن وصل می‌شوید مقصدهای ترافیک شما را می‌بیند، و شبکه zone شما و حجم و زمان کوئری‌ها را می‌بیند — جزئیات در بخش «حریم خصوصی» پایین است.

برای استفاده از آنبار به یک سرور نیاز دارید. سرور را می‌توانید خودتان راه بیندازید یا از کسی که سرور دارد، کانفیگ بگیرید.

آنبار یک کلاینت VPN تونل DNS بر پایهٔ Soar است، از Break The Barriers. صفحهٔ «درباره»ٔ برنامه نسخهٔ برنامه و نسخهٔ هستهٔ Soar ‏(v0.2.6) را نشان می‌دهد.

## ویژگی‌ها

- **حالت VPN:** همهٔ ترافیک گوشی از تونل عبور می‌کند.
- **حالت SOCKS (پراکسی):** فقط برنامه‌هایی که پراکسی را تنظیم کرده‌اند از تونل استفاده می‌کنند. پراکسی SOCKS محلی روی `127.0.0.1:1080` (قابل تغییر) اجرا می‌شود و نام کاربری و رمز اختیاری دارد که پشت یک کلید در تنظیمات پنهان شده‌اند.
- **برچسب وضعیت:** کنار نام سرور در صفحهٔ خانه، وضعیت واقعی اتصال دیده می‌شود: «محافظت‌شده» وقتی تونل احراز هویت شده، «در حال اتصال» وقتی هنوز وصل نشده، و «ترافیک مسدود است» وقتی Kill switch ترافیک را مسدود کرده است.
- **اسکن ریزالورها:** ریزالورهای DNS را در سه مرحله بررسی می‌کند — غربال DNS و RTT، هندشیک Soar روی جواب‌دهنده‌ها، و رتبه‌بندی و ذخیرهٔ موارد تأییدشده در یک استخر. فقط ریزالورهایی که هندشیک Soar را با موفقیت پشت سر بگذارند «سالم» محسوب می‌شوند؛ ریزالورهای ازکارافتاده به‌صورت خودکار جایگزین می‌شوند. اسکن روی UDP (پیش‌فرض) یا UDP + TCP (ریزالورهای فقط-TCP را هم نگه می‌دارد)؛ کنار هر ریزالور ذخیره‌شده برچسب UDP، ‏TCP یا UDP·TCP دیده می‌شود. مکث، ادامه و توقف در هر لحظه.
- **تست شبکه:** در تنظیمات > اتصال، قدم‌به‌قدم بررسی می‌کند روی شبکهٔ فعلی چه چیزی رد می‌شود (DNS معمولی، رسیدن DNS به سرور از UDP و TCP، و دست‌دهی واقعی تونل) و چیزی را تغییر نمی‌دهد. اگر تنظیماتی پیدا کند که کار می‌کند، اندازهٔ پاسخ پیشنهادی دقیقاً همان پله‌ای است که تونل به آن رسید (پله‌های ۴۸ بایتی از ۵۱۲ تا ۱۲۳۲، مثلاً ۱۰۸۸؛ نتیجهٔ ۱۲۳۲ یعنی پیشنهاد «خودکار»، نه ۱۲۳۲ دستی). با «استفاده برای این شبکه» حالت TCP و اندازهٔ پاسخ فقط برای همان شبکه ذخیره می‌شود (حداکثر ۱۶ شبکه، با «فراموش کن»)؛ شبکه‌های دیگر همان تنظیمات عمومی را دارند. گزارش بدون آدرس و کلید سرور هم‌رسانی (اندروید) یا کپی (iOS) می‌شود. DNSهای خود شبکه اول تست می‌شوند و با برچسب «DNS شبکه» مشخص‌اند؛ در iOS در حالت وصل، همان DNSهایی تست می‌شوند که آخرین بار در حالت قطع روی همین شبکه دیده شدند (فقط آدرس‌ها، برای حداکثر ۱۶ شبکه)، و اگر هنوز نباشند برنامه می‌گوید یک بار قطع کنید و دوباره تست کنید.
- **حافظهٔ ریزالور برای هر شبکه:** ریزالورهای سالم برای هر اپراتور موبایل و هر وای‌فای جدا به خاطر سپرده می‌شوند و استخر کلی پشتیبان است. دسترسی موقعیت مکانی لازم نیست و نام وای‌فای هرگز ذخیره نمی‌شود.
- **لیست داخلی ریزالورهای ایرانی:** در حالت داخلی، از لیست داخلی ریزالورهای ایران استفاده می‌شود؛ در حالت سفارشی فقط ریزالورهایی که خودتان وارد کرده‌اید به کار می‌روند. بازه‌های CIDR هم پشتیبانی می‌شوند. پیش از اسکن، لیست سفارشی و واردشده نشان می‌دهد چند ریزالور می‌دهد و اگر رنجی بزرگ‌تر از ‎/20‎ کنار برود یا لیست به ۵۰۰۰ محدود شود، هشدار می‌دهد.
- **وارد کردن لیست ریزالور (Import):** یک فایل ‎.txt‎ با آی‌پی تکی و رنج (CIDR یا خط‌تیره‌دار) انتخاب کنید. برنامه لیست را خودکار تمیز می‌کند (عدد فارسی، فاصله و متن اضافه، ‎:53‎، تکراری‌ها، رنج‌های تودرتو)، مرتب می‌کند و گزارش اصلاحات را نشان می‌دهد. این لیست جدا از لیست سفارشی ذخیره می‌شود و دقیقاً مثل آن اسکن می‌شود. حداکثر ۱ مگابایت.
- **ایمپورت و اشتراک‌گذاری کانفیگ:** لینک `unbar://`، فایل JSON، یا اسکن کد QR. خروجی کانفیگ هم به‌صورت لینک یا QR صادر می‌شود؛ رمز پراکسی SOCKS محلی هرگز در خروجی قرار نمی‌گیرد.
- **اشتراک (Subscription):** با وارد کردن یک لینک HTTPS، لیست سرورها به‌صورت خودکار از آن لینک به‌روز می‌شود. سرورهایی که دستی اضافه کرده‌اید دست نمی‌خورند. فقط لینک‌های HTTPS پذیرفته می‌شوند. لینک اشتراک اعتبار ورود به سرور است: هر کس آن را داشته باشد می‌تواند از سرور شما استفاده کند، پس آن را با کسی به اشتراک نگذارید و اگر لو رفت کلید سرور را بچرخانید.
- **تست تأخیر و «انتخاب سریع‌ترین»:** تأخیر هر سرور از داخل تونل اندازه‌گیری می‌شود. در صفحهٔ سرورها دو دکمه کنار هم هست: «انتخاب سریع‌ترین» (پیش‌فرض خاموش) که هر بار که خودتان وصل می‌شوید سرورها را تست می‌کند و سریع‌ترین را به کار می‌برد (روشن کردنش همان لحظه هم یک بار سریع‌ترین را انتخاب می‌کند)، و «تعویض خودکار».
- **تعویض خودکار سرور (Auto switch):** دکمهٔ «تعویض خودکار» در صفحهٔ سرورها، پیش‌فرض روشن. اگر سرور متصل حدود ۴۵ ثانیه پاسخ امضاشده ندهد، آنبار دوباره وصل می‌شود یا به سریع‌ترین سرور سالم دیگر می‌رود؛ سرور ازکارافتاده مدتی کنار گذاشته می‌شود. به دو سرور یا بیشتر نیاز دارد.
- **محافظت (VPN همیشه روشن و Kill switch):** Kill switch (پیش‌فرض روشن، فقط حالت VPN) اگر تونلی که دست‌کم یک بار وصل شده بدون قطع شما از کار بیفتد، همهٔ ترافیک را مسدود می‌کند و بعد از تعویض خودکار، با فاصلهٔ ۵، ۱۰، ۲۰ و سپس هر ۳۰ ثانیه دوباره وصل می‌شود؛ صفحهٔ خانه با رنگ نارنجی «ترافیک مسدود است تا اتصال برقرار شود» را نشان می‌دهد. در اندروید، «VPN همیشه روشن» و «مسدود کردن اتصال‌های بدون VPN» فقط در تنظیمات VPN خود سیستم روشن و خاموش می‌شوند (دکمهٔ «باز کردن تنظیمات VPN» در تنظیمات > محافظت؛ مثلاً در شیائومی: تنظیمات > اتصال و اشتراک‌گذاری > VPN > چرخ‌دنده کنار آنبار). در iOS «VPN همیشه روشن» یک کلید در خود برنامه است (برای نصب‌های تازه پیش‌فرض روشن؛ «قطع اتصال» آن را تا اتصال بعدی خاموش می‌کند)، و اگر Kill switch خاموش باشد و VPN پس از خطا متوقف شود، صفحهٔ خانه «ترافیک محافظت نمی‌شود» را نشان می‌دهد.
- **اشتراک اتصال (فقط اندروید):** لپ‌تاپ، تلویزیون یا گوشی دیگری روی هات‌اسپات یا Wi‑Fi شما بدون روت از آنبار استفاده می‌کند: SOCKS5 و HTTP روی یک پورت (پیش‌فرض 8090)، رمز همیشه لازم، و کد QR برای تلگرام، لینک socks5 یا تنظیم دستی. فقط از شبکهٔ محلی در دسترس است.
- **اعلان (اندروید):** نام سروری که خودتان داده‌اید (هرگز IP) و سرعت زندهٔ آپلود و دانلود.
- **عبور مستقیم ایران (در نصب تازه روشن؛ انتخاب قبلی حفظ می‌شود):** وقتی روشن باشد، دامنه‌های `.ir`، دیگر سایت‌های ایرانیِ فهرست و IPهای ایران مستقیم وصل می‌شوند و از تونل رد نمی‌شوند تا سایت‌های داخلی سریع‌تر باز شوند — یعنی شبکه مقصد، زمان و (برای ترافیک غیر-HTTPS) محتوای آن اتصال‌ها را می‌بیند و IP واقعی شما برای آن سایت‌ها آشکار می‌شود. اگر اتصال مستقیم در ۵ ثانیه جواب ندهد، به تونل برمی‌گردد. فهرست سایت‌ها و IPها همراه اپ نیست: وقتی عبور مستقیم ایران روشن و اتصال برقرار است دانلود و روزی یک بار خودکار به‌روز می‌شود؛ دکمهٔ «به‌روزرسانی فایل‌های جغرافیایی» هم برای به‌روزرسانی دستی هست (نسخه و تاریخ آخرین به‌روزرسانی در همان بخش دیده می‌شود). لیست عبور سفارشی و مسیریابی به‌ازای هر برنامه هم پشتیبانی می‌شود.
- **حالت TCP:** برای هر ریزالور کنار UDP یک مسیر TCP/53 هم اضافه می‌کند؛ وقتی UDP مسدود است کمک می‌کند، ولی باتری بیشتری مصرف می‌کند. در حالت خاموش، TCP فقط جایی به کار می‌رود که UDP جواب ندهد.
- **محدودیت پهنای باند:** سقف جداگانه برای آپلود و دانلود (کیلوبایت/ثانیه؛ صفر یعنی نامحدود).
- **MTU خودکار و اندازهٔ جواب DNS:** هر دو به‌صورت خودکار بهترین مقدار را انتخاب می‌کنند؛ در صورت مشکل، مقدار دستی هم قابل تنظیم است (اندازهٔ جواب: خودکار، ۵۱۲ یا ۱۲۳۲ بایت؛ با اتصال بعدی اعمال می‌شود). در حالت خودکار هر مسیر از ۵۱۲ شروع می‌کند، اندازه‌های میانی را هم می‌سنجد و روی بزرگ‌ترین اندازه‌ای که می‌رسد می‌ماند، تا ۱۲۳۲، و در حالت وصل اندازهٔ فعلی زیر گزینه‌ها دیده می‌شود. گزینهٔ دستی ۱۲۳۲ از همان ابتدا روی بالاترین اندازه می‌ماند و فقط اگر جواب‌های بزرگ حذف شوند پله‌ای پایین می‌آید.
- **کش مشترک DNS:** یک کش برای حالت VPN و SOCKS؛ اگر تونل لحظه‌ای قطع شود، نام‌هایی که در یک روز گذشته پیدا شده‌اند همچنان جواب می‌گیرند.
- **عیب‌یابی مسیرها:** وضعیت زندهٔ هر مسیر ریزالور (وضعیت، انتقال، RTT، اتلاف، پنجره، سقف پاسخ) با دکمهٔ کپی.
- **آمار زنده:** سرعت واقعی روی سیم، تأخیر از داخل تونل، امتیاز کیفیت اتصال (۰ تا ۱۰۰)، تعداد ریزالورهای فعال، مصرف امروز و این ماه، زمان اتصال، مجموع نشست و تعداد استریم‌ها. کارت وضعیت IP و کشور سرور را هم نشان می‌دهد.
- **سابقهٔ اتصال**؛ در اندروید: کاشی تنظیمات سریع و ویجت صفحهٔ اصلی.
- **فارسی و انگلیسی، تم روشن و تیرهٔ «ابری».**
- **صفحهٔ «درباره»:** نسخهٔ برنامه و هستهٔ Soar، لایسنس GPL-3.0، لینک وب‌سایت، کانال تلگرام و کد منبع، و بخش حمایت مالی جمع‌شونده.
- **بررسی به‌روزرسانی:** از صفحهٔ تنظیمات می‌توانید بررسی کنید نسخهٔ جدیدی منتشر شده یا نه. APK به‌روزرسانی پیش از نصب با SHA-256 بررسی می‌شود؛ اگر هش منتشرشده نباشد یا با دانلود نخورد، نصب رد می‌شود. در iOS صفحهٔ ریلیز در سافاری باز می‌شود؛ نصب از داخل برنامه ممکن نیست.
- همهٔ تنظیمات به‌صورت خودکار ذخیره می‌شوند؛ دکمهٔ ذخیرهٔ جداگانه‌ای وجود ندارد.

## تفاوت‌های iOS

نسخهٔ iOS همان هستهٔ مشترک Go و تونل Soar را دارد و بیشتر ویژگی‌ها یکسان‌اند؛ چند تفاوت:

- **تعویض حالت فقط در تنظیمات است:** در iOS حالت VPN یا SOCKS فقط از صفحهٔ تنظیمات عوض می‌شود؛ کارت وضعیت بج حالت ندارد.
- **اشتراک اتصال ندارد:** اشتراک روی هات‌اسپات یا Wi‑Fi فقط در اندروید هست.
- **VPN همیشه روشن داخل برنامه:** در iOS یک کلید در تنظیمات > محافظت است (VPN درخواستی سیستم)؛ در حالت VPN ترافیک IPv6 هم داخل تونل می‌رود و بیرون نشت نمی‌کند.
- **مسیریابی به‌ازای هر برنامه ندارد:** VPN به‌ازای هر برنامه در iOS فقط با مدیریت سازمانی ممکن است.
- **حالت SOCKS ثانویه است:** در iOS محدودیت‌های پس‌زمینه کار با پراکسی محلی را محدود می‌کند؛ حالت اصلی VPN است.
- **راهنما / آموزش:** صفحهٔ اصلی آکاردئون «راهنما» دارد و تنظیمات و سرورها آکاردئون «آموزش»؛ مثل اندروید.

## نصب

**اندروید**

آنبار در [F-Droid](https://f-droid.org/packages/com.breakthebarriers.unbar/) منتشر شده است. می‌توانید از آنجا نصب کنید و به‌روزرسانی‌ها را خودکار بگیرید، یا APK را از گیت‌هاب بگیرید:

1. از صفحهٔ [Releases](https://github.com/viahamed/unbar/releases) آخرین فایل APK را دانلود کنید. فایل مناسب گوشی‌تان را بگیرید: `arm64-v8a` برای بیشتر گوشی‌های جدید، `armeabi-v7a` برای گوشی‌های قدیمی‌تر ۳۲ بیتی، `x86_64` برای دستگاه‌های اینتلی، یا `universal` که روی همه کار می‌کند ولی بزرگ‌تر است.
2. آن را روی گوشی نصب کنید. آنبار به اندروید ۵٫۰ یا جدیدتر نیاز دارد.
3. یک سرور اضافه کنید (بخش بعد) و وصل شوید.

نسخه‌های منتشرشده با کلید ریلیز پروژه امضا می‌شوند. نسخهٔ F-Droid با کلید F-Droid امضا می‌شود، پس نسخهٔ گیت‌هاب و F-Droid روی هم نصب نمی‌شوند؛ یکی را انتخاب کنید و به‌روزرسانی را از همان منبع بگیرید.

**iOS**

نسخهٔ iOS فعلاً فقط با ساخت از سورس با Xcode نصب می‌شود (بخش «ساخت از سورس»)؛ در App Store یا TestFlight نیست. به iOS 14.0 یا جدیدتر نیاز دارد.

## اضافه کردن سرور

سه راه برای اضافه کردن سرور وجود دارد:

**۱. دستی** — در صفحهٔ سرورها روی `+` بزنید و وارد کنید:

- **نام سرور:** یک نام دلخواه.
- **Zone:** دامنهٔ اختصاصی سرور، مثلاً `t.example.com` — zone را کوتاه بگیرید: هر کوئری DNS نام zone را با خودش می‌برد، پس نام کوتاه‌تر یعنی جای بیشتر برای داده در هر کوئری.
- **کلید عمومی سرور:** کلید عمومی Ed25519 سرور به‌صورت Base64.

**۲. ایمپورت کانفیگ** — لینک `unbar://` یا JSON کانفیگ را بچسبانید، یا کد QR کانفیگ را اسکن کنید. وارد کردن لینک یک پنجرهٔ تأیید با نام سرور، zone و اثر انگشت کلید نشان می‌دهد و سرور واردشده هرگز خودکار فعال نمی‌شود.

**۳. اشتراک** — لینک اشتراک (HTTPS) را وارد کنید؛ لیست سرورها از آن لینک خوانده و به‌روز می‌شود.

فرمت کانفیگ (JSON):

```json
{
  "v": 1,
  "name": "My Server",
  "zone": "t.example.com",
  "pubkey": "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
  "resolverMode": "DISCOVERY",
  "resolvers": [],
  "country": "IR"
}
```

- `pubkey` کلید عمومی Ed25519 سرور است (Base64، بدون کلید خصوصی).
- `resolverMode` یا `DISCOVERY` است (استفاده از لیست داخلی و اسکن) یا `CUSTOM` (فقط ریزالورهای فهرست `resolvers`).
- `country` کد کشوری است که در کارت وضعیت نمایش داده می‌شود؛ در صورت خالی بودن، از روی IP سرور حدس زده می‌شود.

## راه‌اندازی سرور خودتان

برای راه‌اندازی سرور به این‌ها نیاز دارید:

- یک سرور (VPS) با IP عمومی.
- یک دامنه که یک زیردامنهٔ آن را به سرور واگذار کنید (رکوردهای NS زیردامنه به IP سرور اشاره کنند) — این زیردامنه همان zone است.
- پورت 53 (UDP و TCP) باز و در دسترس از اینترنت.
- یک جفت‌کلید Ed25519؛ کلید خصوصی روی سرور می‌ماند و فقط کلید عمومی در کانفیگ آنبار وارد می‌شود.

اسکریپت رسمی راه‌اندازی سرور، با آموزش گام‌به‌گام، در ریپوی [unbar-server](https://github.com/viahamed/unbar-server) است:

```bash
curl -fsSL https://raw.githubusercontent.com/viahamed/unbar-server/latest/install.sh | sudo bash
```

این لینک ثابت است و همیشه آخرین نسخه را نصب می‌کند، و اسکریپت هر بار که اجرا شود خودش را به آخرین نسخه به‌روز می‌کند (با بررسی SHA-256). بعد از نصب، با دستور `unbar` منو باز می‌شود و Setup wizard شما را قدم‌به‌قدم راهنمایی می‌کند. آموزش کامل: [آموزش گام‌به‌گام](https://github.com/viahamed/unbar-server#tutorial-fa).

## تنظیمات

- **اتصال:** حالت VPN یا SOCKS، حالت TCP، ‏MTU‏، اندازهٔ جواب DNS، تست شبکه؛ در iOS حالت فقط از تنظیمات عوض می‌شود.
- **محافظت:** در اندروید ردیف «VPN همیشه روشن» (دکمهٔ باز کردن تنظیمات VPN سیستم) و کلید Kill switch؛ در iOS کلید «VPN همیشه روشن» و کلید Kill switch.
- **ریزالورها:** حالت داخلی، سفارشی یا وارد کردن (فایل ‎.txt‎)، لیست ریزالورهای سفارشی، اسکن روی UDP یا UDP + TCP، اسکن ریزالورها، ریزالورهای سالم ذخیره‌شده (برای هر شبکه، با برچسب انتقال).
- **پراکسی SOCKS محلی:** پورت، نام کاربری و رمز (اختیاری).
- **اشتراک اتصال (فقط اندروید):** روشن/خاموش، پورت، نام کاربری، رمز و کد QR.
- **محدودیت پهنای باند:** سقف آپلود و دانلود.
- **مسیریابی:** عبور مستقیم ایران، لیست عبور سفارشی، مسیریابی به‌ازای هر برنامه.
- **ظاهر و زبان:** فارسی / انگلیسی / سیستم؛ روشن / تیره / سیستم.
- **سیستم و عیب‌یابی:** سرعت در اعلان، دسترسی اعلان‌ها، معافیت از بهینه‌سازی باتری، لاگ‌های عیب‌یابی (اختیاری)، مشاهدهٔ لاگ‌ها، سابقهٔ اتصال، عیب‌یابی مسیرها.
- **به‌روزرسانی:** بررسی نسخهٔ جدید از صفحهٔ تنظیمات (در iOS صفحهٔ ریلیز در سافاری باز می‌شود).

تغییرات اتصال با اتصال بعدی اعمال می‌شوند.

## حریم خصوصی

- **بدون حساب کاربری:** آنبار نه ثبت‌نام دارد، نه ورود، نه شناسهٔ کاربری.
- **بدون سرور پیش‌فرض:** آنبار بدون هیچ سروری عرضه می‌شود؛ فقط به سروری وصل می‌شوید که خودتان اضافه کرده‌اید.
- **بدون ردیابی:** هیچ SDK تحلیل، تبلیغات یا گزارش خطا در برنامه نیست و هیچ داده‌ای به سازندهٔ برنامه فرستاده نمی‌شود.
- **لاگ‌های عیب‌یابی** به‌صورت پیش‌فرض خاموش‌اند و فقط روی گوشی شما ذخیره می‌شوند.
- **سرور مقصدها را می‌بیند:** مثل هر VPN، سروری که به آن وصل می‌شوید مقصد نهایی ترافیک شما را می‌بیند. فقط به سروری وصل شوید که به گرداننده‌اش اعتماد دارید.
- **شبکه zone و حجم/زمان کوئری‌ها را می‌بیند:** تونل DNS ترافیک را به‌صورت کوئری‌های DNS به zone سرور شما می‌فرستد؛ هر کسی که شبکه را ببیند نام zone و تعداد و زمان کوئری‌ها را می‌بیند، حتی اگر محتوای داخل تونل را نبیند.
- **عبور مستقیم ایران:** در نصب تازه روشن است و انتخاب قبلی شما تغییر نمی‌کند. وقتی روشن باشد، سایت‌های ایرانی مستقیم می‌روند و آی‌پی واقعی شما برایشان دیده می‌شود؛ برای گذر همه‌چیز از تونل خاموشش کنید.
- **ترافیک خود برنامه:** وقتی تونل وصل است، بررسی به‌روزرسانی و تازه‌سازی اشتراک از داخل تونل می‌روند و گیت‌هاب و میزبان اشتراک IP سرور شما را می‌بینند، نه IP شما را؛ اگر موقع اتصال ناموفق شوند، بیرون از تونل دوباره امتحان نمی‌شوند. موقع قطع بودن مستقیم می‌روند. دانلود APK و اسکن ریزالورها همیشه مستقیم‌اند (در اندروید خود برنامه از VPN مستثناست تا کوئری‌های DNS تونل به TUN برنگردند).
- **شبکه‌ها با هش ذخیره می‌شوند، بدون پشتیبان:** حافظهٔ ریزالور هر شبکه را فقط با یک هش کلیددار که روی گوشی ساخته می‌شود می‌شناسد، نه با کد اپراتور، گیت‌وی یا نام وای‌فای؛ و هیچ داده‌ای از آنبار در پشتیبان‌گیری اندروید یا انتقال به گوشی جدید نمی‌رود.
- **اشتراک اتصال پیش‌فرض خاموش است:** اگر روشنش کنید، فقط دستگاه‌های هات‌اسپات یا Wi‑Fi شما با رمز به آن دسترسی دارند؛ هر کس رمز یا QR را داشته باشد از سرور شما از راه گوشی‌تان استفاده می‌کند.
- **لینک اشتراک اعتبار حامل است:** هر کس لینک اشتراک شما را داشته باشد می‌تواند سرورهای آن را بگیرد و از سرور استفاده کند. آن را منتشر نکنید؛ اگر لو رفت، کلید سرور را بچرخانید.
- **دسترسی‌ها:** اینترنت و وضعیت شبکه (برای تونل)، دوربین (فقط برای اسکن کد QR کانفیگ)، سرویس پیش‌زمینه (برای فعال ماندن تونل)، اعلان‌ها (برای نمایش وضعیت اتصال)، معافیت از بهینه‌سازی باتری (اختیاری، برای پایداری اتصال)، مشاهدهٔ برنامه‌های نصب‌شده (فقط برای مسیریابی به‌ازای هر برنامه).
- برچسب کشور سرور و اندازه‌گیری تأخیر، فقط وقتی وصل هستید و از داخل تونل انجام می‌شوند.
- لینک اشتراک فقط به همان آدرسی که خودتان وارد کرده‌اید درخواست می‌فرستد.

ترافیک شما فقط از سروری عبور می‌کند که خودتان انتخاب کرده‌اید؛ پس سرور را از منبعی بگیرید که به آن اعتماد دارید.

## ساخت از سورس

### اندروید

نیازمندی‌ها:

- JDK 17 و Android SDK (API 35).
- Go 1.26 یا جدیدتر.
- Android NDK 27.2.12479018.
- gomobile.

هستهٔ مشترک Go از ماژول Soar استفاده می‌کند که در `third_party/soar` وندور شده است؛ پل hev-socks5-tunnel هم در `android/app/src/main/cpp/hev-socks5-tunnel-src` قرار دارد.

مراحل:

```sh
git clone https://github.com/viahamed/unbar.git
cd unbar

# ساخت هستهٔ مشترک (Go) به‌صورت .aar
cd core
go install golang.org/x/mobile/cmd/gomobile@v0.0.0-20261011034528-197770444867
gomobile init
gomobile bind -androidapi 21 -target android/arm64,android/arm,android/amd64 \
  -o ../android/app/libs/unbar-core.aar .

# ساخت APK
cd ../android
./gradlew assembleDebug
```

فایل APK در `android/app/build/outputs/apk/debug/app-universal-debug.apk` ساخته می‌شود.

حداقل نسخهٔ اندروید ۵٫۰ (API 21) و نسخهٔ هدف API 35 است. نسخه‌های ریلیز در CI با کلید ریلیز پروژه امضا می‌شوند؛ کلید امضا در ریپو نیست.

### iOS

نیازمندی‌ها: macOS با Xcode نصب‌شده، Go 1.26 یا جدیدتر، gomobile. هستهٔ مشترک همان `core` است و با gomobile به‌صورت `.xcframework` ساخته می‌شود:

```sh
# از ریشهٔ ریپو، روی macOS با Xcode نصب‌شده:
gomobile bind -target ios -o ios/UnbarCore.xcframework ./core
cd ios
xcodebuild -project Unbar.xcodeproj -scheme Unbar \
  -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO build
```

پروژهٔ Xcode با `tools/generate_project.py` ساخته می‌شود؛ بعد از اضافه یا حذف فایل، آن اسکریپت را دوباره اجرا کنید. حداقل نسخهٔ iOS 14.0 است.

## مشارکت

گزارش باگ و پول‌ریکوئست پذیرفته می‌شود. برای تغییرات بزرگ، لطفاً اول یک Issue باز کنید.

## لایسنس

آنبار نرم‌افزار آزاد است و تحت لایسنس GNU General Public License نسخه ۳
(GPL-3.0) منتشر می‌شود؛ می‌توانید طبق شرایط این لایسنس از آن استفاده کنید، آن را
تغییر دهید و منتشر کنید. نام‌ها و لوگوی «آنبار» و «Break The Barriers» علامت تجاری‌اند.
متن کامل در LICENSE. اجزای وندور شده (Soar و hev-socks5-tunnel) لایسنس خودشان
را دارند — THIRD_PARTY.md.

## اطلاعیه‌های third-party

این ریپو دو کامپوننت vendored دارد: تونل Soar (`third_party/soar`) و پل hev-socks5-tunnel (`android/app/src/main/cpp/hev-socks5-tunnel-src`). مجوزهای هر دو در فایل [THIRD_PARTY.md](THIRD_PARTY.md) آمده است. رنج IPها و فهرست دامنه‌های ایران برای عبور مستقیم ایران از [FDeghy/Iran-v2ray-rules](https://github.com/FDeghy/Iran-v2ray-rules) (GPL-3.0) گرفته شده است. این فهرست‌ها همراه اپ نیستند: وقتی عبور مستقیم ایران روشن و اتصال برقرار است دانلود و روزی یک بار خودکار به‌روز می‌شوند؛ دکمهٔ «به‌روزرسانی فایل‌های جغرافیایی» هم برای به‌روزرسانی دستی هست.

## حمایت از آنبار

آنبار رایگان و متن‌باز است؛ بدون تبلیغ و بدون اشتراک. هدفش یک چیز است: وقتی اینترنت محدود یا حتی کاملاً قطع می‌شود، از راه DNS راهی برای ارتباط باز بماند. اگر آنبار در روزهای سخت همراهتان بود، حمایت شما هزینهٔ زیرساخت، آزمایش و توسعه را تأمین می‌کند تا این راه برای دیگران هم باز بماند.

آدرس‌ها (فقط روی همین شبکه‌ها):

- **USDT (BEP20):** `0x46f872b46BFa471607ad0F0042bdFFCB2B9c702b`
- **TON:** `UQBdKaKX61k56IaJMbjTTMvXd7fskpbJnzGUPlQAyZT6RJn5`

</div>

---

<a id="english"></a>

# Unbar

**Unbar™** is a DNS-tunnel VPN client for Android and iOS, based on [**Soar**](https://github.com/getlantern/soar), by **Break The Barriers**.

> Built for total blackouts,
> when DNS is the only way out.

Unbar carries your internet traffic inside DNS queries, through a server of your own — so the connection stays up when direct internet access is cut but DNS still answers. Unbar ships with no built-in server and does nothing without one; you add your own server.

<p align="center">
  <a href="https://github.com/viahamed/unbar/releases/latest"><img src="assets/badges/get-it-on-github.png" alt="Get it on GitHub" height="80"></a>
  <a href="https://f-droid.org/packages/com.breakthebarriers.unbar/"><img src="assets/badges/get-it-on-fdroid.png" alt="Get it on F-Droid" height="80"></a>
</p>

- Website: [unbar.cc](https://unbar.cc).
- Telegram channel: [@Unbarapp](https://t.me/Unbarapp).
- Current version: **1.0.5** (build 62) — Android and iOS.

### What's new in 1.0.5

- **Network test:** in Settings > Connection, checks step by step whether plain DNS, DNS reaching your server, and a real tunnel handshake work on the current network, and suggests a TCP mode and the exact answer size the tunnel reached (for example 1088 bytes; a 1232 result suggests Auto, not manual 1232). Use for this network saves them for that network only (up to 16 networks, with Forget). On iOS the network's own DNS is tested too.
- **"Fastest" and "Auto switch":** two chips side by side on the Servers screen. Fastest (off by default) tests your servers on every connect and uses the fastest one. Auto switch (on by default) reconnects or moves to another healthy server when the connected one sends no signed answer for about 45 seconds.
- **Protection: Kill switch and Always-on VPN:** a new Protection section in Settings. The Kill switch (on by default, VPN mode) blocks traffic until Unbar reconnects if the connection fails without you disconnecting, and Home shows this in orange. On Android a button opens the system VPN settings; on iOS Always-on VPN is an in-app toggle, and IPv6 traffic also stays inside the tunnel.
- **Honest status tag:** next to the server name on Home, the real state of the connection is shown: Protected, Connecting, or Traffic blocked. The app no longer shows Protected while the tunnel has not authenticated yet.
- **Connection sharing (Android only):** a laptop, TV or another phone on your hotspot or Wi-Fi uses Unbar without root: SOCKS5 and HTTP on one port (default 8090), a password always required, and a QR code for Telegram, a socks5 link, or manual setup.
- **Broader Iran geo bypass:** new IP ranges and a large list of Iranian sites outside `.ir`, from [FDeghy/Iran-v2ray-rules](https://github.com/FDeghy/Iran-v2ray-rules) (GPL-3.0). The lists are not bundled, to keep the app small: they download through the tunnel while connected with Iran geo bypass on and refresh automatically once a day; Update geo files is also available for a manual refresh. The section shows their version and last update, and download errors are shown as short, clear messages. The option is on for a fresh install, and an existing choice is not changed.
- **New notification (Android):** the title is the name you gave the server (never its IP), with live upload and download speeds below it.
- **Privacy:** while connected, the update check, subscription refreshes and geo list downloads go through the tunnel; networks are identified only by a keyed hash; and none of Unbar's data is included in Android backups or a transfer to a new phone. While the tunnel is still connecting, the app's own traffic does not go out directly.
- **DNS answer size:** with Auto selected and connected, a line under the chips shows how many bytes Auto is using now. In Persian, the numbers on the MTU and answer-size chips use Persian digits.
- **Uploads no longer stall:** sending a file, for example in Telegram, and large uploads now finish instead of stopping halfway.
- **Soar core v0.2.6 and hev-socks5-tunnel bridge 2.21.0:** the tunnel and its bridge are updated to their latest versions.
- **Look and feel:** the logo on Home, a redesigned About screen, one-line explanations for TCP mode, MTU and answer size, and updated tutorials on Android and iOS, in English and Persian. The app now runs edge to edge under the status and navigation bars, has a translucent top bar and a capsule menu, and the SOCKS username and password sit behind a toggle so the screen stays tidy. The in-app guide was rewritten in plain words too.
- **iOS on par with Android:** the iOS widget, Live Activity, tutorials and status card now match Android.

### Optimizations

- Uploads are faster and more stable, and no longer stall halfway.
- The tunnel bridge, hev-socks5-tunnel, is updated to its latest version, 2.21.0.
- The Home stats cards now update on their own, so the app feels smoother.
- Diagnostic logs are quieter, and use less storage and battery.

## Screenshots

<p align="center">
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/7.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/8.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/8.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/9.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/9.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/10.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/10.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/11.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/11.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/12.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/12.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/13.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/13.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/14.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/14.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/15.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/15.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/16.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/16.png" width="180"></a>
</p>

## What Unbar is

Unbar is not an ordinary VPN. Instead of connecting directly to a VPN server, the Soar tunnel sends traffic as DNS queries to a dedicated zone on your server, and data comes back inside DNS answers. On the phone, traffic enters the tunnel through the hev-socks5-tunnel bridge. That is why Unbar works where ordinary VPNs fail completely: total internet blackouts, when only DNS is still reachable.

Like any VPN, the server you connect to sees the destinations of your traffic, and the network sees your zone and the volume and timing of your queries — details are in the Privacy section below.

Using Unbar requires a server. You can run your own, or get a config from someone who runs one.

Unbar is a DNS-tunnel VPN client based on Soar, by Break The Barriers. The About screen shows the app version and the Soar core version (v0.2.6).

## Features

- **VPN mode:** all of the phone's traffic goes through the tunnel.
- **SOCKS (proxy) mode:** only apps configured to use the proxy use the tunnel. A local SOCKS proxy runs on `127.0.0.1:1080` (changeable) with optional username and password, hidden behind a toggle in Settings.
- **Status tag:** next to the server name on Home, the real state of the connection is shown: Protected when the tunnel has authenticated, Connecting while it has not, and Traffic blocked when the Kill switch is holding traffic.
- **Resolver scan:** checks DNS resolvers in three stages — DNS and RTT screening, a Soar handshake with every responder, then ranking and saving the verified ones into one pool. Only resolvers that pass the Soar handshake count as healthy; dead ones are replaced automatically. Scan over UDP (default) or UDP + TCP (also keeps TCP-only resolvers); each remembered resolver is tagged UDP, TCP or UDP·TCP. Pause, Resume and Stop at any time.
- **Network test:** in Settings > Connection, checks step by step what gets through on the current network (plain DNS, DNS reaching your server over UDP and TCP, and a real tunnel handshake) and changes nothing. The suggested answer size is the exact step the tunnel reached (48-byte steps from 512 to 1232, for example 1088; a 1232 result suggests Auto, not manual 1232). When it finds settings that work, Use for this network saves that TCP mode and answer size for that network only (up to 16 networks, with Forget); other networks keep your global Settings. The report can be shared (Android) or copied (iOS) without your server's address or key. The network's own DNS servers are tested first and marked "network DNS"; on iOS while connected, the ones seen by the last test on the same network while disconnected are used (addresses only, up to 16 networks), and if there are none yet the app asks you to disconnect and test once.
- **Per-network resolver memory:** healthy resolvers are remembered separately for each mobile carrier and each Wi-Fi network, with the global pool as fallback. No location permission is needed and the Wi-Fi name is never stored.
- **Built-in Iranian resolver list:** in Built-in mode the built-in list of Iranian resolvers is used; in Custom mode only the resolvers you entered are used. CIDR ranges are supported. Before a scan, Custom and Import lists show how many resolvers they give, with a warning when a range wider than /20 is skipped or the list is capped at 5000.
- **Resolver import:** pick a .txt file of single IPs and ranges (CIDR or dash ranges). The app cleans it automatically (Persian digits, stray spaces and text, `:53`, duplicates, nested ranges), sorts it and shows a report of what it fixed. The imported list is stored separately from your Custom list and scanned exactly like it. Max 1 MB.
- **Config import and sharing:** `unbar://` links, pasted JSON, or QR code scanning. Configs can also be exported as a link or QR code; local SOCKS proxy credentials are never included in exports.
- **Subscriptions:** enter an HTTPS subscription link and the server list updates from it automatically. Manually added servers are left untouched. Only HTTPS links are accepted. A subscription link is a bearer credential for your server: anyone who has it can fetch your servers and use the server, so never share it, and rotate the server key if it leaks.
- **Latency test and "Fastest":** each server's latency is measured through the tunnel. The Servers screen has two chips side by side: "Fastest" (off by default) tests your servers on every connect you start and uses the fastest one (turning it on also picks the fastest once, right away), and "Auto switch".
- **Automatic server switch (Auto switch):** the "Auto switch" chip on the Servers screen, on by default. If the connected server stops sending signed answers for about 45 seconds, Unbar reconnects or moves to the fastest other healthy server; a failed server rests for a while. Needs two or more servers.
- **Protection (Always-on VPN and Kill switch):** the Kill switch (on by default, VPN mode only) blocks all traffic if a tunnel that has connected at least once fails without you disconnecting, and reconnects after automatic switching has had its turn, at 5, 10, 20, then every 30 seconds; Home shows "Traffic blocked until reconnected" in orange. On Android, "Always-on VPN" and "Block connections without VPN" can only be turned on or off in the system VPN settings (the Open VPN settings button in Settings > Protection; on Xiaomi, for example: Settings > Connection & sharing > VPN > gear next to Unbar). On iOS, Always-on VPN is an in-app toggle (on by default for new installs; Disconnect turns it off until the next connect), and with the Kill switch off, Home shows "Traffic is not protected" if the VPN stops after an error.
- **Connection sharing (Android only):** a laptop, TV or another phone on your hotspot or Wi-Fi uses Unbar without root: SOCKS5 and HTTP on one port (default 8090), a password always required, and a QR code for Telegram, a socks5 link, or manual setup. Reachable from the local network only.
- **Notification (Android):** the name you gave the server (never its IP) plus live upload and download speeds.
- **Iran geo bypass (on for a fresh install; an existing choice is kept):** when it is on, `.ir` domains, other listed Iranian sites and Iranian IPs connect directly, bypassing the tunnel so domestic sites open faster — which means the network sees the destination, timing and (for non-HTTPS traffic) content of those connections, and your real IP is visible to those sites. If the direct connection fails within 5 seconds, it falls back to the tunnel. The site and IP lists are not bundled: they download while connected with Iran geo bypass on and refresh automatically once a day; Update geo files is also available for a manual refresh (the same section shows their version and last update). A custom bypass list and per-app routing are also supported.
- **TCP mode:** adds a TCP/53 path for every resolver next to UDP. Helps when UDP is blocked, but uses more battery. When off, TCP is used only where UDP fails.
- **Bandwidth limit:** separate upload and download caps (KB/s; 0 means unlimited).
- **Auto MTU and DNS answer size:** both pick the best value automatically; manual values are available if you run into trouble (answer size: Auto, 512 or 1232 bytes, applied on the next connect). On Auto each path starts at 512, tests the middle sizes too, and stays at the largest size that arrives, up to 1232, and while connected the size in use is shown under the chips. Manual 1232 starts and stays at the top size, stepping down only if large answers are dropped.
- **Shared DNS cache:** one cache for VPN and SOCKS mode; if the tunnel drops for a moment, names resolved in the last day still answer.
- **Path diagnostics:** the live state of every resolver path (state, transport, RTT, loss, window, answer limit), with Copy.
- **Live stats:** true wire speed, latency measured through the tunnel, a connection quality score (0–100), active resolver count, today and this-month usage, connection time, session total, and stream count. The status card also shows the server's IP and country.
- **Connection history**; on Android: a Quick Settings tile and a home-screen widget.
- **English and Persian, light and dark "Cloud" themes.**
- **About screen:** app and Soar core versions, the GPL-3.0 license, links to the website, Telegram channel and source code, and a collapsible donation section.
- **Check for update:** check for a newer release from the Settings page. An update APK is verified against its published SHA-256 before install; a download with no published hash, or one whose hash does not match, is refused. On iOS the release page opens in Safari; installing from inside the app is not possible.
- Every setting saves automatically; there is no separate Save button.

## iOS differences

The iOS version uses the same shared Go core and Soar tunnel, and most features are the same; a few differences:

- **Mode switching lives in Settings only:** on iOS the VPN or SOCKS mode is switched from the Settings page; the status card has no mode badge.
- **No connection sharing:** sharing over a hotspot or Wi-Fi is Android only.
- **Always-on VPN is in the app:** on iOS it is a toggle in Settings > Protection (the system's on-demand VPN); in VPN mode IPv6 also goes inside the tunnel, so it cannot leak around it.
- **No per-app routing:** per-app VPN on iOS is only possible with enterprise management.
- **SOCKS mode is secondary:** on iOS, backgrounding limits what other apps can do with a local proxy; VPN is the primary mode.
- **Guide / Tutorials:** the Home page has a Guide accordion; Settings and Servers have Tutorial accordions, as on Android.

## Installation

**Android**

Unbar is available on [F-Droid](https://f-droid.org/packages/com.breakthebarriers.unbar/). Install it from there to get updates automatically, or download the APK from GitHub:

1. Download the latest APK from the [Releases](https://github.com/viahamed/unbar/releases) page. Pick the APK for your device: `arm64-v8a` for most modern phones, `armeabi-v7a` for older 32-bit phones, `x86_64` for Intel-based devices, or `universal`, which works everywhere but is larger.
2. Install it on your phone. Unbar requires Android 5.0 or newer.
3. Add a server (next section) and connect.

Published releases are signed with the project's release key. The F-Droid build is signed with F-Droid's key, so GitHub and F-Droid installs can't update each other; pick one and keep updating from the same source.

**iOS**

The iOS version is currently installed by building from source with Xcode only (see "Building from source"); it is not on the App Store or TestFlight. It requires iOS 14.0 or newer.

## Adding a server

There are three ways to add a server:

**1. Manually** — on the Servers page, tap `+` and enter:

- **Server name:** any name you like.
- **Zone:** the server's dedicated domain, e.g. `t.example.com` — keep it short: every DNS query carries the zone name, so a shorter name leaves more room for data in each query.
- **Server public key:** the server's Ed25519 public key, in Base64.

**2. Import a config** — paste an `unbar://` link or config JSON, or scan a config QR code. Importing shows a confirmation with the server's name, zone, and key fingerprint, and the imported server is never activated automatically.

**3. Subscription** — enter an HTTPS subscription link; the server list is read and updated from that link.

Config format (JSON):

```json
{
  "v": 1,
  "name": "My Server",
  "zone": "t.example.com",
  "pubkey": "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
  "resolverMode": "DISCOVERY",
  "resolvers": [],
  "country": "IR"
}
```

- `pubkey` is the server's Ed25519 public key (Base64; no private key).
- `resolverMode` is either `DISCOVERY` (built-in list and scanning) or `CUSTOM` (only the resolvers in `resolvers`).
- `country` is the country code shown on the status card; when empty, it is guessed from the server's IP.

## Running your own server

To run a server you need:

- A server (VPS) with a public IP.
- A domain with a subdomain delegated to the server (the subdomain's NS records point at the server) — that subdomain is the zone.
- Port 53 (UDP and TCP) open and reachable from the internet.
- An Ed25519 key pair; the private key stays on the server, and only the public key goes into Unbar's config.

The official server setup script, with a step-by-step tutorial, lives in the [unbar-server](https://github.com/viahamed/unbar-server) repo:

```bash
curl -fsSL https://raw.githubusercontent.com/viahamed/unbar-server/latest/install.sh | sudo bash
```

This link never changes and always installs the latest release, and the script updates itself to the latest release every time it runs (SHA-256 verified). After install, `unbar` opens the menu and the Setup wizard walks you through it. Full tutorial: [Step-by-step tutorial](https://github.com/viahamed/unbar-server#tutorial).

## Settings

- **Connection:** VPN or SOCKS mode, TCP mode, MTU, DNS answer size, Network test; on iOS the mode is switched from Settings only.
- **Protection:** on Android an Always-on VPN row (a button that opens the system VPN settings) and a Kill switch toggle; on iOS an Always-on VPN toggle and a Kill switch toggle.
- **Resolvers:** Built-in, Custom or Import (.txt file) mode, custom resolver list, scan over UDP or UDP + TCP, resolver scan, remembered healthy resolvers (per network, with transport tags).
- **Local SOCKS proxy:** port, username and password (optional).
- **Share connection (Android only):** on/off, port, username, password and QR code.
- **Bandwidth limit:** upload and download caps.
- **Routing:** Iran geo bypass, custom bypass list, per-app routing.
- **Appearance & language:** English / Persian / System; Light / Dark / System.
- **System & diagnostics:** speeds in notification, notification permission, battery optimization exemption, diagnostic logs (optional), view logs, connection history, path diagnostics.
- **Update:** check for a new version from the Settings page (on iOS the release page opens in Safari).

Connection changes apply on the next connect.

## Privacy

- **No account:** Unbar has no sign-up, no login, no user ID.
- **No built-in server:** Unbar ships with no server; you only connect to a server you added yourself.
- **No tracking:** the app contains no analytics, advertising, or crash-reporting SDKs, and sends no data to the app's author.
- **Diagnostic logs** are off by default and stored only on your phone.
- **The server sees your destinations:** like any VPN, the server you connect to sees the final destinations of your traffic. Only connect to a server whose operator you trust.
- **The network sees your zone and the volume/timing of your queries:** the DNS tunnel carries traffic as DNS queries to your server's zone; anyone watching the network sees the zone name and how many queries you make and when, even though they cannot see inside the tunnel.
- **Iran geo bypass:** on for a fresh install, and your previous choice is not changed. When it is on, Iranian sites connect directly and your real IP is visible to them; turn it off to send everything through the tunnel.
- **The app's own traffic:** while the tunnel is connected, the update check and subscription refreshes go through the tunnel, so GitHub and the subscription host see your server's IP, not yours; if they fail while connected they are not retried outside the tunnel. While disconnected they go out directly. The APK download and resolver scans always go out directly (on Android the app is excluded from its own VPN so the tunnel's DNS queries don't loop back through TUN).
- **Networks stored as hashes, no backups:** per-network resolver memory names a network only by a keyed hash made on your phone, never by its carrier code, gateway or Wi-Fi name, and nothing of Unbar's is included in Android backups or a transfer to a new phone.
- **Connection sharing is off by default:** if you turn it on, only devices on your hotspot or Wi-Fi can reach it, with a password; anyone you give the password or QR code to can use your server through your phone.
- **A subscription link is a bearer credential:** anyone who has your subscription link can fetch your servers and use the server. Never publish it; if it leaks, rotate the server key.
- **Permissions:** internet and network state (for the tunnel), camera (only to scan config QR codes), foreground service (to keep the tunnel alive), notifications (to show connection status), battery optimization exemption (optional, for connection stability), viewing installed apps (only for per-app routing).
- The server country tag and latency measurement only run while you are connected, and through the tunnel.
- A subscription link is only fetched from the address you entered yourself.

Your traffic only passes through a server you chose; get a server from a source you trust.

## Building from source

### Android

Requirements:

- JDK 17 and the Android SDK (API 35).
- Go 1.26 or newer.
- Android NDK 27.2.12479018.
- gomobile.

The shared Go core uses the Soar module, vendored under `third_party/soar`; the hev-socks5-tunnel bridge lives in `android/app/src/main/cpp/hev-socks5-tunnel-src`.

Steps:

```sh
git clone https://github.com/viahamed/unbar.git
cd unbar

# Build the shared (Go) core as an .aar
cd core
go install golang.org/x/mobile/cmd/gomobile@v0.0.0-20261011034528-197770444867
gomobile init
gomobile bind -androidapi 21 -target android/arm64,android/arm,android/amd64 \
  -o ../android/app/libs/unbar-core.aar .

# Build the APK
cd ../android
./gradlew assembleDebug
```

The APK is built at `android/app/build/outputs/apk/debug/app-universal-debug.apk`.

Minimum Android version is 5.0 (API 21); target is API 35. Release builds are signed in CI with the project's release key; the signing key is not in the repo.

### iOS

Requirements: macOS with Xcode installed, Go 1.26 or newer, gomobile. The shared core is the same `core`, built with gomobile as an `.xcframework`:

```sh
# From the repo root, on macOS with Xcode installed:
gomobile bind -target ios -o ios/UnbarCore.xcframework ./core
cd ios
xcodebuild -project Unbar.xcodeproj -scheme Unbar \
  -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO build
```

The Xcode project is generated with `tools/generate_project.py`; re-run that script after adding or removing files. Minimum iOS version is 14.0.

## Contributing

Bug reports and pull requests are welcome. For larger changes, please open an issue first.

## License

Unbar is free software, licensed under the GNU General Public License v3.0
(GPL-3.0). You may use, study, share, and modify it under the terms of that
license. "Unbar" and "Break The Barriers" names and logos are trademarks of
Break The Barriers. Full text in LICENSE. Vendored components (Soar and
hev-socks5-tunnel) keep their own licenses — see THIRD_PARTY.md.

## Third-party notices

This repo vendors two components: the Soar tunnel (`third_party/soar`) and the hev-socks5-tunnel bridge (`android/app/src/main/cpp/hev-socks5-tunnel-src`). Their licenses are listed in [THIRD_PARTY.md](THIRD_PARTY.md). The Iran IP ranges and domain list used by Iran geo bypass come from [FDeghy/Iran-v2ray-rules](https://github.com/FDeghy/Iran-v2ray-rules) (GPL-3.0). They are not bundled: the app downloads them while connected with Iran geo bypass on, refreshes them automatically once a day, and also offers the manual "Update geo files" button.

## Support Unbar

Unbar is free and open source, with no ads and no subscriptions. It exists for one reason: to keep a line open over DNS when the internet is filtered, or shut down entirely. If Unbar stood by you on a hard day, your support covers the infrastructure, testing and development that keep that line open for the next person.

Addresses (on these networks only):

- **USDT (BEP20):** `0x46f872b46BFa471607ad0F0042bdFFCB2B9c702b`
- **TON:** `UQBdKaKX61k56IaJMbjTTMvXd7fskpbJnzGUPlQAyZT6RJn5`
