# Mabele

A budgeting app for Android that answers one question: can I spend this money today?

You put in what you have and the date it needs to last until. Mabele works out a daily amount, and you log each spend as it happens.

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.jpg" width="19%" alt="Typing in an amount">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.jpg" width="19%" alt="What was spent today">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.jpg" width="19%" alt="Every day of the budget">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.jpg" width="19%" alt="The summary">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.jpg" width="19%" alt="Checking a list before adding it">
</p>

It's a personal fork of [Buckwheat](https://github.com/danilkinkin/buckwheat) by [Danil Zakhvatkin](https://github.com/danilkinkin). I used Buckwheat for a while and the core idea is right, but I need it to handle a few more things. Mabele is sorghum, so I've swapped one grain for another.

## Where it's at

Early days. It has its own name and icon, it keeps your past budgets, it shows top-ups, and you can log refunds and money coming in. You can also search your spends, see the budget day by day, get a reminder in the evening, lock the app with your fingerprint and have it back itself up. Money for your bills can be set aside. Apart from that, the daily amount still works like Buckwheat 4.8.0.

## Get it

[**Download the newest version**](https://github.com/yushirm/mabele/releases/latest/download/mabele.apk), open it on your phone and allow the install. It needs Android 10 or newer. [The releases page](https://github.com/yushirm/mabele/releases/latest) says what's new and how to check that you have the real one.

It isn't in the Play Store, so your phone will ask if you're sure. If you'd like something more settled, please get [the original](https://github.com/danilkinkin/buckwheat#readme). It's good.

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
- [x] Set money aside for bills and subscriptions
- [x] Save for something, and see what to put in each month
- [x] Keep track of who owes whom
- [x] Add up a shopping basket, and see what that leaves before paying
- [x] Keep favourites above the keypad, and give every shop its own tag
- [x] Look back at a whole year
- [x] Spread a big spend over the days left, and keep a note or a photo with it
- [x] Ask an AI about the budget, and let it turn a bank statement into spends

## With an AI

Open Settings and pick Work with an AI.

You can share your whole budget as a text and ask Claude, ChatGPT or any other AI about it. It also works the other way. Give your AI a bank statement with the instructions from the app, and paste what comes back. Any text with a list like this works, so you can make one in a spreadsheet too:

```
date,amount,tag,type
2027-01-05,45.50,Lunch,spend
2027-01-06,500.00,Gift,money in
```

Mabele shows you what it found and leaves out what you logged already. Nothing is saved until you say so.

## Links

`mabele://spend?amount=45.50&tag=Lunch` opens the app with that on the keypad, and `mabele://moneyin?amount=500` does it for money in. Put one on an NFC sticker by the coffee machine, or use it in an app like Tasker. You still press the tick yourself.

## Building it

You'll need JDK 17 and the Android SDK (API 36).

```
./gradlew :app:testDebugUnitTest   # run the tests
./gradlew :app:assembleDebug       # build the app
```

GitHub Actions runs the tests on every pull request, builds the app and uses it on a virtual phone before it attaches the APK to the run. The plan is in [the roadmap](docs/ROADMAP.md), and notes for coding agents are in [AGENTS.md](AGENTS.md).

The app is written in Kotlin with Jetpack Compose. Transactions are stored with Room, and budget settings with DataStore. It runs on Android 10 and up.

## Privacy

There's no account, no ads and no tracking, and the app can't go online. It doesn't have the permission. If you share your budget with an AI, you pick which one, and it goes to the company behind it. Backups are files in a place you pick. They aren't locked, so keep them somewhere private. Your transactions are stored on your phone. Android's own backup is switched on, so if you use it, a copy may be saved to your Google account.

If the app crashes, it offers to write an email with the error details. Nothing is sent unless you send it.

## Credits and licence

Buckwheat is the work of Danil Zakhvatkin and [its contributors](https://github.com/danilkinkin/buckwheat/graphs/contributors), and that includes the translations. If you find this useful, [support the original](https://buckwheat.app/contribute).

Mabele has been modified from Buckwheat since 29 December 2026. The commit history shows what changed. Like Buckwheat, it's licensed under the [GNU GPL v3](LICENSE).
