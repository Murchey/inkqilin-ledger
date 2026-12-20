<p align="center">
  <img src="README_FILES/logo.png" width="128" alt="InkQilin Ledger app icon">
</p>

<h1 align="center">InkQilin Ledger</h1>

<p align="center">
  <strong>Keep your ledger clear. Keep your data yours.</strong><br>
  A local-first, open-source personal finance and asset app for Android
</p>

<p align="center">
  <a href="README.md">中文</a> ·
  <a href="#download">Download</a> ·
  <a href="#screenshots">Screenshots</a> ·
  <a href="#features">Features</a> ·
  <a href="#quick-start">Quick Start</a> ·
  <a href="#contributing">Contributing</a>
</p>

<p align="center">
  <a href="https://github.com/Murchey/inkqilin-ledger/releases"><img src="https://img.shields.io/github/v/release/Murchey/inkqilin-ledger?style=flat-square&label=release" alt="GitHub Release"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-blue?style=flat-square" alt="License: GPL-3.0"></a>
  <a href="#requirements"><img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+"></a>
  <a href="#tech-stack"><img src="https://img.shields.io/badge/Kotlin-1.9.22-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 1.9.22"></a>
</p>

InkQilin Ledger is an open-source Android personal finance app built with Kotlin, Jetpack Compose, and Material 3. It keeps everyday income and expenses, bank cards and assets, budgets, recurring bills, statistics, a relationship gift ledger, and a bookkeeping photo album in one ledger. Automatic bookkeeping from payment notifications, AI analysis, and batch OCR are available as optional features.

The project is **local-first**: there is no account system, ad SDK, or analytics. Ledger data is stored on your device by default, and in Basic mode it does not leave the phone. Network-enabled features such as AI, OCR, and cloud backup only use the services you configure and trigger yourself.

> The primary documentation is in Chinese: [README.md](README.md). This file is the English companion. The old [README_CN.md](README_CN.md) is kept only as a redirect.

## Download

