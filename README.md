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

**آنبار™** یک کلاینت VPN تونل DNS برای اندروید است، بر پایهٔ [**Soar**](https://github.com/getlantern/soar)، از **Break The Barriers**.

> ساخته‌شده برای قطعی‌های کامل اینترنت،
> زمانی که DNS تنها راه خروج است.

آنبار ترافیک اینترنت شما را داخل کوئری‌های DNS جاسازی می‌کند و از طریق سرور خودتان عبور می‌دهد؛ بنابراین وقتی دسترسی مستقیم به اینترنت قطع شده اما DNS هنوز جواب می‌دهد، اتصال برقرار می‌ماند. آنبار هیچ سرور پیش‌فرضی ندارد و بدون سرور شما کار نمی‌کند — سرور را خودتان اضافه می‌کنید.

<p align="center">
  <a href="https://github.com/viahamed/unbar/releases/latest"><img src="assets/badges/get-it-on-github.png" alt="Get it on GitHub" height="80"></a>
  <a href="https://f-droid.org/packages/com.breakthebarriers.unbar/"><img src="assets/badges/get-it-on-fdroid.png" alt="Get it on F-Droid" height="80"></a>
</p>

- وب‌سایت: [unbar.cc](https://unbar.cc).
- کانال تلگرام: [@Unbarapp](https://t.me/Unbarapp).
- نسخهٔ فعلی: **1.1.3** (اندروید).
- این ریپو فقط نسخهٔ اندروید است. ریپوهای دیگر آنبار: [ویندوز](https://github.com/viahamed/unbar-windows)، [iOS](https://github.com/viahamed/unbar-ios)، [داشبورد لینوکس](https://github.com/viahamed/Unbar-dashboard) و [راه‌اندازی سرور](https://github.com/viahamed/unbar-server).

### تازه‌های 1.1.3

- **TalkBack دوباره کار می‌کند:** از ۱٫۱٫۱ صفحهٔ برنامه برای TalkBack و صفحه‌خوان‌های دیگر خالی دیده می‌شد، چون راهنمای بسته‌شده هنوز از دید دسترس‌پذیری کل برنامه را می‌پوشاند. حالا همه‌چیز دوباره خوانده می‌شود و یک تست اضافه شد تا این مشکل بی‌صدا برنگردد.
- **صفحهٔ شروع:** لایهٔ محوشدن صفحهٔ شروع بعد از باز شدن برنامه برداشته می‌شود.
- هستهٔ Soar همان v0.2.7 است و با سرورهای فعلی‌تان کار می‌کند.

### تازه‌های 1.1.2

- **هستهٔ Soar ‏v0.2.7:** پایداری بیشتر سمت سرور؛ سرورهای شلوغ اتصال‌های تازه را سریع‌تر می‌پذیرند. پروتکل تغییری نکرده و ۱٫۱٫۲ با سرورهای فعلی‌تان کار می‌کند.
- **رفع کرش:** اپ دیگر با باز شدن پنجرهٔ «به‌روزرسانی موجود است» در صفحهٔ درباره یا پنجرهٔ بازیابی در پشتیبان‌گیری بسته نمی‌شود (همان رفع ۱٫۱٫۱ که در این نسخه هم هست).

### تازه‌های 1.1.1

۱٫۱٫۱ یک به‌روزرسانی دسترس‌پذیری است.

- **پشتیبانی کامل از TalkBack:** هر دکمه، سوییچ، کارت و کاشی تنظیمات سریع با نام و وضعیتش خوانده می‌شود؛ سرعت‌ها و مدت‌ها به‌جای «1.2 MB/s» با کلمه خوانده می‌شوند («۱٫۲ مگابایت در ثانیه»)، پنجره‌ها، خطاها و تغییر وضعیت اتصال اعلام می‌شوند و هر صفحه سرتیتر خودش را دارد. ظاهر اپ با این کار تغییری نکرده است.
- **پوستهٔ کنتراست بالا:** پوستهٔ چهارم در تنظیمات > ظاهر و زبان: پس‌زمینهٔ سفید، متن کاملاً مشکی، دورخط مشکی روی کارت‌ها، نوارها و دکمه‌ها و آبی لوگو برای کارها. رنگ‌های سفارشی در این پوسته کنار گذاشته می‌شوند و ویجت هم از آن پیروی می‌کند.
- **لوگو در نوار بالا:** سرورها و تنظیمات به‌جای عنوان صفحه لوگوی آنبار را نشان می‌دهند و آیکون راهنما کنار آن است؛ صفحهٔ درباره فقط دکمهٔ «حمایت از آنبار» را دارد. نام صفحه برای صفحه‌خوان سر جایش می‌ماند.
- **نوارهای نیمه‌شفاف هنگام اسکرول:** هنگام اسکرول، نوار بالا و نوار پایین نیمه‌شفاف می‌شوند و کمی بعد از توقف کامل برمی‌گردند؛ در صفحه‌ای که اسکرول نمی‌شود همیشه کامل می‌مانند. نوار پایین حالا ۲۴۰×۴۸ و هم‌قد کپسول‌های بالاست.
- **سایفون: «سریع‌ترین»:** خروجی پیش‌فرض حالا «سریع‌ترین» نام دارد و فلش داخل برچسب کشور است؛ اگر کشور انتخابی از فهرست حذف شود، سایفون به «سریع‌ترین» برمی‌گردد.
- **رنگ‌های دقیق لوگو:** آبی و نارنجی اپ در تم روشن و تیره دقیقاً همان رنگ‌های لوگو هستند.
- **راهنمای به‌روز:** راهنمای داخل اپ با همهٔ این تغییرها هماهنگ شده است.

### تازه‌های 1.1.0

- **سایفون داخل آنبار (پیش‌فرض خاموش):** وقتی آن را روشن می‌کنید، ترافیک از داخل تونل آنبار به سایفون می‌رسد و از کشور دیگری بیرون می‌رود؛ «خودکار (سریع‌ترین)» پیش‌فرض است یا کشور خروجی را خودتان انتخاب می‌کنید. سوییچ و کشور در پایین کارت اتصال صفحهٔ خانه هم هستند و با «نمایش در صفحهٔ اصلی» در تنظیمات (پیش‌فرض روشن) پنهان می‌شوند. تا سایفون وصل نشود ترافیک نگه داشته می‌شود و بدون آن بیرون نمی‌رود. اپراتور همچنان فقط کوئری‌های DNS به zone سرور شما را می‌بیند؛ سرور آنبار اتصال به سایفون را می‌بیند، نه مقصدهای شما را، و سایفون مقصدهای ترافیک را می‌بیند. فهرست کشورها خودکار به‌روز می‌شود و کشوری که سرور قابل استفاده ندارد پنهان می‌ماند. سایت‌های ایرانی با «عبور مستقیم ایران» همچنان مستقیم باز می‌شوند. اتصال دیرتر برقرار می‌شود و سرعت می‌تواند کمتر شود؛ وقتی خاموش است، آنبار دقیقاً مثل قبل کار می‌کند.
- **ریزالورهای داخلی بیشتر و رتبه‌بندی یکجا:** فهرست داخلی ۲٬۶۳۵ ریزالور دارد (۲٬۴۵۲ ریزالور ایرانی و ۱۸۳ ریزالور عمومی) و همه با هم بر اساس اتلاف و سرعت رتبه‌بندی می‌شوند، بدون سهمیهٔ رزروشده. اسکن دستی همهٔ ۲٬۶۳۵ ریزالور را بررسی می‌کند و حداکثر ۹۶ ریزالور سالم در استخر ذخیره می‌شود. قاب ریزالورها بعد از اسکن در همهٔ حالت‌ها باز می‌ماند.
- **تست شبکه کامل‌تر:** پاسخ‌های DNS جعلی و دسترسی مستقیم به اینترنت (TCP/443) را هم بررسی می‌کند.
- **اتصال سریع‌تر و باتری کمتر:** اتصال سریع‌تر برقرار می‌شود و وقتی صفحه خاموش و اتصال بیکار است، فاصلهٔ بررسی تا ۳۰ ثانیه بیشتر می‌شود.
- **اشتراک و لاگ امن‌تر:** کارت «اشتراک» تاشو شد، فیلدهای نام کاربری و رمز SOCKS بی‌درنگ باز می‌شوند و در کپی و اشتراک‌گذاری لاگ، اعتبارها و لینک‌های اشتراک پاک می‌شوند.

### تغییرات و بهبودها

- ترتیب تنظیمات و راهنما: اتصال، ریزالورها، سایفون، مسیریابی، محافظت، پراکسی SOCKS محلی، اشتراک‌گذاری اتصال، محدودیت پهنای باند، ظاهر و زبان، پشتیبان‌گیری، سیستم و عیب‌یابی.
- دیالوگ‌ها فشرده‌تر شدند و چیپ‌ها، سوییچ‌ها و فلش کارت‌ها انیمیشن فشردن فنری یکدستی دارند.
- صفحهٔ «درباره» نسخه و لایسنس را در دو چیپ نشان می‌دهد: «برنامه · سایفون · GPL-3.0» و «Soar · Apache-2.0».

## اسکرین‌شات‌ها

<p align="center">
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/01.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/01.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/02.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/02.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/03.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/03.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/04.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/04.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/05.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/05.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/06.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/06.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/07.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/07.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/08.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/08.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/09.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/09.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/10.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/10.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/11.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/11.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/12.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/12.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/13.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/13.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/14.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/14.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/15.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/15.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/16.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/16.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/17.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/17.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/18.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/18.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/19.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/19.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/20.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/20.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/21.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/21.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/22.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/22.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/23.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/23.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/24.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/24.png" width="180"></a>
  <a href="fastlane/metadata/android/fa/images/phoneScreenshots/25.png"><img src="fastlane/metadata/android/fa/images/phoneScreenshots/25.png" width="180"></a>
</p>

## آنبار چیست

آنبار یک VPN معمولی نیست. به‌جای اتصال مستقیم به یک سرور VPN، تونل Soar ترافیک را به‌صورت کوئری‌های DNS به یک zone (دامنهٔ) اختصاصی روی سرور شما می‌فرستد و داده‌ها در پاسخ‌های DNS برمی‌گردند. در گوشی، ترافیک از طریق پل hev-socks5-tunnel وارد تونل می‌شود. به همین دلیل آنبار در شرایطی کار می‌کند که VPNهای معمولی کاملاً از کار می‌افتند: قطعی کامل اینترنت، وقتی فقط DNS باز است.

مثل هر VPN، سروری که به آن وصل می‌شوید مقصدهای ترافیک شما را می‌بیند، و شبکه zone شما و حجم و زمان کوئری‌ها را می‌بیند — جزئیات در بخش «حریم خصوصی» پایین است.

برای استفاده از آنبار به یک سرور نیاز دارید. سرور را می‌توانید خودتان راه بیندازید یا از کسی که سرور دارد، کانفیگ بگیرید.

آنبار یک کلاینت VPN تونل DNS بر پایهٔ Soar است، از Break The Barriers. صفحهٔ «درباره»ٔ برنامه نسخهٔ برنامه و نسخهٔ هستهٔ Soar ‏(v0.2.7) را نشان می‌دهد.

## ویژگی‌ها

- **حالت VPN:** همهٔ ترافیک گوشی از تونل عبور می‌کند.
- **حالت SOCKS (پراکسی):** فقط برنامه‌هایی که پراکسی را تنظیم کرده‌اند از تونل استفاده می‌کنند. پراکسی SOCKS محلی روی `127.0.0.1:1080` (قابل تغییر) اجرا می‌شود و نام کاربری و رمز اختیاری دارد که پشت یک کلید در تنظیمات پنهان شده‌اند.
- **نوار پایین و راهنما:** «خانه»، «سرورها»، «تنظیمات» و «درباره» در نوار پایینی هستند که همیشه سر جایش می‌ماند؛ روی هر کدام بزنید یا با کشیدن به چپ و راست صفحه را عوض کنید. آیکن کتاب در نوار بالا راهنمای همان صفحه (خانه، سرورها یا تنظیمات) را باز می‌کند.
- **صفحهٔ خانهٔ فشرده:** کارت وضعیت با دکمهٔ اتصال/قطع و کشور و IP سرور در یک برچسب و ردیف سایفون در پایین کارت (سوییچ و کشور خروجی؛ با سایفون روشن، کشور و IP خروجی سایفون دیده می‌شود)، و زیرش کارت‌های کوچک سرعت، تأخیر، کیفیت اتصال، ریزالورهای فعال (با دکمهٔ اسکن)، مصرف امروز، مجموع نشست، زمان اتصال و جریان‌ها.
- **برچسب وضعیت:** کنار نام سرور در صفحهٔ خانه، وضعیت واقعی اتصال دیده می‌شود: «محافظت‌شده» وقتی تونل احراز هویت شده، «در حال اتصال» وقتی هنوز وصل نشده، و «ترافیک مسدود است» وقتی Kill switch ترافیک را مسدود کرده است.
- **سایفون (پیش‌فرض خاموش):** خروجی از کشور دیگر، از داخل تونل آنبار؛ «سریع‌ترین» پیش‌فرض است یا کشور را خودتان انتخاب می‌کنید. تا سایفون وصل نشود ترافیک نگه داشته می‌شود. فهرست کشورها خودکار به‌روز می‌شود و کشور بدون سرور قابل استفاده پنهان می‌ماند. سوییچ و کشور در صفحهٔ خانه هم هستند و با «نمایش در صفحهٔ اصلی» پنهان می‌شوند.
- **اسکن ریزالورها:** ریزالورهای DNS را در سه مرحله بررسی می‌کند — غربال DNS و RTT، هندشیک Soar روی جواب‌دهنده‌ها، و رتبه‌بندی و ذخیرهٔ موارد تأییدشده در یک استخر. فقط ریزالورهایی که هندشیک Soar را با موفقیت پشت سر بگذارند «سالم» محسوب می‌شوند؛ ریزالورهای ازکارافتاده به‌صورت خودکار جایگزین می‌شوند. اسکن روی UDP (پیش‌فرض) یا UDP + TCP (ریزالورهای فقط-TCP را هم نگه می‌دارد)؛ کنار هر ریزالور ذخیره‌شده برچسب UDP، ‏TCP یا UDP·TCP دیده می‌شود. مکث، ادامه و توقف در هر لحظه؛ در صفحهٔ خانه دکمهٔ اسکن حین اسکن به «توقف» تبدیل می‌شود. فهرست داخلی به ترتیب تصادفی سنجیده می‌شود، پس حتی اسکن کوتاه هم به ریزالورهای همهٔ اپراتورها می‌رسد. اسکن دستی همهٔ ۲٬۶۳۵ ریزالور داخلی را بررسی می‌کند؛ ریزالورهای ایرانی و عمومی با هم بر اساس اتلاف و سرعت رتبه‌بندی می‌شوند و حداکثر ۹۶ ریزالور سالم در استخر می‌ماند. قاب ریزالورها بعد از اسکن باز می‌ماند.
- **تست شبکه:** در تنظیمات > اتصال، قدم‌به‌قدم بررسی می‌کند روی شبکهٔ فعلی چه چیزی رد می‌شود (DNS معمولی و پاسخ‌های جعلی آن، اینترنت مستقیم با TCP/443، رسیدن DNS به سرور از UDP و TCP، و دست‌دهی واقعی تونل) و چیزی را تغییر نمی‌دهد. اگر تنظیماتی پیدا کند که کار می‌کند، اندازهٔ پاسخ پیشنهادی دقیقاً همان پله‌ای است که تونل به آن رسید (پله‌های ۴۸ بایتی از ۵۱۲ تا ۱۲۳۲، مثلاً ۱۰۸۸؛ نتیجهٔ ۱۲۳۲ یعنی پیشنهاد «خودکار»، نه ۱۲۳۲ دستی). با «استفاده برای این شبکه» حالت TCP و اندازهٔ پاسخ فقط برای همان شبکه ذخیره می‌شود (حداکثر ۱۶ شبکه، با «فراموش کن»)؛ شبکه‌های دیگر همان تنظیمات عمومی را دارند. گزارش بدون آدرس و کلید سرور هم‌رسانی می‌شود. DNSهای خود شبکه اول تست می‌شوند و با برچسب «DNS شبکه» مشخص‌اند.
- **حافظهٔ ریزالور برای هر شبکه:** ریزالورهای سالم برای هر اپراتور موبایل و هر وای‌فای جدا به خاطر سپرده می‌شوند و استخر کلی پشتیبان است. دسترسی موقعیت مکانی لازم نیست و نام وای‌فای هرگز ذخیره نمی‌شود.
- **چهار حالت ریزالور:** **داخلی** از فهرست همراه برنامه با ۲٬۶۳۵ ریزالور استفاده می‌کند (۲٬۴۵۲ ریزالور ایرانی در `core/ir-resolvers.txt` و ۱۸۳ ریزالور عمومی در `core/public-resolvers.txt`، همه با هم رتبه‌بندی‌شده)؛ **سفارشی** فقط ریزالورهایی را به کار می‌برد که خودتان وارد کرده‌اید (با پشتیبانی از رنج CIDR)؛ **وارد کردن** از فهرستی استفاده می‌کند که از فایل ‎.txt‎ بارگذاری شده؛ و **شبکه** فقط DNSهای وای‌فای یا شبکهٔ موبایلی را به کار می‌برد که به آن وصل هستید (IPv4 و IPv6)، آن‌ها را مثل هر فهرست دیگری اسکن می‌کند، جواب‌دهنده‌ها را در فهرستی جدا برای هر شبکه نگه می‌دارد و هیچ‌وقت به فهرست داخلی برنمی‌گردد. سه حالت داخلی، سفارشی و وارد کردن دیگر DNS شبکه را خودشان اضافه نمی‌کنند؛ برای استفاده از آن، «شبکه» را انتخاب کنید یا آن را در «سفارشی» وارد کنید. پیش از اسکن، لیست سفارشی و واردشده نشان می‌دهد چند ریزالور می‌دهد و اگر رنجی بزرگ‌تر از ‎/20‎ کنار برود یا لیست به ۵۰۰۰ محدود شود، هشدار می‌دهد.
- **وارد کردن لیست ریزالور (Import):** یک فایل ‎.txt‎ با آی‌پی تکی و رنج (CIDR یا خط‌تیره‌دار) انتخاب کنید. برنامه لیست را خودکار تمیز می‌کند (عدد فارسی، فاصله و متن اضافه، ‎:53‎، تکراری‌ها، رنج‌های تودرتو)، مرتب می‌کند و گزارش اصلاحات را نشان می‌دهد. این لیست جدا از لیست سفارشی ذخیره می‌شود و دقیقاً مثل آن اسکن می‌شود. حداکثر ۱ مگابایت.
- **ایمپورت و اشتراک‌گذاری کانفیگ:** لینک `unbar://`، فایل JSON، یا اسکن کد QR؛ هر سرور یا اشتراک تازه اول با zone و اثر انگشت کلید نشان داده می‌شود و بعد از تأیید اضافه می‌شود. خروجی کانفیگ هم به‌صورت لینک یا QR صادر می‌شود؛ رمز پراکسی SOCKS محلی هرگز در خروجی قرار نمی‌گیرد.
- **اشتراک (Subscription):** کارت اشتراک در صفحهٔ سرورها تاشو است. با وارد کردن یک لینک HTTPS، لیست سرورها به‌صورت خودکار از آن لینک به‌روز می‌شود. سرورهایی که دستی اضافه کرده‌اید دست نمی‌خورند. فقط لینک‌های HTTPS پذیرفته می‌شوند. لینک اشتراک اعتبار ورود به سرور است: هر کس آن را داشته باشد می‌تواند از سرور شما استفاده کند، پس آن را با کسی به اشتراک نگذارید و اگر لو رفت کلید سرور را بچرخانید.
- **تست تأخیر و «انتخاب سریع‌ترین»:** تأخیر هر سرور از داخل تونل اندازه‌گیری می‌شود. در صفحهٔ سرورها دو دکمه کنار هم هست: «انتخاب سریع‌ترین» (پیش‌فرض خاموش) که هر بار که خودتان وصل می‌شوید سرورها را تست می‌کند و سریع‌ترین را به کار می‌برد (روشن کردنش همان لحظه هم یک بار سریع‌ترین را انتخاب می‌کند)، و «تعویض خودکار». این دو مستقل از هم کار می‌کنند و وقتی «انتخاب سریع‌ترین» خاموش است، سرور انتخابی شما خودکار عوض نمی‌شود.
- **تعویض خودکار سرور (Auto switch):** دکمهٔ «تعویض خودکار» در صفحهٔ سرورها، از 1.0.8 پیش‌فرض خاموش. اگر سرور متصل حدود ۴۵ ثانیه پاسخ امضاشده ندهد، آنبار دوباره وصل می‌شود یا به سریع‌ترین سرور سالم دیگر می‌رود؛ سرور ازکارافتاده مدتی کنار گذاشته می‌شود. به دو سرور یا بیشتر نیاز دارد.
- **محافظت (VPN همیشه روشن و Kill switch):** Kill switch (پیش‌فرض روشن، فقط حالت VPN) اگر تونلی که دست‌کم یک بار وصل شده بدون قطع شما از کار بیفتد، همهٔ ترافیک را مسدود می‌کند و بعد از تعویض خودکار، با فاصلهٔ ۵، ۱۰، ۲۰ و سپس هر ۳۰ ثانیه دوباره وصل می‌شود؛ صفحهٔ خانه با رنگ نارنجی «ترافیک مسدود است تا اتصال برقرار شود» را نشان می‌دهد. «VPN همیشه روشن» و «مسدود کردن اتصال‌های بدون VPN» فقط در تنظیمات VPN خود سیستم روشن و خاموش می‌شوند (دکمهٔ «باز کردن تنظیمات VPN» در تنظیمات > محافظت؛ مثلاً در شیائومی: تنظیمات > اتصال و اشتراک‌گذاری > VPN > چرخ‌دنده کنار آنبار).
- **اشتراک اتصال:** لپ‌تاپ، تلویزیون یا گوشی دیگری روی هات‌اسپات یا Wi‑Fi شما بدون روت از آنبار استفاده می‌کند: SOCKS5 و HTTP روی یک پورت (پیش‌فرض 8090)، نام کاربری و رمز به‌طور پیش‌فرض لازم (گزینهٔ «نام کاربری و رمز عبور لازم باشد»؛ اگر خاموشش کنید هر کسی روی آن شبکه از اتصال شما استفاده می‌کند و تنظیمات تا وقتی خاموش است هشدار می‌دهد)، و کد QR برای تلگرام، لینک socks5 یا تنظیم دستی. فقط از شبکهٔ محلی در دسترس است.
- **اعلان:** نام سروری که خودتان داده‌اید (هرگز IP) و سرعت زندهٔ آپلود و دانلود.
- **عبور مستقیم ایران (در نصب تازه روشن؛ انتخاب قبلی حفظ می‌شود):** وقتی روشن باشد، دامنه‌های `.ir`، دیگر سایت‌های ایرانیِ فهرست و IPهای ایران مستقیم وصل می‌شوند و از تونل رد نمی‌شوند تا سایت‌های داخلی سریع‌تر باز شوند — یعنی شبکه مقصد، زمان و (برای ترافیک غیر-HTTPS) محتوای آن اتصال‌ها را می‌بیند و IP واقعی شما برای آن سایت‌ها آشکار می‌شود. اگر اتصال مستقیم در ۵ ثانیه جواب ندهد، به تونل برمی‌گردد. فهرست سایت‌ها و IPها همراه اپ نیست: وقتی عبور مستقیم ایران روشن و اتصال برقرار است از داخل تونل دانلود و وقتی یک روز از عمرش بگذرد خودکار به‌روز می‌شود؛ دکمهٔ «به‌روزرسانی فایل‌های جغرافیایی» هم برای به‌روزرسانی دستی هست (نسخه و تاریخ آخرین به‌روزرسانی در همان بخش دیده می‌شود). لیست عبور سفارشی و مسیریابی به‌ازای هر برنامه هم پشتیبانی می‌شود.
- **حالت TCP:** برای هر ریزالور کنار UDP یک مسیر TCP/53 هم اضافه می‌کند؛ وقتی UDP مسدود است کمک می‌کند، ولی باتری بیشتری مصرف می‌کند. در حالت خاموش، TCP فقط جایی به کار می‌رود که UDP جواب ندهد.
- **محدودیت پهنای باند:** سقف جداگانه برای آپلود و دانلود (کیلوبایت/ثانیه؛ صفر یعنی نامحدود).
- **MTU خودکار:** با شبکهٔ واقعی شما (بین ۱۲۸۰ و ۱۵۰۰) هماهنگ می‌شود و هنگام اتصال VPN مقدار در حال استفاده را نشان می‌دهد؛ تغییر با اتصال بعدی اعمال می‌شود.
- **اندازهٔ جواب DNS:** خودکار، ۵۱۲ یا ۱۲۳۲ بایت (با اتصال بعدی اعمال می‌شود). در حالت خودکار هر مسیر از ۵۱۲ شروع می‌کند، اندازه‌های میانی را هم می‌سنجد و روی بزرگ‌ترین اندازه‌ای که واقعاً عبور می‌کند می‌ماند، تا ۱۲۳۲؛ در حالت وصل فقط اندازهٔ ثابت‌شده زیر گزینه‌ها دیده می‌شود. گزینهٔ دستی ۱۲۳۲ از همان ابتدا روی بالاترین اندازه می‌ماند و فقط اگر جواب‌های بزرگ حذف شوند پله‌ای پایین می‌آید.
- **کش مشترک DNS:** یک کش برای حالت VPN و SOCKS؛ اگر تونل لحظه‌ای قطع شود، نام‌هایی که در یک روز گذشته پیدا شده‌اند همچنان جواب می‌گیرند.
- **عیب‌یابی مسیرها:** وضعیت زندهٔ هر مسیر ریزالور (وضعیت، انتقال، RTT، اتلاف، پنجره، سقف پاسخ) با دکمهٔ کپی.
- **آمار زنده:** سرعت واقعی روی سیم، تأخیر از داخل تونل، کیفیت اتصال با پنج نوار، تعداد ریزالورهای فعال، مصرف امروز و این ماه، زمان اتصال، مجموع نشست و جریان‌های در حال استفاده از ۲۵۶. در حالت وصل، کارت وضعیت نام کامل کشور و IP سرور را نشان می‌دهد.
- **پشتیبان‌گیری و بازیابی:** سرورها، اشتراک‌ها، فهرست ریزالورها و تنظیمات در یک فایل.
- **سابقهٔ اتصال**؛ در اندروید: کاشی تنظیمات سریع، ویجت ۲×۱ صفحهٔ اصلی و میان‌برهای برنامه.
- **فارسی و انگلیسی با فونت‌های وزیرمتن و Inter؛ پوستهٔ روشن، تیره یا کنتراست بالا با آبی و نارنجی لوگو یا رنگ‌های دلخواه شما.**
- **دسترس‌پذیری:** پشتیبانی کامل از TalkBack؛ هر دکمه، سوییچ و کارت با نام و وضعیتش خوانده می‌شود.
- **صفحهٔ شروع:** با تم انتخابی شما باز می‌شود و لوگو نرم به جای خودش در بالای صفحهٔ خانه می‌رود.
- **صفحهٔ «درباره»:** کارتی با طراحی تازه که نسخهٔ برنامه و هستهٔ Soar ‏(v0.2.7) را نشان می‌دهد، لینک وب‌سایت، کانال تلگرام و کد منبع، و دکمهٔ «حمایت از آنبار» در بالای صفحه که کارتی با آدرس‌های کمک مالی باز می‌کند. نسخه و لایسنس در دو چیپ دیده می‌شود: «برنامه · سایفون · GPL-3.0» و «Soar · Apache-2.0».
- **لاگ و گزارش کرش:** لاگ‌های عیب‌یابی (پیش‌فرض خاموش) ۱۰۰۰ خط آخر را نگه می‌دارند و کپی و اشتراک‌گذاری می‌شوند؛ هنگام کپی و اشتراک‌گذاری، اعتبارها و لینک‌های اشتراک از لاگ پاک می‌شوند. اگر برنامه یا هسته‌اش کرش کند، گزارش روی گوشی ذخیره می‌شود و دفعهٔ بعد یک بار با دکمه‌های کپی و اشتراک‌گذاری نشان داده می‌شود؛ هیچ چیزی خودکار فرستاده نمی‌شود.
- **بررسی به‌روزرسانی:** از صفحهٔ تنظیمات می‌توانید بررسی کنید نسخهٔ جدیدی منتشر شده یا نه. وقتی دانلود تمام شد، APK با هش SHA-256 منتشرشده بررسی می‌شود و نصب‌کنندهٔ اندروید خودش باز می‌شود؛ اگر هش منتشرشده نباشد یا با فایل نخواند، نصب رد می‌شود.
- همهٔ تنظیمات به‌صورت خودکار ذخیره می‌شوند؛ دکمهٔ ذخیرهٔ جداگانه‌ای وجود ندارد.


## نصب

**اندروید**

آنبار در [F-Droid](https://f-droid.org/packages/com.breakthebarriers.unbar/) منتشر شده است. می‌توانید از آنجا نصب کنید و به‌روزرسانی‌ها را خودکار بگیرید، یا APK را از گیت‌هاب بگیرید:

1. از صفحهٔ [Releases](https://github.com/viahamed/unbar/releases) آخرین فایل APK را دانلود کنید. فایل مناسب گوشی‌تان را بگیرید: `arm64-v8a` برای بیشتر گوشی‌های جدید، `armeabi-v7a` برای گوشی‌های قدیمی‌تر ۳۲ بیتی، یا `universal` که روی همهٔ گوشی‌های ARM کار می‌کند ولی بزرگ‌تر است.
2. آن را روی گوشی نصب کنید. آنبار به اندروید ۵٫۰ یا جدیدتر نیاز دارد.
3. یک سرور اضافه کنید (بخش بعد) و وصل شوید.

فایل‌های نسخهٔ 1.1.3 ‏([صفحهٔ ریلیز](https://github.com/viahamed/unbar/releases/tag/v1.1.3)):

| فایل | مناسب برای | حجم (بایت) | SHA-256 |
|---|---|---:|---|
| `Unbar-1.1.3-universal.apk` | نمی‌دانید کدام؟ همین را بگیرید | 23,929,653 | `d2c344582405dd6f69d35aa65f49dfa578659f6aa1c8890e6162f7cdb6040f4e` |
| `Unbar-1.1.3-arm64-v8a.apk` | بیشتر گوشی‌های جدید | 14,281,181 | `a1790d288aba25e51bf0f5aeedbb9874e2ea902994eef84bfd0cde5dcda22daf` |
| `Unbar-1.1.3-armeabi-v7a.apk` | گوشی‌های قدیمی‌تر ۳۲ بیتی | 14,754,089 | `2f7e3cf7569fc6a5e9b319e49ea6ca6493bb90580bbc81e3ff3f9c986a6783ae` |

هش SHA-256 هر فایل در صفحهٔ ریلیز منتشر می‌شود. از نسخهٔ 1.0.7 فایل x86_64 منتشر نمی‌شود؛ روی شبیه‌ساز x86 همان نسخهٔ 1.0.6 را نگه دارید. نسخهٔ 1.1.3 با همان کلید نسخه‌های قبلی امضا شده و مستقیم روی آن‌ها نصب می‌شود؛ تنظیمات و سرورهایتان سر جایشان می‌مانند.

نسخه‌های منتشرشده با کلید ریلیز پروژه امضا می‌شوند. نسخهٔ F-Droid با کلید F-Droid امضا می‌شود، پس نسخهٔ گیت‌هاب و F-Droid روی هم نصب نمی‌شوند؛ یکی را انتخاب کنید و به‌روزرسانی را از همان منبع بگیرید.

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
- `resolverMode` همیشه `DISCOVERY` نوشته می‌شود و برای سازگاری نگه داشته شده است.
- `resolvers` (اختیاری) ریزالورهای سفارشی یا واردشدهٔ فرستنده را دارد. اگر خالی نباشد، با تأیید ایمپورت فهرست سفارشی شما می‌شود؛ اگر خالی باشد، تنظیمات ریزالور شما دست نمی‌خورد.
- `country` کشور فهرست ریزالورهاست (پیش‌فرض `IR`). کشوری که کارت وضعیت نشان می‌دهد، در حالت وصل از روی IP سرور به دست می‌آید.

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

- **اتصال:** حالت VPN یا SOCKS، حالت TCP، ‏MTU‏، اندازهٔ جواب DNS، تست شبکه.
- **ریزالورها:** حالت داخلی، سفارشی، وارد کردن (فایل ‎.txt‎) یا شبکه، لیست ریزالورهای سفارشی، اسکن روی UDP یا UDP + TCP، اسکن ریزالورها، ریزالورهای سالم ذخیره‌شده (برای هر شبکه، با برچسب انتقال).
- **سایفون:** روشن/خاموش (پیش‌فرض خاموش)، کشور خروجی («سریع‌ترین» پیش‌فرض) و «نمایش در صفحهٔ اصلی» (پیش‌فرض روشن).
- **مسیریابی:** عبور مستقیم ایران، لیست عبور سفارشی، مسیریابی به‌ازای هر برنامه.
- **محافظت:** ردیف «VPN همیشه روشن» (دکمهٔ باز کردن تنظیمات VPN سیستم) و کلید Kill switch.
- **پراکسی SOCKS محلی:** پورت، نام کاربری و رمز (اختیاری).
- **اشتراک‌گذاری اتصال:** روشن/خاموش (پیش‌فرض خاموش)، پورت، نام کاربری، رمز و کد QR.
- **محدودیت پهنای باند:** سقف آپلود و دانلود.
- **ظاهر و زبان:** فارسی / انگلیسی / سیستم؛ سیستم / روشن / تیره / کنتراست بالا؛ رنگ‌ها: آنبار یا سفارشی (رنگ اصلی و تأکیدی).
- **پشتیبان‌گیری:** ذخیره در فایل و بازیابی از آن.
- **سیستم و عیب‌یابی:** سرعت در اعلان، دسترسی اعلان‌ها، معافیت از بهینه‌سازی باتری، لاگ‌های عیب‌یابی (اختیاری)، مشاهدهٔ لاگ‌ها، سابقهٔ اتصال، عیب‌یابی مسیرها.
- **به‌روزرسانی:** بررسی نسخهٔ جدید از صفحهٔ تنظیمات؛ APK بررسی‌شده نصب‌کنندهٔ سیستم را باز می‌کند.

تغییرات اتصال با اتصال بعدی اعمال می‌شوند.

## حریم خصوصی

- **بدون حساب کاربری:** آنبار نه ثبت‌نام دارد، نه ورود، نه شناسهٔ کاربری.
- **بدون سرور پیش‌فرض:** آنبار بدون هیچ سروری عرضه می‌شود؛ فقط به سروری وصل می‌شوید که خودتان اضافه کرده‌اید.
- **بدون ردیابی:** هیچ SDK تحلیل، تبلیغات یا گزارش خطا در برنامه نیست و هیچ داده‌ای به سازندهٔ برنامه فرستاده نمی‌شود.
- **لاگ‌های عیب‌یابی** به‌صورت پیش‌فرض خاموش‌اند و فقط روی گوشی شما ذخیره می‌شوند.
- **گزارش کرش روی گوشی می‌ماند:** اگر برنامه کرش کند، گزارش روی خود گوشی ذخیره و دفعهٔ بعد یک بار نشان داده می‌شود؛ فقط اگر خودتان کپی یا ارسالش کنید از گوشی بیرون می‌رود.
- **سرور مقصدها را می‌بیند:** مثل هر VPN، سروری که به آن وصل می‌شوید مقصد نهایی ترافیک شما را می‌بیند. فقط به سروری وصل شوید که به گرداننده‌اش اعتماد دارید.
- **سایفون (اختیاری، پیش‌فرض خاموش):** وقتی روشن است، ترافیک از شبکهٔ سایفون و کشور انتخابی شما بیرون می‌رود و سرورهای سایفون مقصدهای آن را می‌بینند. خود سایفون فقط از داخل تونل آنبار وصل می‌شود؛ اپراتور همچنان فقط کوئری‌های DNS به zone سرور شما را می‌بیند و سرور آنبار اتصال به سایفون را می‌بیند، نه مقصدهای شما را. تا سایفون وصل نشود ترافیک نگه داشته می‌شود. سایفون فهرست سرورها و دادهٔ اتصالش را در فضای خصوصی برنامه روی گوشی نگه می‌دارد.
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

هستهٔ مشترک Go از ماژول Soar استفاده می‌کند که در `third_party/soar` وندور شده است و هستهٔ سایفون را به‌صورت وابستگی ماژول Go دارد؛ پل hev-socks5-tunnel هم در `android/app/src/main/cpp/hev-socks5-tunnel-src` قرار دارد.

مراحل:

```sh
git clone https://github.com/viahamed/unbar.git
cd unbar

# ساخت هستهٔ مشترک (Go) به‌صورت .aar
cd core
go install golang.org/x/mobile/cmd/gomobile@v0.0.0-20261011034528-197770444867
gomobile init
gomobile bind -androidapi 21 -target android/arm64,android/arm \
  -o ../android/app/libs/unbar-core.aar .

# ساخت APK
cd ../android
./gradlew assembleDebug
```

فایل APK در `android/app/build/outputs/apk/debug/app-universal-debug.apk` ساخته می‌شود.

حداقل نسخهٔ اندروید ۵٫۰ (API 21) و نسخهٔ هدف API 35 است. نسخه‌های ریلیز در CI با کلید ریلیز پروژه امضا می‌شوند؛ کلید امضا در ریپو نیست.

## مشارکت

گزارش باگ و پول‌ریکوئست پذیرفته می‌شود. برای تغییرات بزرگ، لطفاً اول یک Issue باز کنید. راهنمای کامل در [CONTRIBUTING.md](CONTRIBUTING.md) است.

مشکل‌های امنیتی را در Issue عمومی ننویسید؛ طبق [SECURITY.md](SECURITY.md) خصوصی گزارش کنید.

نگه‌دارنده: **viahamed** ([github.com/viahamed](https://github.com/viahamed)).

## لایسنس

آنبار نرم‌افزار آزاد است و تحت لایسنس GNU General Public License نسخه ۳
(GPL-3.0) منتشر می‌شود؛ می‌توانید طبق شرایط این لایسنس از آن استفاده کنید، آن را
تغییر دهید و منتشر کنید. نام‌ها و لوگوی «آنبار» و «Break The Barriers» علامت تجاری‌اند.
متن کامل در LICENSE. اجزای ثالث (Soar، سایفون و hev-socks5-tunnel) لایسنس خودشان
را دارند — THIRD_PARTY.md.

## اطلاعیه‌های third-party

اجزای ثالث این ریپو: تونل Soar ‏(`third_party/soar`، ‏Apache-2.0)، هستهٔ سایفون (وابستگی ماژول Go ‏`github.com/Psiphon-Labs/psiphon-tunnel-core` و فورک DTLS آن در `third_party/psiphon-dtls`، ‏GPL-3.0) و پل hev-socks5-tunnel ‏(`android/app/src/main/cpp/hev-socks5-tunnel-src`). مجوزهای همه در فایل [THIRD_PARTY.md](THIRD_PARTY.md) آمده است. رنج IPها و فهرست دامنه‌های ایران برای عبور مستقیم ایران از [FDeghy/Iran-v2ray-rules](https://github.com/FDeghy/Iran-v2ray-rules) (GPL-3.0) گرفته شده است. این فهرست‌ها همراه اپ نیستند: وقتی عبور مستقیم ایران روشن و اتصال برقرار است دانلود و روزی یک بار خودکار به‌روز می‌شوند؛ دکمهٔ «به‌روزرسانی فایل‌های جغرافیایی» هم برای به‌روزرسانی دستی هست.

## حمایت از آنبار

آنبار رایگان و متن‌باز است؛ بدون تبلیغ و بدون اشتراک. هدفش یک چیز است: وقتی اینترنت محدود یا حتی کاملاً قطع می‌شود، از راه DNS راهی برای ارتباط باز بماند. اگر آنبار در روزهای سخت همراهتان بود، حمایت شما هزینهٔ زیرساخت، آزمایش و توسعه را تأمین می‌کند تا این راه برای دیگران هم باز بماند.

آدرس‌ها (فقط روی همین شبکه‌ها):

- **USDT (BEP20):** `0x46f872b46BFa471607ad0F0042bdFFCB2B9c702b`
- **TON:** `UQBdKaKX61k56IaJMbjTTMvXd7fskpbJnzGUPlQAyZT6RJn5`

</div>

---

<a id="english"></a>

# Unbar

**Unbar™** is a DNS-tunnel VPN client for Android, based on [**Soar**](https://github.com/getlantern/soar), by **Break The Barriers**.

> Built for total blackouts,
> when DNS is the only way out.

Unbar carries your internet traffic inside DNS queries, through a server of your own — so the connection stays up when direct internet access is cut but DNS still answers. Unbar ships with no built-in server and does nothing without one; you add your own server.

<p align="center">
  <a href="https://github.com/viahamed/unbar/releases/latest"><img src="assets/badges/get-it-on-github.png" alt="Get it on GitHub" height="80"></a>
  <a href="https://f-droid.org/packages/com.breakthebarriers.unbar/"><img src="assets/badges/get-it-on-fdroid.png" alt="Get it on F-Droid" height="80"></a>
</p>

- Website: [unbar.cc](https://unbar.cc).
- Telegram channel: [@Unbarapp](https://t.me/Unbarapp).
- Current version: **1.1.3** (Android).
- This repository is the Android app only. Other Unbar repositories: [Windows](https://github.com/viahamed/unbar-windows), [iOS](https://github.com/viahamed/unbar-ios), [Linux dashboard](https://github.com/viahamed/Unbar-dashboard) and [server setup](https://github.com/viahamed/unbar-server).

### What's new in 1.1.3

- **TalkBack works again:** since 1.1.1 the app's screen looked empty to TalkBack and other screen readers, because the closed guide popover still covered the whole app for accessibility. Everything is read again, and a test now makes sure this cannot come back unnoticed.
- **Splash screen:** the splash fade layer is removed once the app opens.
- The Soar core is still v0.2.7 and works with your existing servers.

### What's new in 1.1.2

- **Soar core v0.2.7:** server-side robustness; busy servers accept new connections faster. The protocol is unchanged, so 1.1.2 works with your existing servers.
- **Crash fix:** the app no longer closes when the update-available window in About or the restore window in Backup opens (the fix from 1.1.1, included here).

### What's new in 1.1.1

1.1.1 is an accessibility update.

- **Full TalkBack support:** every button, switch, card and the Quick Settings tile is read with its name and state; speeds and durations are spoken in words ("1.2 megabytes per second") instead of "1.2 MB/s", dialogs, errors and connection changes are announced, and each screen has its own heading. Nothing about how the app looks changed for this.
- **High contrast theme:** a fourth theme in Settings > Appearance & language: white background, pure black text, black outlines on cards, bars and buttons, and the logo blue for actions. Custom colours are set aside there, and the widget follows it.
- **The logo in the top bar:** Servers and Settings show the Unbar logo instead of the page title, with the Guide icon beside it; About shows only Support Unbar. The screen name stays for screen readers.
- **See-through bars while scrolling:** while a page scrolls, the top and bottom bars turn see-through and come back a moment after you stop; on a page that does not scroll they stay solid. The tab bar is now 240×48, the same height as the top capsules.
- **Psiphon: Fastest:** the default exit is now called Fastest, and the arrow sits inside the country chip; if your chosen country leaves the list, Psiphon returns to Fastest.
- **The exact logo colours:** the app's blue and orange are exactly the logo's colours in light and dark.
- **An updated Guide:** the in-app Guide matches all of these changes.

### What's new in 1.1.0

- **Psiphon inside Unbar (off by default):** when you turn it on, traffic reaches Psiphon inside the Unbar tunnel and exits from another country; Auto (fastest) is the default, or you pick the exit country. The switch and country also sit at the bottom of the Home connection card and can be hidden with Show on Home in Settings (on by default). Until Psiphon connects, traffic is held and does not go out without it. Your operator still sees only DNS queries to your server's zone; your Unbar server sees a connection to Psiphon, not your destinations, and Psiphon sees the destinations of that traffic. The country list updates automatically, and a country with no usable server stays hidden. Iranian sites still open directly when Iran geo bypass is on. Connecting takes longer and speed can drop; off, Unbar works exactly as before.
- **More built-in resolvers, ranked together:** the built-in list has 2,635 resolvers (2,452 Iranian and 183 public), all ranked together by loss and speed, with no reserved slots. A manual scan checks all 2,635; at most 96 healthy resolvers are kept in the pool. The resolver frame stays open after a scan in every mode.
- **A fuller Network test:** it also checks for forged DNS answers and direct internet access (TCP/443).
- **Faster connect, less battery:** connecting is faster, and while the screen is off and the connection is idle, the check interval stretches to 30 seconds.
- **Tidier subscriptions, safer logs:** the Subscription card collapses, the SOCKS username and password fields open instantly, and copying or sharing logs scrubs credentials and subscription links.

### Changes and improvements

- Settings and the Guide now run in this order: Connection, Resolvers, Psiphon, Routing, Protection, Local SOCKS proxy, Share connection, Bandwidth limit, Appearance & language, Backup, System & diagnostics.
- Dialogs are more compact, and chips, switches and card chevrons share one spring press animation.
- About shows the version and licences in two chips: "App · Psiphon · GPL-3.0" and "Soar · Apache-2.0".

## Screenshots

<p align="center">
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/01.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/01.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/02.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/02.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/03.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/03.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/04.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/04.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/05.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/05.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/06.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/06.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/07.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/07.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/08.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/08.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/09.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/09.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/10.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/10.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/11.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/11.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/12.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/12.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/13.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/13.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/14.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/14.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/15.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/15.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/16.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/16.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/17.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/17.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/18.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/18.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/19.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/19.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/20.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/20.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/21.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/21.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/22.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/22.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/23.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/23.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/24.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/24.png" width="180"></a>
  <a href="fastlane/metadata/android/en-US/images/phoneScreenshots/25.png"><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/25.png" width="180"></a>
</p>

## What Unbar is

Unbar is not an ordinary VPN. Instead of connecting directly to a VPN server, the Soar tunnel sends traffic as DNS queries to a dedicated zone on your server, and data comes back inside DNS answers. On the phone, traffic enters the tunnel through the hev-socks5-tunnel bridge. That is why Unbar works where ordinary VPNs fail completely: total internet blackouts, when only DNS is still reachable.

Like any VPN, the server you connect to sees the destinations of your traffic, and the network sees your zone and the volume and timing of your queries — details are in the Privacy section below.

Using Unbar requires a server. You can run your own, or get a config from someone who runs one.

Unbar is a DNS-tunnel VPN client based on Soar, by Break The Barriers. The About screen shows the app version and the Soar core version (v0.2.7).

## Features

- **VPN mode:** all of the phone's traffic goes through the tunnel.
- **SOCKS (proxy) mode:** only apps configured to use the proxy use the tunnel. A local SOCKS proxy runs on `127.0.0.1:1080` (changeable) with optional username and password, hidden behind a toggle in Settings.
- **Tab bar and Guide:** Home, Servers, Settings and About sit in a tab bar that always stays in place; tap a tab or swipe left and right between pages. The book icon in the top bar opens the Guide for the page you are on (Home, Servers or Settings).
- **Compact Home:** a status card with Connect/Disconnect, the server's country and IP in one chip, and the Psiphon row at the bottom of the card (switch and exit country; with Psiphon on, Psiphon's exit country and IP are shown), then small cards for speeds, latency, connection quality, active resolvers (with Scan), today's usage, session total, connection time and streams.
- **Status tag:** next to the server name on Home, the real state of the connection is shown: Protected when the tunnel has authenticated, Connecting while it has not, and Traffic blocked when the Kill switch is holding traffic.
- **Psiphon (off by default):** exit from another country, inside the Unbar tunnel; Fastest is the default, or pick the country yourself. Traffic is held until Psiphon connects. The country list updates automatically and a country with no usable server stays hidden. The switch and country also sit on Home and can be hidden with Show on Home.
- **Resolver scan:** checks DNS resolvers in three stages — DNS and RTT screening, a Soar handshake with every responder, then ranking and saving the verified ones into one pool. Only resolvers that pass the Soar handshake count as healthy; dead ones are replaced automatically. Scan over UDP (default) or UDP + TCP (also keeps TCP-only resolvers); each remembered resolver is tagged UDP, TCP or UDP·TCP. Pause, Resume and Stop at any time; on Home the Scan button turns into Stop while a scan runs. The built-in list is probed in random order, so even a short scan reaches resolvers of every ISP. A manual scan checks all 2,635 built-in resolvers; Iranian and public resolvers are ranked together by loss and speed, and at most 96 healthy resolvers stay in the pool. The resolver frame stays open after a scan.
- **Network test:** in Settings > Connection, checks step by step what gets through on the current network (plain DNS and forged answers to it, direct internet over TCP/443, DNS reaching your server over UDP and TCP, and a real tunnel handshake) and changes nothing. The suggested answer size is the exact step the tunnel reached (48-byte steps from 512 to 1232, for example 1088; a 1232 result suggests Auto, not manual 1232). When it finds settings that work, Use for this network saves that TCP mode and answer size for that network only (up to 16 networks, with Forget); other networks keep your global Settings. The report can be shared without your server's address or key. The network's own DNS servers are tested first and marked "network DNS".
- **Per-network resolver memory:** healthy resolvers are remembered separately for each mobile carrier and each Wi-Fi network, with the global pool as fallback. No location permission is needed and the Wi-Fi name is never stored.
- **Four resolver modes:** **Built-in** uses the bundled list of 2,635 resolvers (2,452 Iranian in `core/ir-resolvers.txt` and 183 public in `core/public-resolvers.txt`, ranked together); **Custom** uses only the resolvers you type in (CIDR ranges supported); **Import** uses a list loaded from a .txt file; **Network** uses only the DNS servers of the Wi‑Fi or mobile network you are on (IPv4 and IPv6), scans them like any other list, keeps the ones that answer in a saved list per network, and never falls back to the built-in list. Built-in, Custom and Import no longer add your network's DNS by themselves; to use it, pick Network or type it into Custom. Before a scan, Custom and Import lists show how many resolvers they give, with a warning when a range wider than /20 is skipped or the list is capped at 5000.
- **Resolver import:** pick a .txt file of single IPs and ranges (CIDR or dash ranges). The app cleans it automatically (Persian digits, stray spaces and text, `:53`, duplicates, nested ranges), sorts it and shows a report of what it fixed. The imported list is stored separately from your Custom list and scanned exactly like it. Max 1 MB.
- **Config import and sharing:** `unbar://` links, pasted JSON, or QR code scanning. Every new server or subscription is shown first with its zone and key fingerprint and added only after you confirm. Configs can also be exported as a link or QR code; local SOCKS proxy credentials are never included in exports.
- **Subscriptions:** the Subscription card on the Servers screen collapses. Enter an HTTPS subscription link and the server list updates from it automatically. Manually added servers are left untouched. Only HTTPS links are accepted. A subscription link is a bearer credential for your server: anyone who has it can fetch your servers and use the server, so never share it, and rotate the server key if it leaks.
- **Latency test and "Fastest":** each server's latency is measured through the tunnel. The Servers screen has two chips side by side: "Fastest" (off by default) tests your servers on every connect you start and uses the fastest one (turning it on also picks the fastest once, right away), and "Auto switch". The two work independently, and with Fastest off the server you picked is never switched by itself.
- **Automatic server switch (Auto switch):** the "Auto switch" chip on the Servers screen, off by default since 1.0.8. If the connected server stops sending signed answers for about 45 seconds, Unbar reconnects or moves to the fastest other healthy server; a failed server rests for a while. Needs two or more servers.
- **Protection (Always-on VPN and Kill switch):** the Kill switch (on by default, VPN mode only) blocks all traffic if a tunnel that has connected at least once fails without you disconnecting, and reconnects after automatic switching has had its turn, at 5, 10, 20, then every 30 seconds; Home shows "Traffic blocked until reconnected" in orange. "Always-on VPN" and "Block connections without VPN" can only be turned on or off in the system VPN settings (the Open VPN settings button in Settings > Protection; on Xiaomi, for example: Settings > Connection & sharing > VPN > gear next to Unbar).
- **Connection sharing:** a laptop, TV or another phone on your hotspot or Wi-Fi uses Unbar without root: SOCKS5 and HTTP on one port (default 8090), username and password required by default (Require username & password; turning it off lets anyone on that network use your connection, and Settings warns while it is off), and a QR code for Telegram, a socks5 link, or manual setup. Reachable from the local network only.
- **Notification:** the name you gave the server (never its IP) plus live upload and download speeds.
- **Iran geo bypass (on for a fresh install; an existing choice is kept):** when it is on, `.ir` domains, other listed Iranian sites and Iranian IPs connect directly, bypassing the tunnel so domestic sites open faster — which means the network sees the destination, timing and (for non-HTTPS traffic) content of those connections, and your real IP is visible to those sites. If the direct connection fails within 5 seconds, it falls back to the tunnel. The site and IP lists are not bundled: they download through the tunnel while connected with Iran geo bypass on and refresh automatically when they are a day old; Update geo files is also available for a manual refresh (the same section shows their version and last update). A custom bypass list and per-app routing are also supported.
- **TCP mode:** adds a TCP/53 path for every resolver next to UDP. Helps when UDP is blocked, but uses more battery. When off, TCP is used only where UDP fails.
- **Bandwidth limit:** separate upload and download caps (KB/s; 0 means unlimited).
- **Auto MTU:** follows your real network (between 1280 and 1500) and shows the value in use while the VPN is connected; a change applies on the next connect.
- **DNS answer size:** Auto, 512 or 1232 bytes (applied on the next connect). On Auto each path starts at 512, tests the middle sizes too, and stays at the largest size that really gets through, up to 1232; while connected only a settled size is shown under the chips. Manual 1232 starts and stays at the top size, stepping down only if large answers are dropped.
- **Shared DNS cache:** one cache for VPN and SOCKS mode; if the tunnel drops for a moment, names resolved in the last day still answer.
- **Path diagnostics:** the live state of every resolver path (state, transport, RTT, loss, window, answer limit), with Copy.
- **Live stats:** true wire speed, latency measured through the tunnel, connection quality as five bars, active resolver count, today and this-month usage, connection time, session total, and streams in use out of 256. While connected, the status card shows the server's country (full name) and IP.
- **Backup and restore:** servers, subscriptions, resolver lists and settings in one file.
- **Connection history**; on Android: a Quick Settings tile, a 2×1 home-screen widget and app shortcuts.
- **English and Persian with Inter and Vazirmatn fonts; Light, Dark or High contrast theme in the logo's blue and orange, or your own colours.**
- **Accessibility:** full TalkBack support; every button, switch and card is read with its name and state.
- **Splash screen:** opens in your chosen theme, and the logo glides into place at the top of Home.
- **About screen:** a redesigned card with the app and Soar core versions (Soar v0.2.7), links to the website, Telegram channel and source code, and a Support Unbar button at the top that opens a card with the donation addresses. Version and licences show in two chips: "App · Psiphon · GPL-3.0" and "Soar · Apache-2.0".
- **Logs and crash report:** diagnostic logs (off by default) keep the latest 1000 lines, with Copy and Share; copying or sharing scrubs credentials and subscription links from the log. If the app or its core crashes, a report is saved on the phone and shown once on the next start, with Copy and Share; nothing is sent automatically.
- **Check for update:** check for a newer release from the Settings page. When the download finishes, the APK is verified against its published SHA-256 and the Android installer opens by itself; a download with no published hash, or one whose hash does not match, is refused.
- Every setting saves automatically; there is no separate Save button.


## Installation

**Android**

Unbar is available on [F-Droid](https://f-droid.org/packages/com.breakthebarriers.unbar/). Install it from there to get updates automatically, or download the APK from GitHub:

1. Download the latest APK from the [Releases](https://github.com/viahamed/unbar/releases) page. Pick the APK for your device: `arm64-v8a` for most modern phones, `armeabi-v7a` for older 32-bit phones, or `universal`, which works on every ARM phone but is larger.
2. Install it on your phone. Unbar requires Android 5.0 or newer.
3. Add a server (next section) and connect.

Release 1.1.3 files ([release page](https://github.com/viahamed/unbar/releases/tag/v1.1.3)):

| File | For | Size (bytes) | SHA-256 |
|---|---|---:|---|
| `Unbar-1.1.3-universal.apk` | not sure? take this one | 23,929,653 | `d2c344582405dd6f69d35aa65f49dfa578659f6aa1c8890e6162f7cdb6040f4e` |
| `Unbar-1.1.3-arm64-v8a.apk` | most newer phones | 14,281,181 | `a1790d288aba25e51bf0f5aeedbb9874e2ea902994eef84bfd0cde5dcda22daf` |
| `Unbar-1.1.3-armeabi-v7a.apk` | older 32-bit phones | 14,754,089 | `2f7e3cf7569fc6a5e9b319e49ea6ca6493bb90580bbc81e3ff3f9c986a6783ae` |

The SHA-256 hash of each file is published on the release page. From 1.0.7 there is no x86_64 build; on an x86 emulator, keep using the 1.0.6 build. 1.1.3 is signed with the same key as earlier releases and installs over them, keeping your settings and servers.

Published releases are signed with the project's release key. The F-Droid build is signed with F-Droid's key, so GitHub and F-Droid installs can't update each other; pick one and keep updating from the same source.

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
- `resolverMode` is written as `DISCOVERY` and kept for compatibility.
- `resolvers` (optional) carries the sender's Custom or Import resolvers. When it is not empty, confirming the import makes it your Custom list; when it is empty, your resolver settings are left untouched.
- `country` is the resolver-list country (`IR` by default). The country on the status card comes from the server's IP while connected.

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

- **Connection:** VPN or SOCKS mode, TCP mode, MTU, DNS answer size, Network test.
- **Resolvers:** Built-in, Custom, Import (.txt file) or Network mode, custom resolver list, scan over UDP or UDP + TCP, resolver scan, remembered healthy resolvers (per network, with transport tags).
- **Psiphon:** on/off (off by default), exit country (Fastest by default) and Show on Home (on by default).
- **Routing:** Iran geo bypass, custom bypass list, per-app routing.
- **Protection:** an Always-on VPN row (a button that opens the system VPN settings) and a Kill switch toggle.
- **Local SOCKS proxy:** port, username and password (optional).
- **Share connection:** on/off (off by default), port, username, password and QR code.
- **Bandwidth limit:** upload and download caps.
- **Appearance & language:** English / Persian / System; System / Light / Dark / High contrast; Colors: Unbar or Custom (main and accent colour).
- **Backup:** save to a file and restore from it.
- **System & diagnostics:** speeds in notification, notification permission, battery optimization exemption, diagnostic logs (optional), view logs, connection history, path diagnostics.
- **Update:** check for a new version from the Settings page; the verified APK opens the system installer.

Connection changes apply on the next connect.

## Privacy

- **No account:** Unbar has no sign-up, no login, no user ID.
- **No built-in server:** Unbar ships with no server; you only connect to a server you added yourself.
- **No tracking:** the app contains no analytics, advertising, or crash-reporting SDKs, and sends no data to the app's author.
- **Diagnostic logs** are off by default and stored only on your phone.
- **Crash reports stay on the phone:** if the app crashes, a report is saved locally and shown once on the next start; it leaves the phone only if you copy or share it.
- **The server sees your destinations:** like any VPN, the server you connect to sees the final destinations of your traffic. Only connect to a server whose operator you trust.
- **Psiphon (optional, off by default):** when it is on, your traffic exits through Psiphon's network from the country you chose, and Psiphon's servers see its destinations. Psiphon itself connects only inside the Unbar tunnel: your operator still sees only DNS queries to your server's zone, and your Unbar server sees a connection to a Psiphon server, not your destinations. Until Psiphon connects, traffic is held rather than sent without it. Psiphon keeps its server list and connection data in the app's private storage on your phone.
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

The shared Go core uses the Soar module, vendored under `third_party/soar`, and the Psiphon core as a Go module dependency; the hev-socks5-tunnel bridge lives in `android/app/src/main/cpp/hev-socks5-tunnel-src`.

Steps:

```sh
git clone https://github.com/viahamed/unbar.git
cd unbar

# Build the shared (Go) core as an .aar
cd core
go install golang.org/x/mobile/cmd/gomobile@v0.0.0-20261011034528-197770444867
gomobile init
gomobile bind -androidapi 21 -target android/arm64,android/arm \
  -o ../android/app/libs/unbar-core.aar .

# Build the APK
cd ../android
./gradlew assembleDebug
```

The APK is built at `android/app/build/outputs/apk/debug/app-universal-debug.apk`.

Minimum Android version is 5.0 (API 21); target is API 35. Release builds are signed in CI with the project's release key; the signing key is not in the repo.

## Contributing

Bug reports and pull requests are welcome. For larger changes, please open an issue first. See [CONTRIBUTING.md](CONTRIBUTING.md).

Please report security problems privately as described in [SECURITY.md](SECURITY.md), never in a public issue.

Maintainer: **viahamed** ([github.com/viahamed](https://github.com/viahamed)).

## License

Unbar is free software, licensed under the GNU General Public License v3.0
(GPL-3.0). You may use, study, share, and modify it under the terms of that
license. "Unbar" and "Break The Barriers" names and logos are trademarks of
Break The Barriers. Full text in LICENSE. Third-party components (Soar, Psiphon and
hev-socks5-tunnel) keep their own licenses — see THIRD_PARTY.md.

## Third-party notices

Third-party components in this repo: the Soar tunnel (`third_party/soar`, Apache-2.0), the Psiphon core (the Go module dependency `github.com/Psiphon-Labs/psiphon-tunnel-core`, plus its vendored DTLS fork at `third_party/psiphon-dtls/`, GPL-3.0) and the hev-socks5-tunnel bridge (`android/app/src/main/cpp/hev-socks5-tunnel-src`). Their licenses are listed in [THIRD_PARTY.md](THIRD_PARTY.md). The Iran IP ranges and domain list used by Iran geo bypass come from [FDeghy/Iran-v2ray-rules](https://github.com/FDeghy/Iran-v2ray-rules) (GPL-3.0). They are not bundled: the app downloads them while connected with Iran geo bypass on, refreshes them automatically once a day, and also offers the manual "Update geo files" button.

## Support Unbar

Unbar is free and open source, with no ads and no subscriptions. It exists for one reason: to keep a line open over DNS when the internet is filtered, or shut down entirely. If Unbar stood by you on a hard day, your support covers the infrastructure, testing and development that keep that line open for the next person.

Addresses (on these networks only):

- **USDT (BEP20):** `0x46f872b46BFa471607ad0F0042bdFFCB2B9c702b`
- **TON:** `UQBdKaKX61k56IaJMbjTTMvXd7fskpbJnzGUPlQAyZT6RJn5`
