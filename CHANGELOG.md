# Changelog

All releases of Budget Tracker. Version numbers match `versionName` (and `versionCode`) in `app/build.gradle.kts`.

## 1.2.0 (17)
- New look: a bold orange top with your month as a rising line, clearer lists and simple colored icons.
- Two themes, **Light** and **Black** (true black, for OLED screens). Pick one under You → Theme. They replace the accents, wallpaper colors and skies. Until you pick, the app matches your phone; if you used Light, Dark or Black before, that carries over.
- Home shows what matters now: this month, your one-tap buttons and your latest entries. Budget details, limits, bills, income, savings goals and Rewind moved to Insights.
- The same thing bought twice in a day is one row, such as “Dryer ×2”. Tap it to see each one.
- Entries: categories are one tap away, and search and filters open from the top. Unaccounted spending, who owes you and **Mark as paid back** are here too, under Unaccounted.
- Home shows one line for unaccounted spending when there is some this month, or when someone still owes you. Tap it to see the entries.
- Insights: tap a category to look at it alone, and charts start at your first entry instead of showing empty months.
- Every settings page is redesigned. Budget, category limits, one-tap buttons, savings goals and alerts each have their own page, and buttons can be moved up or down.
- Edit entry opens as a full sheet, with the item and amount at the top, one-tap dates and everything else in simple rows.
- Settings is now called **You**. The tabs stay in place while you scroll, with + always in the middle.

## 1.1.0 (16)
- Calendar: a month view in Entries. Darker days cost more, a tick marks a no-spend day and a dot marks a bill to come. Tap a day to see its entries or add to it.
- Split a purchase: from Edit entry, divide one amount over several categories, or mark a share as owed to you (saved as unaccounted).
- Bills and subscriptions: bills can repeat every week, 2 weeks, month, 3 months or year, can be edited, and subscriptions show what they cost in a year.
- Use without an account: everything stays on the phone and out of Google's cloud backup. Sign in later from Settings → Profile and it is all added to your account.
- Voice: tap the microphone in the add sheet and say `coffee 4.50, taxi 20`. The phone's own speech screen does the listening.
- Tags: type `hotel 120 #goa-trip` or use the Tags box. Filter by tag in Entries, and see totals per tag in Insights.
- Month starts on: pick your payday, and the budget, limits, totals, Insights and Rewind follow it.
- Import from CSV: bring in entries from another app, a bank or a spreadsheet, with a check before anything is added. Rows already here are skipped.

## 1.0.14 (15)
- Your own payment methods: add as many cards and accounts as you use in Settings → Payment methods, or with **+ Add new** in the Paid with dropdown. Each can have a color, its last 4 digits and, for credit cards, a bill due date.
- Edit, reorder, hide or remove methods. Renaming one updates the entries that used it; hiding or removing one leaves them as they are.
- Default payment method, used for new spending, one-tap buttons and the widget.
- Type how and when you paid: `uber 20 amex yesterday`. The preview shows what was understood.
- Entries: filter by payment method. Insights shows each method in its own color.
- Bill alerts also remind you 3 days before, the day before and on the day a credit card bill is due.

## 1.0.13 (14)
- Paid with: pick Cash, Credit card, Debit card, Gift card, Rewards or Other from a dropdown when adding spending or in Edit entry. It shows on entry rows, can be searched in Entries, and Insights breaks the period down by payment method.
- Home: the Show unaccounted switch now sits above the unaccounted list, so the list opens right below it.

## 1.0.12 (13)
- Receipts: attach up to 5 photos or PDFs to an entry from the add sheet or Edit entry. Photos keep full resolution (JPEG quality 90) and are stored in a hidden app folder in your own Google Drive. Entries with a receipt show a small receipt mark.

## 1.0.11 (12)
- Material 3 Expressive redesign: floating toolbar, tonal headline cards, expressive category shapes, segmented lists and connected button groups.
- Wallpaper colours (Material You) on Android 12 and newer, on by default for anyone who never picked an accent. Accents and sky themes still work.
- Every page leaves room for the floating bar, so the last card is no longer hidden.

## 1.0.10 (11)
- Step back through unaccounted spending from earlier months on Home.
- Entries: Counted and Unaccounted chips that work with the other filters and show who owes you.

## 1.0.9 (10)
- Mark or unmark an entry as unaccounted from Edit entry, and tap unaccounted rows to edit them.

## 1.0.8 (9)
- Unaccounted spends with reimbursable tracking, Quick add on Home, notes and note search.
- Monthly rollover and per-month budgets, weekly summary notification, no-spend streak.
- Currency converter with daily rates.
- Fixed hard-to-read text on dark themes.

## 1.0.4 – 1.0.7 (5 – 8)
- Ten "sky" themes, a floating bottom bar that folds on scroll, tap-to-edit category limits, layout and keyboard fixes.

## 1.0.3 (4)
- Better month-end estimate: recurring bills count once, only everyday spending is projected.

## 1.0.2 (3)
- New look: a hero card for this month, a floating **+** button with an add sheet, category icons and colours.
- Entries: search, period, category and sort filters, and swipe to delete.
- Insights: category filter, compare with the previous period or last year, category mix over time.
- Settings regrouped into short pages, with a Profile page and Google photo.

## 1.0.1 (2)
- A date button when adding spending, so past days are easy to log.
- More India-friendly food, grocery and transport words for automatic categories.
- Calmer comparisons when there is nothing to compare with.
- Sign-in errors show a short code to help fix problems.
- Offline spending cache is kept out of phone backups.

## 1.0.0 (1)
- First release.
