# Budget Tracker

[![Checks](https://github.com/ikechiU/budgettracker/actions/workflows/checks.yml/badge.svg?branch=master)](https://github.com/ikechiU/budgettracker/actions/workflows/checks.yml)

![Budget Tracker: know what's left to spend](play-store-assets/feature-graphic-1024x500.png)

An Android app that shows one thing first: how much you have left to spend this month. It works offline, needs no account, and keeps expenses on the phone unless you choose otherwise.

[Get it on Google Play](https://play.google.com/store/apps/details?id=com.iykeafrica.budgettracker)

## Screenshots

| Home | Widget | Add expense | Income |
|---|---|---|---|
| <img src="play-store-assets/phone-screenshots/1-home.png" width="200" alt="Home screen with the amount left to spend, a category breakdown and recent expenses"> | <img src="play-store-assets/phone-screenshots/2-widget.png" width="200" alt="Home screen widgets with the amount left to spend and buttons to add an expense"> | <img src="play-store-assets/phone-screenshots/3-add.png" width="200" alt="Adding a US dollar expense that is converted to Canadian dollars"> | <img src="play-store-assets/phone-screenshots/4-income.png" width="200" alt="Adding a salary that repeats every two weeks"> |

| Insights | Your categories | Backup | Dark mode |
|---|---|---|---|
| <img src="play-store-assets/phone-screenshots/5-compare.png" width="200" alt="December spending compared with November, above a chart by category"> | <img src="play-store-assets/phone-screenshots/6-categories.png" width="200" alt="Adding a dog food expense to a Pets category the user made"> | <img src="play-store-assets/phone-screenshots/7-settings.png" width="200" alt="Settings with storage choice, backup buttons and the app lock"> | <img src="play-store-assets/phone-screenshots/8-dark.png" width="200" alt="Home screen in dark mode"> |

## What it does

- **Budgets:** a monthly total, optional limits for each category, and a message when you go over. A new month can reuse your last budget in one tap.
- **Your own categories:** add them to the eight built-in ones, each with an icon and a colour. Renaming one updates its past expenses; removing one keeps them.
- **Expenses:** add, edit, search, and swipe to delete with undo.
- **Income:** add your pay, gifts or refunds, once or on repeat, and see what's left of it after your spending. Income never changes your budget.
- **Repeating items:** rent, subscriptions and pay add themselves weekly, every two weeks, monthly or yearly. The app adds them when you open it, including any you missed.
- **Home screen widget:** see what's left and add an expense without opening the app first. The wide size has buttons for the three categories you used last.
- **32 currencies:** pick any main currency (CAD is the default) and enter expenses in another. The amount you typed is always kept beside the converted one.
- **Insights:** spending by category for any month, or for all time, and what changed since the month before. A month still in progress is compared up to the same day.
- **App lock:** optionally open the app with the phone's own fingerprint, face or PIN.
- **Backup:** save and restore a file, or export a CSV for Google Sheets or Excel. A card on Home reminds you a month after your last backup.
- **Optional Google Sheet copy:** connects to a script in your own Google account.
- **Light and dark modes**, and layouts that adapt to large text.

## Your data

Expenses live in a database on the phone. There is no app server and no shared online storage.

- The app goes online only for exchange rates and, if you turn it on, to reach your own Google Sheet.
- Android's own Google backup may include the app's data, depending on the phone's settings.
- Anyone who can see your home screen can see the widget. A switch in Settings hides its amounts.
- The app lock covers the screens inside the app. It doesn't encrypt the data or hide the widget.
- Backup and CSV files aren't encrypted, so keep them somewhere private.
- The Google Sheet script uses an access key created on your phone. The key is sent in the request body, never in the address.

The full [privacy policy](https://iykeafrica.github.io/budget-tracker-privacy.html) covers version 1.3 and later.

## Build it

You need Android Studio with the Android 36 SDK. Clone the repository, open the folder in Android Studio and run the `app` configuration, or use the command line:

```bash
./gradlew assembleDebug
```

The app runs on Android 7.0 (API 24) and later. No keys or accounts are needed to build a debug version.

## Tests

Unit tests cover currency conversion, dates, categories, month comparisons, repeating items, backup files, sync and the network layer:

```bash
./gradlew testDebugUnitTest
```

With an emulator running, this checks six more things:

- **Upgrades:** every older database version opens without losing expenses.
- **Screens:** all text on each screen and most pop-ups can be read, in light mode, dark mode and with text at double size. It draws the screen and compares each text colour with what's really behind it.
- **Categories:** renaming, removing and restoring your own keeps expenses and limits in step.
- **Income:** it never counts as spending, and missed repeats are added once.
- **App lock:** each screen stays covered until it's unlocked. The test gives the emulator a PIN and removes it afterwards, so don't run it on your own phone.
- **Widget:** every state fits at six sizes, and a live widget follows new expenses and budget changes.

```bash
./gradlew connectedDebugAndroidTest
```

Debug builds install as a separate app (`com.iykeafrica.budgettracker.debug`), so tests never touch the real app's data.

The Google Apps Script is tested against an in-memory sheet with Node.js:

```bash
node app/src/test/js/apps_script.test.js
```

GitHub runs all of these on every pull request and on `master`.

## How it's built

Java, XML views, Material 3, Room, LiveData and ViewModel, Retrofit and OkHttp.

```mermaid
flowchart LR
    UI[Screens] --> VM[BudgetViewModel]
    VM --> Repo[ExpenseRepository]
    UI --> Repo
    Repo --> DB[(Room database)]
    Repo --> Widget[Home screen widget]
    Repo --> Sync[SyncEngine]
    Sync -. optional .-> Sheet[Your Google Sheet]
    UI --> File[Backup or CSV file]
```

| Folder | What's in it |
|---|---|
| `ui` | Home, Insights, expense editor, budget sheet and Settings |
| `viewmodel` | The selected month and its budget summary |
| `data/local` | Room tables, queries and migrations |
| `data/repository` | The single source of truth, and the sync steps |
| `data/remote` | Requests to the user's own Google Sheet |
| `widget` | The home screen widget, small and wide |
| `util` | Currency rules, dates, repeat schedules, backup format and preferences |

These are under `app/src/main/java/com/iykeafrica/budgettracker`. The Google Sheet script is [apps_script.js](app/src/main/res/raw/apps_script.js).

Choices worth knowing about:

- **The phone always wins.** The Sheet is a copy, and syncing never overwrites an expense stored on the phone.
- **No guessed exchange rates.** If a rate is missing, the app asks you to go online instead of saving a wrong amount.
- **Editing keeps the original rate.** Fixing a typo in an old expense doesn't change what it cost.
- **Your categories are stored by name.** They stay readable in a Google Sheet, a CSV or an older version of the app.
- **Income needs no new column.** It's stored under its own category, so a Google Sheet that's already connected keeps working with the script it has.
- **Older versions refuse files they'd misread.** A backup with income asks 1.6 to update instead of counting the income as spending.
- **Repeating items are never added twice.** Each one's ID is built from its date, so opening the app again can't duplicate it.

## Images

Store graphics and phone, foldable and tablet screenshots are in [play-store-assets](play-store-assets). An editable icon is in [docs/images/icon.svg](docs/images/icon.svg).

## Credits

[Rates By Exchange Rate API](https://www.exchangerate-api.com)
