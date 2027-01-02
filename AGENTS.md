# Mabele: notes for coding agents

Android budgeting app. It answers one question: can I spend this money today? Personal fork of Buckwheat, built and used by one person (Yushir). What to build next, and the decisions behind it, are in `docs/ROADMAP.md`.

A wrong number on screen is the worst bug this app can have. Losing data is the second worst.

## Rules

- **This repo is public.** Never commit real salaries, balances, spends or bank exports. Use made-up round numbers. Never commit signing keys.
- **PRs go to `yushirm/mabele`, base `master`.** This is a fork, so tools can target Buckwheat by default. Never open anything on `danilkinkin/buckwheat`. `gh pr create` doesn't work in Claude cloud sessions; use `gh api repos/yushirm/mabele/pulls -f title=... -f head=<branch> -f base=master -f body=...`.
- Never commit to `master`. It only takes changes through a PR with a green `apk` check, so don't rename or skip that job. One branch and one PR per change, not a draft. Yushir merges, unless he asks you to.
- Ask before changing how data is stored, or how the daily amount is worked out, unless that item is marked **Agreed** in the roadmap.
- Keep the copyright and credit to Buckwheat. The licence is GPLv3.
- Keep the `com.danilkinkin.buckwheat` packages and the `buckwheat-db` file name. Renaming the packages makes upstream merges painful, and renaming the database loses data. Only the app ID is ours: `io.github.yushirm.mabele`.

## Commands

```
./gradlew :app:testDebugUnitTest    # tests, on the JVM, no emulator
./gradlew :app:assembleRelease      # the APK people install
./gradlew :app:testDebugUnitTest --tests '*SpendsRepositoryTest*'
```

Needs JDK 17 and the Android SDK (API 36).

**In a Claude cloud session these usually can't run**, because Google's and Gradle's servers are blocked. Don't fight it. Push the branch, open the PR and let GitHub Actions build it (about 5 minutes):

```
gh api repos/yushirm/mabele/commits/$(git rev-parse HEAD)/check-runs --jq '.check_runs[]|[.id,.status,.conclusion]|@tsv'
gh api repos/yushirm/mabele/actions/jobs/<id>/logs | grep -E ' e: file|PASSED|FAILED|expected:|Caused by|went wrong' -A3
```

Say a change works only once that run is green, and check that your new tests are listed as `PASSED`. You can't download the APK or reports from a cloud session, so read the log. Say plainly when nobody has tried it on a phone.

After `apk`, the `phone` job installs the build on a virtual Android phone and goes through `phone/journey.py`: updating from master with a budget in it, logging, undoing, sharing, backing up with the real file picker, the lock, a new day, payday and restoring. **Merge only when it's green.** Read its log like this:

```
gh api repos/yushirm/mabele/actions/jobs/<id>/logs | grep -v SHOT: | grep -E 'PHONE|CRASH' -A5
```

- `PHONE FAIL <step>` says what was on screen instead. `SHOT:<name>:<part>:` lines are screenshots in base64. Join the parts and look at them, also when everything passed.
- A screenshot isn't a check. The widgets were broken for a whole day while the journey took pictures of them. Look for an amount with `find`.
- A green unit test says nothing about the minified build. Classes a library makes by name can be gone: look for `Could not create` in the log, and add a keep rule.
- A new feature gets a step in the journey. Steps follow each other, so a new spend changes the amounts after it.
- Messages with Undo are gone after ten seconds. Use `tap(find("Undo"))`, which looks once.

The `sign` job makes the APK to install (`mabele-apk`). It runs by itself after `phone`, with the key from the `signing` environment. Don't move the key's secrets into `apk` or any step that runs code from the repo.

A merged PR with a changelog for its version in `fastlane/metadata/android/en-US/changelogs` is released for everyone, by `release.yml`. It publishes the APK that was signed on that PR, after checking the key, the version and that it's the same code. So only add a changelog when Yushir wants that version public. Other PRs can be merged without one.

Give a public version a page of its own too, in `.github/releases/<versionCode>.md`. `IMAGES/` in it becomes the address of `docs/images`. Those pictures come from `docs/images/make.py` and the screenshots of the `phone` job, so make them again when a screen in them changes.

## Where things are

Everything is in `app/src/main/java/com/danilkinkin/buckwheat/`.

