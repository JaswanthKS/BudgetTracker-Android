# CLAUDE.md

Budget Tracker: a native Android app (Kotlin, Compose, Material 3) for logging spending. Data lives in Firestore for signed-in users, or in one file on the phone for people who use it without an account. Code tour and setup: `README.md`.

## How to work

- Do what was asked. If you notice other work worth doing, list it at the end and leave it alone.
- For a feature that touches several screens, or anything touching saving, sync or sign-in, give a short plan first. For a new look, show a mock-up before any code.
- When a screenshot or sketch is attached, work from it, and say what in it doesn't match the current app.
- Say plainly what you tested and what still needs checking on a phone. Never report a UI change as working if you only compiled it.

## Testing

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
./gradlew assembleReleaseTest   # the shrunk release build, signed with the debug key
```

- GitHub Actions runs the tests and both builds on every push, with a placeholder Firebase file.
- Put money, date and parsing logic in plain functions in `data/`, with `today` passed in as a parameter, and add a test.
- `BackupTest` fails if a new `Settings` or `Expense` field isn't filled in there or is lost in a backup.
- Cloud saving (`Repo`), sign-in and restoring in `BudgetViewModel` have no tests. Check those on a phone.
- Check the shrunk build when you add a library, reflection or anything that reads class names.
- A build needs `app/google-services.json`, which is git-ignored. If it is missing, use a placeholder and never commit it. Sign-in won't work with the placeholder.
- Docs-only changes need no build.

## Data safety

This is people's money history, so these matter more than speed.

**Saving**
- `Repo` never replaces a whole month or the whole settings document. Entries go in and out with `arrayUnion` and `arrayRemove`, and settings are merged one field at a time. Keep it that way, or two phones will wipe out each other's entries.
- `arrayRemove` must match what the server holds exactly. Use `storedForm`, not a rebuilt map.
- Every change goes through the `Store` interface, so it works both signed in (`Repo`) and without an account (`LocalStore`).

**Adding a field to `Expense`.** Update `toMap()` and `fromMap()` in `data/Models.kt`. Backups and the no-account file use the same map. Write the field only when it is set, and read a missing one as its default.

**Adding a setting that follows the person.** Update all of these, or it is silently lost:
1. `Settings`, its `toMap()` and `fromMap()` in `data/Models.kt`
2. The `Store` interface and `LocalStore` in `data/LocalBudget.kt`, and `Repo`
3. `encodeBackup` in `data/Backup.kt`
4. `importBackup` in `BudgetViewModel.kt`, which also merges a no-account budget into an account after sign-in

An older version of the app drops fields it doesn't know when it edits an entry. Mention this when you add one. If an older version would misread the new data, store it under a new key, as `otherBills` does for bills that aren't monthly.

**Without an account**
- That data must stay out of Google's cloud backup. A new file or preference holding spending goes in both `res/xml/data_extraction_rules.xml` and `res/xml/backup_rules.xml`.
- After sign-in the phone's copy is removed only once the server has answered. Never write over a file that couldn't be read: set it aside.
- The widget never writes to the file. It uses `LocalBudget.leave`.

**Accounts**
- Delete account must also remove anything new you store, including receipts in Drive.
- Never publish Firestore rules. Edit `firestore.rules` and leave publishing to the owner.

## App rules

- **Totals:** income and unaccounted entries never count toward spending, the budget, limits or Insights.
- **Budget month:** it can start on a payday. Use `monthStartOf`, `budgetMonthOf` and `monthSpan`, never `withDayOfMonth(1)`.
- **Month-end estimate:** bills count once. Only everyday spending is projected, and nothing shows for the first 4 days.
- **Weeks** start on Monday.
- **Recurring bills** are counted from their start date, so a bill on the 31st never drifts.
- **Currency** is each person's choice. Use `money()` and `moneyShort()`, never a hard-coded `$`. Category words cover both US and India spending.
- **New users** start with no one-tap buttons. Never add anyone's personal items as defaults or examples.
- **Payment methods:** removing or hiding one never changes old entries. Store at most the last 4 digits of a card.
- **Receipts** are for reference only. Keep full resolution, and keep them in the person's own Drive (`drive.appdata`).
- No bank linking, ads or analytics.

## Privacy

- Crash reports and feedback logs never include entry names, amounts, notes or emails. Use `Report.problem` and `Diagnostics`.
- The exchange-rate request sends only the two currency codes.

## UI

- Use the theme colors, not hard-coded black or white text.
- There are two themes, Light and Black. Check changes in both. Colors the Material scheme has no slot for are in `LocalEmber`.
- A page with the orange top starts with `Hero`, then `SheetColumn`. Other pages add `statusBarsPadding()` themselves.
- End every page with `BottomSpace()`.
- A page behind You uses `SubPage`, with `SettingRow`, `SwitchRow` and one `PageButton` from `ui/SettingsParts.kt`. Forms open in a dialog.

## Dependencies

- Keep the Google services plugin at 4.4.2. Version 4.6.0 broke sign-in on debug builds in a sister app.
- Kotlin, the Compose compiler and the Android Gradle plugin move together, in their own change.

## Git and releases

- Branch from `main` as `feature/`, `fix/`, `docs/` or `chore/`. Push branches only. The owner tests on a phone, merges, tags and publishes releases, unless they ask you to.
- Commit subjects are short and imperative. No co-author lines, "Generated by" footers or session links in commits, PRs or comments.
- This repo is public. Never commit keys, tokens, `google-services.json`, personal emails, local paths or real spending.
- Every build meant for Play raises `versionCode` and `versionName` in `app/build.gradle.kts` in the same change, without being asked. Play rejects a reused `versionCode`.
- With a version change, update `CHANGELOG.md` and the version in the README. Write changelog entries for users, not developers.
- If a change affects what is stored or sent, say that the hosted privacy page, the delete-account page and Play's Data safety form need the same edit.
- Release bundles are signed by the owner in Android Studio.
- Never create or replace a signing key, and never ask for keystore passwords.
