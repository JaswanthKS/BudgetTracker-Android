<p align="center">
  <img src="play-icon-512.png" alt="Budget Tracker icon" width="96" height="96">
</p>

<h1 align="center">Budget Tracker</h1>

<p align="center">
  A simple, private expense tracker for Android. Type what you spent the way you'd say it and see where your money goes.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/version-1.1.0-blue" alt="Version 1.1.0">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-brightgreen" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF" alt="Kotlin and Jetpack Compose">
  <img src="https://img.shields.io/badge/Firebase-Auth%20%7C%20Firestore-FFCA28" alt="Firebase">
</p>

---

[Android build](app/build.gradle.kts) · **1.1.0** (code 16) · [Changelog](CHANGELOG.md) · [Privacy](PRIVACY.md) · [Account deletion](DELETE_ACCOUNT.md)

Each person signs in with their own Google account and gets a private tracker, or uses it without an account with everything kept on the phone. Every phone signed in to the same account shows the same data, kept in sync, and it works offline. There's no bank linking and no ads.

## Contents

- [Features](#features)
- [Tech stack](#tech-stack)
- [Project structure](#project-structure)
- [Build and run](#build-and-run)
- [Firebase setup](#firebase-setup)
- [Releasing to Google Play](#releasing-to-google-play)
- [Where data lives](#where-data-lives)
- [Privacy and account deletion](#privacy-and-account-deletion)

## Features

**Adding spending**
- **Type it naturally:** tap **+** and write `coffee 4.50, groceries 32, bus 2.90`. Pick Today, Yesterday or any date.
- **Automatic categories** with their own icons and colours (movie → Entertainment, uber eats → Food & drinks). Change one once and it's remembered. Works for US and India spending words.
- **One-tap buttons** with fixed prices that each person sets up, shown as a **Quick add** row on Home and on a home-screen widget.
- **Voice:** tap the microphone and say it instead.
- **Tags:** add `#goa-trip` to anything to total it across categories.
- **Split** one purchase over several categories, or with someone who owes you a share.
- **Notes** and **receipts** on entries. Attach up to 5 photos or PDFs per entry, kept at full quality in a hidden app folder in the person's own Google Drive.
- **Unaccounted spends** that stay out of every total and the budget, with who owes you and a **Paid back** mark.
- **Paid with:** pick Cash, Credit card, Debit card and so on, or add your own cards and accounts with a color, last 4 digits and bill due date. Set a default, or type it: `uber 20 amex yesterday`. Insights shows the split.

**Seeing where it goes**
- **Home:** this month's budget at a glance, a safe amount per day, where the month is heading, and today, this week and this year compared with the same point last period.
- **Entries:** search (including notes and payment method), filter by period, category, payment method or counted/unaccounted, sort, and swipe to delete with Undo.
- **Calendar:** each day's spending at a glance, with no-spend days and bills to come.
- **Insights:** totals per tag, and charts by category over time, compared with the previous period or the same period last year.
- **Rewind:** a month or the whole year in a few big numbers, shareable as an image.

**Planning**
- Monthly budget with optional **rollover** or a budget for just one month.
- **Month start:** budget from payday to payday instead of calendar months.
- **Bills and subscriptions** that repeat weekly to yearly, with what subscriptions cost in a year.
- **Category limits**, **income** and **savings goals**.
- Optional morning alerts for bills and credit card payments due and categories near their limit, a **weekly summary** on Sundays and a **no-spend streak**.
- **Per-person currency** and a USD/INR **currency converter** with daily reference rates (last rate kept for offline use).

**Look and safety**
- Material 3 Expressive design with **wallpaper colours** (Android 12+), accent colours, light/dark/black modes and ten "sky" themes.
- **App lock** with fingerprint or screen lock, and a daily reminder.
- **Backup and restore** to a file, and **Save as CSV** for Excel or Sheets, and **import from CSV**.
- **Delete account** in Settings → Profile removes the account and all its data.

## Tech stack

| Area | What's used |
| --- | --- |
| Language and UI | Kotlin, Jetpack Compose, Material 3 |
| Sign-in | Firebase Authentication with Google, via Android Credential Manager |
| Data sync | Cloud Firestore (offline cache, per-user security rules in [`firestore.rules`](firestore.rules)) |
| Receipts | Google Drive API, app's own hidden folder only (`drive.appdata` scope) |
| Crash reports | Firebase Crashlytics (release builds only, no entry data sent) |
| Widget | Jetpack Glance |
| Build | Gradle 8.11 (Kotlin DSL), Android Gradle Plugin 8.10, JDK 17 |
| SDK levels | minSdk 26 (Android 8.0), target and compile SDK 36 |

## Project structure

```
app/src/main/java/app/budgettracker/android/
├── MainActivity.kt         entry point
├── BudgetViewModel.kt      app state shared by every screen
├── data/                   parsing, budget maths, Firestore sync, receipts, reminders, rates, backup
├── ui/                     Compose screens (Home, Entries, Insights, Settings, add sheet, theme)
└── widget/                 home-screen widget
firestore.rules             database security rules (each person can only reach their own data)
PRIVACY.md                  pointer to the hosted privacy policy
DELETE_ACCOUNT.md           how to delete an account and its data
```

## Build and run

**You need:** Android Studio (recent stable), JDK 17 (bundled with Android Studio), and a `google-services.json` for your Firebase project in `app/` (see [Firebase setup](#firebase-setup)). That file is gitignored, so a fresh clone won't build until you add it.

Open the project folder in Android Studio, let Gradle sync, connect a phone and press **Run**. From a terminal:

```bash
./gradlew assembleDebug          # debug APK
./gradlew installDebug           # install the debug build on a connected phone
./gradlew installReleaseTest     # shrunk release build, signed with the debug key, for testing
./gradlew signingReport          # print SHA-1 fingerprints for Firebase
```

On Windows use `gradlew.bat` instead of `./gradlew`. Release bundles for Play are signed in Android Studio (see below).

## Firebase setup

One-time setup for a new Firebase project. The free Spark plan is enough.

1. **Create the project** at the [Firebase console](https://console.firebase.google.com) and add an Android app with package name `app.budgettracker.android`. Add your debug SHA-1 from `./gradlew signingReport`.
2. **Turn on Google sign-in:** Authentication → Sign-in method → Google → Enable.
3. **Create Firestore** in production mode, then paste [`firestore.rules`](firestore.rules) into the Rules tab and publish.
4. **Download `google-services.json`** (after step 2, so it includes the sign-in client) and put it in `app/`. If the build says `default_web_client_id` is missing, download it again.
5. **Turn on receipts:** in the [Google Cloud console](https://console.cloud.google.com) for the same project, enable the **Google Drive API**, then under Google Auth Platform → Data Access add the `.../auth/drive.appdata` scope. Until then, adding a receipt shows "Receipts aren't switched on for the app yet".

## Releasing to Google Play

1. Raise `versionCode` and `versionName` in [`app/build.gradle.kts`](app/build.gradle.kts) and add the release to [CHANGELOG.md](CHANGELOG.md).
2. In Android Studio: **Build → Generate Signed App Bundle**, using the existing upload key. Never create a new key for an update, and keep a backup of the `.jks` and its passwords.
3. Upload the `.aab` to the testing track in Play Console.
4. **Google sign-in on Play builds:** add the SHA-1 of the Play **app signing key** (Play Console → App integrity → App signing) and the upload key to the Firebase app's fingerprints. Without them, sign-in works from Android Studio but fails in the Play version.
5. In Play's app content forms, use the hosted [privacy policy](https://apps.spacecuriosity.com/budget-tracker/privacy/) and [delete-account page](https://apps.spacecuriosity.com/budget-tracker/delete-account/).

## Where data lives

```
users/{uid}/months/{yyyy-MM}   one document per month holding that month's expenses
users/{uid}/meta/settings      budget, one-tap buttons, learned categories, payment methods
```

Receipts aren't in Firestore: each entry keeps only the Drive file ids (`rc`). The files live in the person's Google Drive hidden app folder (`appDataFolder`), and a copy is cached on each phone after it's first opened.

The app stores one document per person per month, so a family group stays far below Firestore's free daily limits.

## Privacy and account deletion

- Sign-in uses Android's standard Google account picker; the app never sees a password and only asks for name and email.
- The Drive permission (`drive.appdata`) can only reach the app's own hidden folder, not any other Drive files.
- Firestore rules let each person read and write only their own data.
- Privacy policy: https://apps.spacecuriosity.com/budget-tracker/privacy/
- Delete your account: in the app under Settings → Profile → Delete account, or see https://apps.spacecuriosity.com/budget-tracker/delete-account/

**Handling an emailed deletion request:** in Firebase, delete the user under Authentication → Users, then delete `users/{uid}` in Firestore. Receipts are in the person's own Drive, so point them to Google Drive → Settings → Manage apps → Budget Tracker → Options → Delete hidden app data.