- [GitHub Releases](https://github.com/Murchey/inkqilin-ledger/releases)
- [Gitee Releases](https://gitee.com/Murchey/inkqinlin-ledger/releases) (mirror; may lag behind GitHub)

GitHub release assets include `InkQilin-ledgerV<version>.apk` and `SHA256SUMS`. **Android 8.0 (API 26)** or later is required.

> **Signing note**: the release workflow supports **release** (default; non-debuggable) and **debug** (keeps the `application-debuggable` flag) build types, both signed with the public debug key in this repository. Because the key is public, anyone can produce an APK with the same signature. Trust the Release source and `SHA256SUMS`, not the signature alone. See [RELEASING.md](.github/RELEASING.md) for details.
>
> If a different-signed build is already installed, export or back up your data before switching. Android requires uninstalling a differently signed package, and uninstalling removes app data.

## Screenshots

> Screenshots were captured on an Android test device running v1.8.0. The sample data is for demonstration only.

| Home | Add transaction | Statistics |
| :---: | :---: | :---: |
| <img src="README_FILES/screenshots/01-home.png" width="250" alt="Home: bank card stack, monthly income and expenses, budget, and a seven-day trend"> | <img src="README_FILES/screenshots/02-add-transaction.png" width="250" alt="Add transaction: the keypad evaluates (20+5)*2 and shows 50"> | <img src="README_FILES/screenshots/03-statistics.png" width="250" alt="Statistics: monthly spending, period comparison, daily average, and a trend chart"> |
| Home · bank cards, monthly totals, budget, and a 7-day trend | Add transaction · arithmetic keypad with a live result | Statistics · period and account filters, comparison, and trends |

| Assets | RenQing ledger | Calculators |
| :---: | :---: | :---: |
| <img src="README_FILES/screenshots/04-assets.png" width="250" alt="Assets: bank balances, non-balance assets, and asset allocation"> | <img src="README_FILES/screenshots/05-renqing.png" width="250" alt="RenQing: yearly net amount, received and given totals, and gift records"> | <img src="README_FILES/screenshots/06-calculators.png" width="250" alt="Calculators: compound interest, income tax, savings goal, installments, and DCA"> |
| Assets · bank balances, other assets, and allocation | RenQing · yearly net amount, records, and contacts | Calculators · compound interest, tax, savings, installments, and DCA |

## Features

### Bookkeeping, Budgets, and Home

- **Three entry types**: expense, income, and repayment/transfer. Repayment/transfer records let you choose source and destination accounts, making credit-card repayments and account-to-account moves easier to track.
- **Arithmetic keypad**: supports `+`, `−`, `×`, `÷`, and parentheses, for example `(20+5)×2`. It shows a live result and includes a decimal point, backspace, and clear.
- **Payment account linkage**: link a transaction to a bank card or wallet. Notification-based entries can also be routed to a chosen account.
- **Home dashboard**: monthly income, expenses, and net balance with month selection; a vertically swipeable bank-card stack; budget progress and overspending warnings; a 7-day spending trend.
- **Bill management**: keyword search, swipe actions to edit or delete, and restored month/list position when returning from an edit.
- **Optional multi-currency**: maintain separate cards and reporting scopes per currency. No automatic exchange-rate conversion is performed.
- **Configurable accounting month**: choose the day an accounting month starts; budgets and period statistics follow it.

### Bank Cards, Assets, and Recurring Bills

- **Bank cards**: debit and credit cards with bank, account name, currency, optional last four digits, current balance, and bank brand icon.
- **Linked balances**: card and wallet balances follow linked transactions. Assets summarize bank balances by currency; repayment/transfer entries move balances between both accounts.
- **Non-balance assets**: real estate, vehicles, stocks, funds, insurance, deposits, digital assets, and other assets. Track current values, view allocation, and keep a history of value changes.
- **Recurring bills**: daily, weekly, monthly, and yearly schedules; due reminders; one-tap generation of the current entry; pause/resume; deleted recurring bills go to a recycle bin for restore or permanent deletion.

### Statistics and AI

- **Period statistics**: weekly, monthly, yearly, and custom ranges; account filters including unlinked entries; trend and share views; category ranking and drill-down; period-over-period comparison and daily average.
- **AI analysis** (Smart mode): generates a financial score and spending hints for a selected period. A confirmation dialog appears before sending. Only per-currency totals—amounts, counts, and category sums—are sent; raw transactions, notes, account names, and contacts are not.
- **Multiple AI protocols**: separate API URL, model, and key for analysis and OCR, supporting OpenAI Chat Completions, OpenAI Responses, and Anthropic Messages.
- **Batch OCR**: recognizes bills from images or the bookkeeping album, extracts date, amount, category, and note, and lets you edit each result before importing.

### Automatic Bookkeeping and Categorization

- **Notification-based bookkeeping**: with notification access granted, parses payment notifications from Alipay, WeChat Pay, UnionPay, and other supported sources into local transactions, with deduplication.
- **Non-transaction filtering**: detects and ignores ads, marketing, coupons, and other non-payment notifications; zero-amount notifications are ignored by default.
- **Keyword categorization**: 50+ built-in Chinese keyword rules (for example “takeout” → Dining, “Didi” → Transport), with custom add/edit/delete rules. Notes also participate in automatic categorization.
- **Notification account mapping**: route WeChat, Alipay, UnionPay, and other notifications to separate accounts. Changes only affect future matches, not existing entries.
- **Compatibility fallback**: automatic bookkeeping can be disabled in compatibility environments such as HarmonyOS/ZhuoyiTong; the system “notification access” permission is required to enable it.

### RenQing Ledger and Bookkeeping Album

- **RenQing (relationship gift ledger, optional tab)**: record weddings, funerals, birthdays, housewarmings, graduations, baby celebrations, and more; track received and given gifts with a yearly net amount; manage contacts, relationships, and search; use tags with icons and colors; view yearly totals, monthly trends, and tag/contact rankings; export gift records and contacts to Excel.
- **Bookkeeping album (optional tab)**: capture with the system camera or pick images from the gallery, swipe between photos, select and delete in batches, and use photos directly as an OCR source.

### Data, Import/Export, and Backup

- **Export**: export the main ledger by date range to Excel or CSV; export gift records and contacts to Excel.
- **Templates and import**: download a fillable template; import the app format (including transactions, assets, flows, bank card profiles, and custom categories), WeChat bill format, and Alipay bill format.
- **Local backup**: packages the ledger database, album photos, and settings into a zip in the app-private directory; supports exporting to a file, restoring, deleting, and creating a pre-restore safety copy.
- **Cloud backup**: Tencent Cloud COS and WebDAV using your own credentials and storage configuration; upload, list, restore, and delete; automatic backups can run weekly or monthly and optionally clean up the previous automatic backup.
- **Backup encryption**: optional AES-256-GCM with a PBKDF2-HmacSHA256-derived key; encrypted backups require the password to restore.
- **Secure deletion**: local backup files are overwritten before removal; COS deletion verifies that the object is gone; transactions are hard-deleted with SQLite `secure_delete` enabled.
- **Storage management**: inspect and clear space used by the album, backups, and cache.

### Personalization, Tools, and Widgets

- **Basic / Smart mode**: Basic hides AI analysis and keeps ledger data on the device; Smart exposes AI analysis and confirms aggregated data before sending.
- **Feature switches**: RenQing, bookkeeping album, OCR, multi-currency, and automatic bookkeeping can each be enabled or disabled.
- **Appearance**: light, dark, or follow-system mode; custom primary color, income/expense colors, home background and opacity, and primary currency card color.
- **Home-screen widgets**: overview, quick entry, and multi-tool calculator; widgets refresh after theme changes.
- **Financial calculators**: compound interest, Chinese personal income tax, savings goal, installment true APR, and DCA calculators, plus a formula/algorithm reference.
- **Update checks**: optional startup check, manual check, and configurable Gitee check repository, GitHub download repository, and proxy source.

## Privacy and Data Safety

- **Local and controllable**: no account, ad SDK, or analytics. Ledger, gift, asset, category, settings, and album data live in app-private storage by default. In Basic mode, ledger data does not leave the device.
- **Optional network use**: update checks can be turned off. AI analysis, OCR, and COS/WebDAV backup require your configuration and action, and requests go to the endpoint or storage you specify. The developer does not keep your ledger or keys.
- **Permissions on demand**: camera/storage for photos and import/export; notification access for automatic bookkeeping; network for update checks and features you enable. Notification access can be revoked in system settings at any time.
- **AI and backup boundaries**: AI analysis sends per-currency aggregates, not raw transactions or notes; OCR sends the images you select; backups can use AES-256-GCM, and restores create a safety copy first.
- **Deletion controls**: transactions are hard-deleted with SQLite `secure_delete`; local backups are overwritten; COS backups are verified gone after deletion.
- **Full policy**: the in-app **Settings → About → Privacy Policy** is authoritative; the source text is in [PrivacyPolicy.kt](app/src/main/java/com/inkqilin/ledger/ui/screens/PrivacyPolicy.kt).
- **Security reports**: use GitHub’s private vulnerability reporting (Security → Report a vulnerability). Do not post sensitive data or working exploit details in a public issue.

## Tech Stack

| Technology | Purpose |
| --- | --- |
| Kotlin 1.9.22 | Language |
| Jetpack Compose / Material 3 | Declarative UI and design system |
| Room 2.6.1 | Local database |
| DataStore | Preferences and configuration |
| Navigation Compose | Screen navigation |
| WorkManager | Recurring bill checks, automatic backups, and other background work |
| Apache POI 5.2.3 | Excel reading/writing and templates |
| OkHttp 4.12.0 | Network requests |
| KoalaPlot | Charts |
| Android Gradle Plugin 8.2.2 / Gradle 8.5 | Build |

## Requirements

- **Android Studio** Hedgehog (2023.1.1) or newer
- **JDK** 17
- **Android SDK** compileSdk 34, build-tools 34.0.0
- **Minimum device** Android 8.0 (API 26)
- Optional **ADB** for installing debug builds and collecting logs

## Quick Start

### 1. Clone

~~~bash
git clone https://github.com/Murchey/inkqilin-ledger.git
cd inkqilin-ledger
~~~

### 2. Build and run

~~~bash
# Unit tests
./gradlew testDebugUnitTest

# Debug APK
./gradlew assembleDebug

# Release APK (signed with the public debug key)
./gradlew assembleRelease

# Install on a connected device
./gradlew installDebug
~~~

On Windows, use `.\gradlew.bat` instead of `./gradlew`. You can also open the project in Android Studio and click **Run**, or use the local build scripts:

- `build_debug_apk.bat`: builds a debug APK under `dist/`;
- `build_release_apk.bat [versionName] [versionCode]`: builds a release APK under `dist/release/`, signed with the public debug key. `versionName` and `versionCode` default to the values in `app/build.gradle.kts`; pass arguments only for temporary local testing, and an upgrade install needs a `versionCode` higher than the installed one.

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
The release APK is written to `app/build/outputs/apk/release/app-release.apk`.

> `settings.gradle.kts` already configures Alibaba Cloud Maven mirrors for builds in China; GitHub Actions prefers the official repositories.
>
> GitHub Actions is currently used for manual builds and releases only (see [RELEASING.md](.github/RELEASING.md); supports release and debug build types). It does not run automatically on pull requests or normal pushes, so please run tests locally before opening a PR.

## Contributing

We welcome bug reports, feature suggestions, documentation fixes, and code. Code contributions follow **issue first, then signed commits and a pull request**.

### 1. Open an issue first

- Search existing issues, then use one of the issue templates: [New issue](https://github.com/Murchey/inkqilin-ledger/issues/new/choose).
- For larger features, data-model changes, or behavior changes, align on the approach in the issue before implementing.
- Include the app version, device/OS, mode, and reproduction steps. Redact names, card numbers, and amounts from screenshots or logs.
- Gitee is a code mirror only. Issues are not enabled on the Gitee repository; please use the GitHub issue templates above.

Issue templates:

| Template | Use for |
| --- | --- |
| Bug report | Reproducible crashes, errors, wrong data, or UI problems |
| Feature request | New features, UX improvements, or product ideas |
| Usage question | Configuration, import/export, backup, or restore questions |
| Documentation | Errors or improvements in the README, contributing guides, comments, or release notes |

### 2. Fork and create a branch

~~~bash
git clone https://github.com/<your-name>/inkqilin-ledger.git
cd inkqilin-ledger

git remote add upstream https://github.com/Murchey/inkqilin-ledger.git
git fetch upstream

git switch -c fix/issue-123 upstream/main
~~~

Keep each pull request focused on one change. Branch prefixes such as `fix/`, `feat/`, and `docs/` are recommended.

### 3. Sign your commits

Every commit must satisfy both requirements:

1. **DCO sign-off**: the commit message includes `Signed-off-by: Name <email>`, added automatically by `git commit -s`. The identity must match the commit author.
2. **Cryptographic signature**: sign with a GPG or SSH key so the commit shows **Verified** on GitHub.

~~~bash
# After configuring GPG or SSH signing: -s adds DCO, -S signs the commit
git commit -s -S -m "fix: restore month after editing a transaction"
~~~

See [CONTRIBUTING_EN.md](CONTRIBUTING_EN.md) for key generation, GitHub setup, and verification. If you amend or rebase, re-sign and verify every commit; do not leave unsigned or invalid signatures in the pull request. If you cannot configure signing yet, explain in the issue first so a maintainer can help.

### 4. Push and open the PR

~~~bash
git push -u origin fix/issue-123
~~~

Open a pull request against `main` in `Murchey/inkqilin-ledger`, and link the issue with `Closes #<issue-number>`. The PR template asks for a summary, verification, and screenshots.

Before merging, confirm:

- [ ] An issue was opened or linked, and the scope is clear;
- [ ] `./gradlew testDebugUnitTest` and `./gradlew assembleDebug` pass locally;
- [ ] UI or interaction changes include test-device screenshots or recordings;
- [ ] Every commit is GPG/SSH signed and includes `Signed-off-by`;
- [ ] No API keys, signing private keys, real bills, or real contacts are included;
- [ ] Affected documentation was updated.

See [CONTRIBUTING_EN.md](CONTRIBUTING_EN.md) for the full workflow, signing setup, coding conventions, and testing expectations. Chinese contributors can read [CONTRIBUTING.md](CONTRIBUTING.md).

## Recent Updates

### V1.8.1 (December 2026)

- **Bill import**: Alipay rows with a closed transaction status and WeChat rows marked as fully refunded are now skipped, so fully refunded payments are no longer imported.

### V1.8.0 (December 2026)

- **Bank cards and accounts**: bank balance summary, credit-card repayments, repayment/transfer entries moving balances across both accounts, a vertically swipeable card stack on Home, and an earlier payment-account selector in new entries.
- **Notifications and accounts**: notification bookkeeping can target chosen accounts; statistics can be filtered by account.
- **AI / OCR**: unified AI service configuration with OpenAI Chat Completions, OpenAI Responses, and Anthropic Messages; the OCR switch moved into feature switches.
- **Bookkeeping and settings**: configurable accounting month start; expanded/collapsed settings sections survive navigating back.
- **Widgets**: immediate refresh and matching colors after theme changes.
- **Builds and releases**: manual GitHub Actions builds with the public debug key, draft releases, and `SHA256SUMS` verification.

See [Releases](https://github.com/Murchey/inkqilin-ledger/releases) for more.

## Support

If this project helps you, please consider giving it a star.

[![GitHub Stars](https://img.shields.io/github/stars/Murchey/inkqilin-ledger?style=social)](https://github.com/Murchey/inkqilin-ledger/stargazers)

[![Star History Chart](https://api.star-history.com/svg?repos=Murchey/inkqilin-ledger&type=Date)](https://star-history.com/#Murchey/inkqilin-ledger&Date)

## License

Licensed under the [GNU General Public License v3.0](LICENSE).
