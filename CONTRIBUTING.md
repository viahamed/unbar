# Contributing to Unbar

Thanks for helping. Unbar is part of Unbar by Break The Barriers and is maintained
by **viahamed** ([github.com/viahamed](https://github.com/viahamed)).

## Before you start

- **Bugs:** open an issue with the version, platform and steps to reproduce.
- **Larger changes:** open an issue first so we can agree on the approach.
- **Security problems:** do not open a public issue; follow [SECURITY.md](SECURITY.md).
- **Never** paste server private keys, subscription links, passwords or full config links.

## Building and testing

See **Building from source** in the [README](README.md#building-from-source). Run the Go core tests with `cd core && go vet ./... && go test ./...`, and the Android checks with `cd android && ./gradlew testDebugUnitTest lintDebug`.

## Pull requests

- Keep each pull request focused on one change, against `main`.
- Describe what changed and how you tested it.
- Keep user-facing text in both English and Persian when you change it.
- By contributing you agree that your contribution is licensed under the
  [GPL-3.0](LICENSE), the license of this repository.

---

<div dir="rtl" lang="fa">

## مشارکت

از کمک شما ممنونیم. برای گزارش باگ یک Issue با نسخه، پلتفرم و مراحل بازتولید باز کنید؛
برای تغییرات بزرگ اول یک Issue باز کنید. مشکل‌های امنیتی را طبق [SECURITY.md](SECURITY.md)
خصوصی گزارش کنید. هرگز کلید خصوصی سرور، لینک اشتراک یا رمز را منتشر نکنید.
متن‌هایی که کاربر می‌بیند را به هر دو زبان فارسی و انگلیسی نگه دارید.
مشارکت شما تحت لایسنس [GPL-3.0](LICENSE) منتشر می‌شود.

</div>