| Path | What it does |
|---|---|
| `di/SpendsRepository.kt` | **All the money logic.** Start here. |
| `data/SpendsViewModel.kt` | Connects the repository to the screens, and runs the "new day" logic |
| `data/entities`, `data/dao` | Room tables and queries |
| `di/DatabaseModule.kt` | Database version and migrations |
| `home/` | Main screen, and the list of bottom sheets |
| `editor/`, `keyboard/` | Typing in a spend |
| `wallet/` | Setting and editing a budget, currency, CSV export |
| `analytics/`, `history/` | Budget summary, charts, list of spends, past budgets |
| `backup/` | Saving everything to a file, by hand or once a day, and restoring it |
| `recalcBudget/` | Asks what to do with money left over from yesterday |
| `widget/` | Home screen widgets (Glance) |
| `tile/` | Quick Settings tile |
| `ai/` | The budget as a text for an AI, and reading back a list of spends: finding it, checking it for doubles, adding it |
| `buy/` | Can I buy it: what a price does to the days left, and the list for later. Only looks, never changes the budget |
| `year/` | Your year: one year in a few lines and bars |
| `bank/` | Comparing with what the bank says. Only adds up, and remembers what not to count |
| `details/` | Notes, photos of slips, spreading a spend and dividing a slip over tags |
| `quick/` | Favourites above the keypad, shops with their tag, and what a tag cost last time |
| `goals/` | Savings goals. What's saved is the sum of the `BILL` rows with the same name, so nothing is kept twice |
| `owed/` | Who owes whom. Only a list, until it's paid back |
| `shop/` | The shopping basket, and which of two packs is cheaper. Only adds up, never saves a spend |
| `bills/` | Bills and subscriptions: the list, and what a budget sets aside for them |
| `budgets/` | More than one budget at a time, and going from one to another |
| `swap/` | Two phones with the same budget, that send each other their spends in a file |
| `calendar/` | Every month with its spends and bills, and the same month last year |
| `whatif/` | Where the budget ends when a day costs more or less. Only works it out |
| `taglook/` | Emoji and colours for tags. Show a tag with `withEmoji`, and never store it like that |
| `whatsnew/` | What to tell after an update. Add a `News` for a version with something in it |
| `payday/` | Dividing what came in, and starting a budget like that |
| `groups/` | Tags that are added up together in the summary |
| `payoff/` | Paying off a debt. Only works it out, and keeps nothing |
| `calories/` | Counting calories: the pill, the list and the row in settings. Never touches money |
| `lock/` | Asking for the phone's fingerprint or PIN before showing the app |
| `share/` | Reading the amount from text shared with the app, and `mabele://` links |
| `editor/workOut/` | Splitting, tips and other currencies for what's typed, and the button to speak |
| `reminder/` | Evening reminder: the alarm, the notification and its row in settings |
| `base/`, `ui/`, `util/`, `effects/` | Shared UI, theme, helpers |

## How the money works

State lives in two places that must stay in step, so change them only through `SpendsRepository`:

- **Room `transactions`**: every spend, plus one `INCOME` row (the starting budget), a `SET_DAILY_BUDGET` row per day, a `TOP_UP` row for each day the budget was changed (negative when money was taken out), and a `MONEY_IN` row for each amount logged as money in, with its note. No `periodId` means it belongs to the current budget.
- **DataStore `budget`**: the running figures. `budget` is the total, `spent` is everything before today, `dailyBudget` is today's amount and `spentFromDailyBudget` is today's spending.

Past budgets live only in Room. `setBudget` closes the current one: it saves a `budget_periods` row from DataStore and stamps the current transactions with its id. A budget with nothing spent and time left is replaced instead, because that's someone correcting a typo.

`budget` is the whole amount, top-ups and money in included. In code, `topUps` means both. The starting amount shown is `budget` minus those, so the parts always add up, even for budgets edited before top-ups existed.

Money in raises `budget` and is spread over the days left, today included. It never touches `spent`. If today's amount isn't worked out yet, only `budget` changes, so it isn't counted twice.

A refund isn't a row of its own. It lowers the spend's `value` and adds to its `refunded`, so every sum over `value` is right without knowing about refunds. A refund on the day of the spend comes off today's spending. A later one comes off `spent` and is spread over the days left. Charts divide by the total, so give them `withoutFullRefunds()`.

Money for a bill counts as spent from the moment it's set aside, also when the bill is still to come: a `BILL` row per time it goes off, dated on that day, and its amount in `spent`. So everything that looks at `spent` is right without knowing about bills, and nothing has to happen on the day itself. `leftToShow` can put the ones still to come back in what's left, but only to show it: never work anything out with that number. What bills there are is a list in the DataStore, and rows belong to one by name. Habits, tags, the calendar and the recap look at `SPENT` only.

A spend with `isSpread` goes into `spent` like one of an earlier day, whatever day it is. Anything new that asks whether a spend is from today has to look at it too.

Days don't all get the same. Never divide by a number of days: use `DayShares`, where a weekday is 1 and a weekend day can be more. With even shares the sums come out exactly as they did before.

Money that's kept back is one `KEPT` row, and its amount is in `spent` like a bill's. `giveBackBuffer` takes it out at the end of a budget.

A whole list goes through `addAll`, not `addSpent` in a loop. It spreads the total once, so rounding doesn't add up.

Money left is `budget - spent - spentFromDailyBudget`. At each new day, `setDailyBudget` moves today's spending into `spent`.

There can be more than one budget, but only one is used. The others wait in `parked` in the DataStore, and their rows have a negative `periodId` (`ParkedBudget.rowsId`). So no `periodId` still means the current budget, and nothing has to ask which one. A new key that's about one budget goes in the lists in `ParkedBudget.kt` too, or it stays behind when someone goes to another one.

