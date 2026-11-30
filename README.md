# Budget Tracker (Android)

A personal budget app for you, your family and friends. Each person signs in with their own Google account and gets a private tracker. Every phone signed in to the same account shows the same data, kept in sync.

- Type spending the way you'd say it: `path 3.25, washing 5, nj transit 5, patel groceries 50`
- Items are sorted into categories automatically (movie → Entertainment, uber eats → Food & drinks). Change one once and it's remembered.
- One-tap buttons with fixed prices (PATH $3.25, NYC Subway $3.00). Typing just `path` uses the button price.
- Totals for today, this week, month and year, each compared with the same point last period
- Monthly budget: what's left, a safe amount to spend per day, and where the month is heading
- Insights for Day/Week/Month/Year: chart, categories, top items, average per day, no-spend days
- Entries list with search. Tap an entry to edit or delete it (with Undo).
- Backup and restore as a file (the same format as the browser version), plus Save as CSV for Excel or Sheets
- Works offline and syncs when the phone is back online. Two phones adding at the same time don't overwrite each other.
- Settings → **Delete account** removes the account and all its data, which Google Play requires for apps with sign-in.

**How it's built:** Kotlin + Jetpack Compose, Firebase Authentication (Google sign-in), Cloud Firestore. Package name: `app.budgettracker.android`.

**Is it safe?**
- Sign-in uses Android's standard Google account picker. The app never sees anyone's password.
- The app only asks for name and email, no sensitive Google permissions, so Google doesn't show an "unverified app" warning.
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

### 5. Run it on your Pixel 7a
Open the `BudgetTracker` folder in Android Studio and let Gradle sync. If sync complains about a plugin version, copy the versions from your A-List Tracker project's build files. Then press **Run** with the Pixel 7a connected, and tap **Sign in with Google**. Sign in with the same account on your other phone and you'll see the same data.

---

## Publishing to Play (internal testing, same as A-List Tracker)

1. **Play Console → Create app** → name `Budget Tracker`, App, Free.
2. In Android Studio: **Build → Generate Signed App Bundle** and create a new keystore for this app. Back up the `.jks` file and its passwords, for example to Google Drive. You can't publish updates without them.
3. **Test and release → Internal testing → Create new release** and upload the `.aab`.
4. **Important for Google sign-in:** go to **Test and release → Setup → App integrity → App signing**, copy the **SHA-1 of the app signing key certificate**, and add it in **Firebase → Project settings → Your apps → Add fingerprint**. Add the upload key's SHA-1 as well. Without this, sign-in works from Android Studio but fails in the Play version.
5. **Testers tab:** create an email list with family and friends' Gmail addresses (up to 100), save, and send them the opt-in link.
6. Fill in the app content forms:
   - **Privacy policy URL:** host `PRIVACY.md`, for example on GitHub. Put your contact email in it first.
   - **Data safety:**
     - collects email address (account management) and financial info that users enter themselves (purchase history, app functionality)
     - encrypted in transit; not shared
     - users can delete their account
   - **Delete account URL:** host `DELETE_ACCOUNT.md` and paste its link.
   - **Ads:** no.
   - **Target audience:** 18+.

### Updating later
In `app/build.gradle.kts`, raise `versionCode` (2, 3, …) and `versionName`. Then build a new signed bundle and upload it to internal testing. Everyone's data stays in their accounts.

### If someone emails asking to delete their account
In the Firebase console:
1. **Authentication → Users**: find their email, copy their **User UID**, and delete the user.
2. **Firestore Database → Data → users → that UID**: delete the document and its contents.

---

## Cost
Firestore's free tier is 50,000 document reads and 20,000 writes per day. The app stores one document per person per month, so a family group stays far below that.

## Where data lives
```
users/{uid}/months/{yyyy-MM}   one document per month holding that month's expenses
users/{uid}/meta/settings      budget, one-tap buttons, learned categories
```
