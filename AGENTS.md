# Mabele: notes for coding agents

Android budgeting app. It answers one question: can I spend this money today? Personal fork of Buckwheat, built and used by one person (Yushir). What to build next, and the decisions behind it, are in `docs/ROADMAP.md`.

A wrong number on screen is the worst bug this app can have. Losing data is the second worst.

## Rules

- **This repo is public.** Never commit real salaries, balances, spends or bank exports. Use made-up round numbers. Never commit signing keys.
- **PRs go to `yushirm/mabele`, base `master`.** This is a fork, so `gh pr create` can target Buckwheat by default. Always name the repo. Never open anything on `danilkinkin/buckwheat`.
- Never commit to `master`. One branch and one PR per change, not a draft. Yushir merges.
- Ask before changing how data is stored, or how the daily amount is worked out, unless the roadmap says it's agreed.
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
gh api repos/yushirm/mabele/actions/jobs/<id>/logs | grep -E 'e: |FAILED|expected|Caused by|went wrong' -A3
```

Say a change works only once that run is green. Say plainly when nobody has tried it on a phone.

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
| `analytics/`, `history/` | Budget summary, charts, list of spends |
| `recalcBudget/` | Asks what to do with money left over from yesterday |
| `widget/` | Home screen widgets (Glance) |
| `base/`, `ui/`, `util/`, `effects/` | Shared UI, theme, helpers |

## How the money works

State lives in two places that must stay in step, so change them only through `SpendsRepository`:

- **Room `transactions`**: every spend, plus one `INCOME` row (the starting budget) and a `SET_DAILY_BUDGET` row per day.
- **DataStore `budget`**: the running figures. `budget` is the total, `spent` is everything before today, `dailyBudget` is today's amount and `spentFromDailyBudget` is today's spending.

Money left is `budget - spent - spentFromDailyBudget`. At each new day, `setDailyBudget` moves today's spending into `spent`.

- Money is `BigDecimal` at scale 2, rounded `HALF_EVEN`. Never `Double` or `Float`. `equals` cares about scale, so `100` and `100.00` are different in tests.
- In the repository, get the time from `GetCurrentDateUseCase`, never `Date()`. Tests depend on it.
- `INCOME` does not mean salary yet. It's only the starting budget.

## Changing the database

1. Raise `version` in `DatabaseModule.kt` and write a migration. Never rely on a destructive one.
2. Commit the new file Room generates in `app/schemas`. CI can't commit it for you.
3. Add a test that upgrades from the previous version with data in it.

## Tests

- They live in `app/src/test` and run with Robolectric.
- Money changes need a test with the sums written out, like the existing ones.
- Use `assertEquals`, not Kotlin's `assert`. Android ignores `assert`, so a test can pass with the wrong number.

## Text and UI

- Text goes in `res/values/strings.xml`, in plain English. Leave the other languages alone; they fall back to English.
- UI is Jetpack Compose. Reuse what's in `base/` before adding something new.
- New sheets are registered in `home/BottomSheets.kt`.

## Before opening a PR

- Update `README.md` and `docs/ROADMAP.md` if the change makes them out of date. Update this file if you learn something the next agent would trip over.
- The README is written in Yushir's voice: plain, warm, no dashes in sentences.
