# Budget Tracker (Android)

![Version](https://img.shields.io/badge/version-1.0.12-blue) ![Platform](https://img.shields.io/badge/platform-Android-brightgreen) ![Built with](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF)

**Current release: 1.0.12** (build 13). See [What's new](#whats-new) below.

A personal budget app for you, your family and friends. Each person signs in with their own Google account and gets a private tracker. Every phone signed in to the same account shows the same data, kept in sync.

## Features

- **Add by typing:** tap **+** and write spending the way you'd say it: `coffee 4.50, groceries 32, bus 2.90`. Pick Today, Yesterday or any date.
- **Automatic categories** with their own icons and colours (movie → Entertainment, uber eats → Food & drinks). Change one once and it's remembered.
- **One-tap buttons** with fixed prices that each person sets up (e.g. Bus fare $2.90). Typing just the button name uses its price.
- **Home:** this month at a glance with a budget ring, plus today, this week and this year compared with the same point last period. Recent entries, income, savings goals, category limits and upcoming bills sit below.
- **Entries:** search, filter by period or category, sort by newest, oldest or largest, and swipe to delete (with Undo).
- **Insights:** pick a category and a period, compare with the previous period or the same period last year, and see charts by category over time.
- **Monthly budget:** what's left, a safe amount to spend per day, and where the month is heading.
- **Settings:** a short list of pages (budget, categories, currency, appearance, data and backup, help) plus a Profile page with your Google photo.
- **Your look:** light, dark or black mode and your choice of accent colour.
- **Quick add:** your one-tap buttons right on Home. Tap to add today; long-press to add it as unaccounted.
- **Unaccounted spends:** mark an entry "Unaccounted" and it stays out of every total and your budget. A switch at the bottom of Home shows them. You can name who will pay you back and mark it **Paid back** later.
- **Notes** on entries, and search finds them.
- **Receipts:** attach up to 5 photos or PDFs to an entry, just for reference (the app doesn't read them). Take a photo, pick one from the gallery, or choose a PDF. Photos keep their full resolution (saved as JPEG quality 90, so small print stays sharp) and live in a hidden app folder in the person's own Google Drive, so they show on every phone and don't cost anything. Tap one to zoom in, or Share it.
- **Rollover:** optionally carry what's left of last month's budget into this month, or set a budget for just one month.
- **Weekly summary** notification on Sundays (off by default) and a **no-spend streak** on Home.
- **Currency converter** (Settings) using daily reference exchange rates, with the last rate kept for offline use.
- **Backup and restore** as a file (the same format as the browser version), plus Save as CSV for Excel or Sheets.
- **Works offline** and syncs when the phone is back online. Two phones adding at the same time don't overwrite each other.
- **App lock** with fingerprint or screen lock, and a daily reminder.
- Settings → Profile → **Delete account** removes the account and all its data, which Google Play requires for apps with sign-in.

## What's new

### 1.0.12
- Receipts: attach photos or PDFs to an entry (add sheet or Edit entry). Kept at full quality in your Google Drive. Entries with a receipt show a small receipt mark.

### 1.0.8
- Unaccounted spends with reimbursable tracking, Quick add on Home, notes and note search.
- Monthly rollover and per-month budgets, weekly summary notification, no-spend streak.
- Currency converter with daily rates.
- Fixed hard-to-read text on dark themes.

### 1.0.3 – 1.0.7
- Smaller updates and fixes; see the commit history.

### 1.0.2
- New look: a hero card for this month, a floating **+** button with an add sheet, category icons and colours, cards and smoother transitions.
- Entries: search, period, category and sort filters, and swipe to delete.
- Insights: category filter, compare with the previous period or last year, category mix over time and a category ring chart.
- Settings regrouped into short pages, with a new Profile page and Google photo.

### 1.0.1
- A date button when adding spending, so past days are easy to log.
- More India-friendly food, grocery and transport words for automatic categories.
- Calmer comparisons when there is nothing to compare with.
- Sign-in errors now show a short code to help fix problems.
- Offline spending cache is kept out of phone backups.

### 1.0.0
- First release for family and friends.

**How it's built:** Kotlin + Jetpack Compose, Firebase Authentication (Google sign-in), Cloud Firestore. Package name: `app.budgettracker.android`.

**Is it safe?**
- Sign-in uses Android's standard Google account picker. The app never sees anyone's password.
- The app only asks for name and email at sign-in. The first time someone adds a receipt, Google asks once to let the app use **its own hidden folder** in their Drive (`drive.appdata`). That permission can't see any of their other Drive files, and it is a non-sensitive scope, so Google doesn't show an "unverified app" warning.
- The database rules let each person read and write only their own data.

---

## One-time setup (about 20 minutes)

### 1. Create the Firebase project (free, no card needed)
1. Go to https://console.firebase.google.com and click **Create a project**. Call it `budget-tracker`. You can turn Google Analytics off.
2. Click **Add app → Android**.
   - Package name: `app.budgettracker.android`
   - App nickname: Budget Tracker
   - Debug SHA-1: in Android Studio, open the Gradle panel → **app → Tasks → android → signingReport** (or run `./gradlew signingReport` in the Terminal tab). Copy the **SHA1** listed under `Variant: debug`.
3. Skip the download for now and finish the wizard.

### 2. Turn on Google sign-in
**Build → Authentication → Get started → Sign-in method → Google → Enable**, pick your support email, and **Save**.

### 3. Create the database and lock it down
1. **Build → Firestore Database → Create database** → Standard edition → location `nam5 (United States)` → **Start in production mode**.
2. Open the **Rules** tab, replace everything with the contents of `firestore.rules` from this project, and click **Publish**.

### 4. Add the config file to the project
**Project settings (gear icon) → Your apps → Budget Tracker → download `google-services.json`** and put it in the `app/` folder:
```
BudgetTracker/app/google-services.json
```
Download it after step 2. That way it includes the sign-in client the app needs. If the build says `default_web_client_id` is missing, download the file again.

### 5. Turn on receipts (Google Drive)
Receipts are stored in each person's own Google Drive, so the Cloud project behind Firebase needs the Drive API:
1. Open https://console.cloud.google.com and pick the Firebase project (`budget-tracker-65f86`).
2. **APIs & Services → Library → Google Drive API → Enable.**
3. **Google Auth Platform → Data Access → Add or remove scopes**, tick `.../auth/drive.appdata` ("See, create, and delete its own configuration data in your Google Drive"), **Update**, then **Save**.

Nothing else is needed: Firebase already created the Android OAuth clients (one per SHA-1) that the Drive permission uses. Until step 2 is done, adding a receipt shows "Receipts aren't switched on for the app yet".

### 6. Run it on your Pixel 7a
Open the `BudgetTracker` folder in Android Studio and let Gradle sync. If sync complains about a plugin version, copy the versions from your A-List Tracker project's build files. Then press **Run** with the Pixel 7a connected, and tap **Sign in with Google**. Sign in with the same account on your other phone and you'll see the same data.

---

## Publishing to Play (internal testing, same as A-List Tracker)

1. **Play Console → Create app** → name `Budget Tracker`, App, Free.
2. In Android Studio: **Build → Generate Signed App Bundle** and create a keystore for this app the first time only (after that, always reuse it, never create a new one). Back up the `.jks` file and its passwords, for example to Google Drive. You can't publish updates without them.
3. **Test and release → Internal testing → Create new release** and upload the `.aab`.
4. **Important for Google sign-in:** go to **Test and release → Setup → App integrity → App signing**, copy the **SHA-1 of the app signing key certificate**, and add it in **Firebase → Project settings → Your apps → Add fingerprint**. Add the upload key's SHA-1 as well. Without this, sign-in works from Android Studio but fails in the Play version.
5. **Testers tab:** create an email list with family and friends' Gmail addresses (up to 100), save, and send them the opt-in link.
6. Fill in the app content forms:
   - **Privacy policy URL:** use the hosted policy page (`PRIVACY.md` here is only a pointer).
   - **Data safety:**
     - collects email address (account management) and financial info that users enter themselves (purchase history, app functionality)
     - receipts: photos/PDFs the person attaches go to their own Google Drive (app folder), not to the developer. Review whether Play's form needs **Photos** / **Files and docs** for this
     - encrypted in transit; not shared
     - users can delete their account
   - **Delete account URL:** use the hosted delete-account page (same text as `DELETE_ACCOUNT.md`).
   - **Ads:** no.
   - **Target audience:** 18+.

### Updating later
In `app/build.gradle.kts`, raise `versionCode` (currently 13) and `versionName` (currently 1.0.12), and add a line to **What's new** above. Then build a new signed bundle and upload it to internal testing. Everyone's data stays in their accounts.

### If someone emails asking to delete their account
In the Firebase console:
1. **Authentication → Users**: find their email, copy their **User UID**, and delete the user.
2. **Firestore Database → Data → users → that UID**: delete the document and its contents.
3. Receipts are in the person's own Google Drive, which you can't reach. Tell them to remove them in **Google Drive → Settings → Manage apps → Budget Tracker → Options → Delete hidden app data**.

---

## Cost
Firestore's free tier is 50,000 document reads and 20,000 writes per day. The app stores one document per person per month, so a family group stays far below that.

## Where data lives
```
users/{uid}/months/{yyyy-MM}   one document per month holding that month's expenses
users/{uid}/meta/settings      budget, one-tap buttons, learned categories
```
Receipts aren't in Firestore: each entry keeps only the Drive file ids (`rc`). The pictures are in the person's Google Drive, hidden app folder (`appDataFolder`), and a copy is cached on each phone after it's first opened.
