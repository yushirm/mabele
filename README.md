# Mabele

A budgeting app for Android that answers one question: can I spend this money today?

You put in what you have and the date it needs to last until. Mabele works out a daily amount, and you log each spend as it happens.

It's a personal fork of [Buckwheat](https://github.com/danilkinkin/buckwheat) by [Danil Zakhvatkin](https://github.com/danilkinkin). I used Buckwheat for a while and the core idea is right, but I need it to handle a few more things. Mabele is sorghum, so I've swapped one grain for another.

## Where it's at

Early days. It has its own name and icon, it keeps your past budgets, it shows top-ups, and you can log refunds and money coming in. You can also search your spends, see the budget day by day, get a reminder in the evening, lock the app with your fingerprint and have it back itself up. The daily amount still works like Buckwheat 4.8.0. There's no release to download yet.

If you'd like a budgeting app today, please get [the original](https://github.com/danilkinkin/buckwheat#readme). It's good.

## What I'm changing

- [x] Give it its own name, icon and app ID, so it can sit next to Buckwheat on the same phone
- [x] Build it with GitHub Actions
- [x] Keep the history when a new budget starts
- [x] Show top-ups, instead of replacing the original budget amount
- [x] Log money that arrives mid-month
- [x] Support refunds
- [x] Back up everything to a file, and restore it
- [x] See the whole budget day by day
- [x] Start a new budget by itself every payday
- [x] Count calories on the same keypad, for anyone who wants to
- [x] Log a spend by sharing a message from your bank
- [x] Ask an AI about the budget, and let it turn a bank statement into spends

## Building it

You'll need JDK 17 and the Android SDK (API 36).

```
./gradlew :app:testDebugUnitTest   # run the tests
./gradlew :app:assembleDebug       # build the app
```

GitHub Actions runs the tests on every pull request, builds the app and uses it on a virtual phone before it attaches the APK to the run. The plan is in [the roadmap](docs/ROADMAP.md), and notes for coding agents are in [AGENTS.md](AGENTS.md).

The app is written in Kotlin with Jetpack Compose. Transactions are stored with Room, and budget settings with DataStore. It runs on Android 10 and up.

## Privacy

There's no account, no ads and no tracking, and the app never goes online. If you share your budget with an AI, you pick which one, and it goes to the company behind it. Backups are files in a place you pick. They aren't locked, so keep them somewhere private. Your transactions are stored on your phone. Android's own backup is switched on, so if you use it, a copy may be saved to your Google account.

If the app crashes, it offers to write an email with the error details. Nothing is sent unless you send it.

## Credits and licence

Buckwheat is the work of Danil Zakhvatkin and [its contributors](https://github.com/danilkinkin/buckwheat/graphs/contributors), and that includes the translations. If you find this useful, [support the original](https://buckwheat.app/contribute).

Mabele has been modified from Buckwheat since 29 December 2026. The commit history shows what changed. Like Buckwheat, it's licensed under the [GNU GPL v3](LICENSE).
