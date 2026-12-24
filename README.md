# Budget Tracker

![Budget Tracker: know what's left to spend](play-store-assets/feature-graphic-1024x500.png)

An Android app that shows one thing first: how much you have left to spend this month. It works offline, needs no account, and keeps expenses on the phone unless you choose otherwise.

[Get it on Google Play](https://play.google.com/store/apps/details?id=com.iykeafrica.budgettracker)

## Screenshots

| Home | Add expense | Insights | Backup | Dark mode |
|---|---|---|---|---|
| <img src="play-store-assets/phone-screenshots/1-home.png" width="170" alt="Home screen with the amount left to spend, a category breakdown and recent expenses"> | <img src="play-store-assets/phone-screenshots/2-add.png" width="170" alt="Adding a US dollar expense that is converted to Canadian dollars"> | <img src="play-store-assets/phone-screenshots/3-insights.png" width="170" alt="Spending chart by category with a category limit"> | <img src="play-store-assets/phone-screenshots/4-settings.png" width="170" alt="Settings with storage choice and backup buttons"> | <img src="play-store-assets/phone-screenshots/5-dark.png" width="170" alt="Home screen in dark mode"> |

## What it does

- **Budgets:** a monthly total, optional limits for each category, and a message when you go over.
- **Expenses:** add, edit, search, and swipe to delete with undo.
- **32 currencies:** pick any main currency (CAD is the default) and enter expenses in another. The amount you typed is always kept beside the converted one.
- **Insights:** spending by category for any month, or for all time.
- **Backup:** save and restore a file, or export a CSV for Google Sheets or Excel.
- **Optional Google Sheet copy:** connects to a script in your own Google account.
- **Light and dark modes**, and layouts that adapt to large text.

## Your data

Expenses live in a database on the phone. There is no app server and no shared online storage.

- The app goes online only for exchange rates and, if you turn it on, to reach your own Google Sheet.
- Android's own Google backup may include the app's data, depending on the phone's settings.
- Backup and CSV files aren't encrypted, so keep them somewhere private.
- The Google Sheet script uses an access key created on your phone. The key is sent in the request body, never in the address.

## Build it

You need Android Studio with the Android 36 SDK. Clone the repository, open the folder in Android Studio and run the `app` configuration, or use the command line:

```bash
./gradlew assembleDebug
```

The app runs on Android 7.0 (API 24) and later. No keys or accounts are needed to build a debug version.

## Tests

Unit tests cover currency conversion, dates, backup files, sync and the network layer:

```bash
./gradlew testDebugUnitTest
```

With a device or emulator connected, this checks that every older database version upgrades without losing expenses:

```bash
./gradlew connectedDebugAndroidTest
```

The Google Apps Script is tested against an in-memory sheet with Node.js:

```bash
node app/src/test/js/apps_script.test.js
```

## How it's built

Java, XML views, Material 3, Room, LiveData and ViewModel, Retrofit and OkHttp.

```mermaid
flowchart LR
    UI[Screens] --> VM[BudgetViewModel]
    VM --> Repo[ExpenseRepository]
    UI --> Repo
    Repo --> DB[(Room database)]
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
| `util` | Currency rules, dates, backup format and preferences |

These are under `app/src/main/java/com/iykeafrica/budgettracker`. The Google Sheet script is [apps_script.js](app/src/main/res/raw/apps_script.js).

Choices worth knowing about:

- **The phone always wins.** The Sheet is a copy, and syncing never overwrites an expense stored on the phone.
- **No guessed exchange rates.** If a rate is missing, the app asks you to go online instead of saving a wrong amount.
- **Editing keeps the original rate.** Fixing a typo in an old expense doesn't change what it cost.

## Images

Store graphics and phone, foldable and tablet screenshots are in [play-store-assets](play-store-assets). An editable icon is in [docs/images/icon.svg](docs/images/icon.svg).

## Credits

[Rates By Exchange Rate API](https://www.exchangerate-api.com)