Without a budget (`isJustTracking`) there still is one, of nothing. Every day gets 0, and money that isn't from today never touches the daily amount. `leftToday()` is null then, so ask `isTodayWorkedOut()` whether something can be logged, and `trackedToday()` for what to show.

A budget that repeats (`Repeat`, in the DataStore) starts again in `startNextBudget`, the first time the app is opened after it ended. It's dated from the day it should have started, and then the normal new day logic catches up to today. What's carried over is a `MONEY_IN` row, the only kind that can be negative.

Calories have their own `calories` table and a daily number in the DataStore. They use the keypad, and nothing else in the money code knows about them. Nothing rolls over between days, on purpose.

- What someone deletes goes in the bin with `putInBin`. Changing a spend deletes the old one too, and that one doesn't.
- Money is `BigDecimal` at scale 2, rounded `HALF_EVEN`. Never `Double` or `Float`. `equals` cares about scale, so `100` and `100.00` are different in tests.
- `Transaction.copy()` drops `uid`. Set it again before an update, or nothing is saved.
- No `runBlocking` in the app around anything that reads storage. It blocks the main thread, which the reading may need, and then the app hangs on its splash screen.
- Anything that changes the budget without the app on screen has to update the widgets itself. They only refresh when the app closes.
- In the repository, get the time from `GetCurrentDateUseCase`, never `Date()`. Tests depend on it. Everywhere else, use `timeNow()` and `dayNow()` from `util/dayClock.kt`, never `Date()` or `LocalDate.now()`: the day can end later than midnight, and then those give the wrong one. Only alarms need the real time.
- `INCOME` does not mean salary yet. It's only the starting budget.

## Reading a bug report

It comes by email, with the version, the phone and a stack trace with shortened names, like `at nw2.v(SourceFile:344)`. Get `mapping.txt.gz` from the release of that version and look the names up, the class first and then its method. 0.50.0 and older have no mapping. For those, look the class up in the APK with `androguard`, where the line number is the place in the bytecode.

`errorForReport` is for errors that were caught, so the app didn't close. Look at what was saved and what wasn't.

## Changing the database

1. Raise `version` in `DatabaseModule.kt` and write a migration. Never rely on a destructive one.
2. Commit the new file Room generates in `app/schemas`. If you can't build locally, push anyway: CI fails and prints the file for you to commit. Never edit an old one.
3. Add a test that upgrades from the previous version with data in it.
4. Add the new column to `BackupRepository`, both ways. Give it a default when reading, so older backups still work. The same goes for a new key in DataStore: `BackupTest` counts them.

## Tests

- They live in `app/src/test` and run with Robolectric.
- `PastBudgetsTest` uses a real in-memory database. Copy that for new storage tests; the fake DAO is only for the older sums.
- Test how the app starts with `ColdStartTest`, which loads nothing beforehand. Other tests load everything first, and that hides crashes.
- To see a screen without a phone, call `printScreenshot` in a test and set `showStandardStreams = true` in `app/build.gradle.kts`. The image is in the CI log as base64 `SHOT:` lines. Take both out before merging.
- Don't use `runBlocking` in a UI test after the screen is up. Saving needs the main thread, so it deadlocks. Wait on LiveData instead.
- To store something in a test while a view model is running, use `waitFor` from `testUtils.kt`, not `runBlocking`.
- A test that saves through a `SpendsViewModel` must finish those saves before it ends, with `finishSaving` from `testUtils.kt`. Otherwise the next test can hang.
- If the build fails on the schema check, the new file is in the log as a diff. Copy it exactly, `identityHash` included.
- Screens that get their view models from Hilt can be tested too. `MoneyInScreenTest` hands them over through `LocalViewModelStoreOwner`.
- Don't close an in-memory database in a test. A LiveData may still be reading it, and the next test fails.
- `performScrollTo` never returns while the test clock is paused, if it has to scroll. Swipe instead, like `scrollTo` in `SheetsTest`.
- Money changes need a test with the sums written out, like the existing ones.
- Use `assertEquals(expected, actual)`, not Kotlin's `assert`, so a failure shows both amounts.

## Text and UI

- Text goes in `res/values/strings.xml`, in plain English. Leave the other languages alone; they fall back to English.
- UI is Jetpack Compose. Reuse what's in `base/` before adding something new.
- A screen inside a sheet must draw something straight away. Test it inside its sheet too, starting from a fresh install, like `SetUpBudgetTest`. Tests that load everything first hid a crash there.
- A sheet that has to be answered is `cancelable = false`. Back then leaves the app, or does `onBack` when there was a question before it. Nothing behind it may be reached without an answer.
- New sheets are registered in `home/BottomSheets.kt`. The order matters: a sheet has to come after the one it opens from, or it opens behind it. Their `args` are lost if Android restarts the app in the background, so handle them being missing.

## Before opening a PR

- The store texts and screenshots are in `fastlane/metadata/android/en-US`. A version people will install gets a `changelogs/<versionCode>.txt`, 500 characters at most.
- Update `README.md` and `docs/ROADMAP.md` if the change makes them out of date. Update this file if you learn something the next agent would trip over.
- The README is written in Yushir's voice: plain, warm, no dashes in sentences.
