# Mabele

A budgeting app for Android that answers one question: can I spend this money today?

You put in what you have and the date it needs to last until. Mabele works out a daily amount, and you log each spend as it happens.

It's a personal fork of [Buckwheat](https://github.com/danilkinkin/buckwheat) by [Danil Zakhvatkin](https://github.com/danilkinkin). I used Buckwheat for a while and the core idea is right, but I need it to handle a few more things. Mabele is sorghum, so I've swapped one grain for another.

## Where it's at

Early days. Right now this is the same app as Buckwheat 4.8.0, and it still says Buckwheat inside. There's no Mabele build to download yet.

If you'd like a budgeting app today, please get [the original](https://github.com/danilkinkin/buckwheat#readme). It's good.

## What I'm changing

- [ ] Give it its own name, icon and app ID, so it can sit next to Buckwheat on the same phone
- [ ] Build it with GitHub Actions
- [ ] Keep the history when a new budget starts
- [ ] Show top-ups, instead of replacing the original budget amount
- [ ] Support refunds and money that arrives mid-month
- [ ] Add a month view
- [ ] Import bank statements from CSV

## Building it

You'll need JDK 17, the Android SDK (API 36) and Gradle 8.14.3. The Gradle wrapper script isn't in the repo yet, so use your own Gradle install:

```
gradle :app:assembleDebug
```

I haven't tested this on the fork yet.

The app is written in Kotlin with Jetpack Compose. Transactions are stored with Room, and budget settings with DataStore. It runs on Android 10 and up.

## Privacy

There's no account, no ads and no tracking. Your transactions are stored on your phone. Android's own backup is switched on, so if you use it, a copy may be saved to your Google account.

If the app crashes, it offers to write an email with the error details. Nothing is sent unless you send it. Until the rename is done, that email is addressed to Buckwheat's developer, so please don't send him crashes from this fork.

## Credits and licence

Buckwheat is the work of Danil Zakhvatkin and [its contributors](https://github.com/danilkinkin/buckwheat/graphs/contributors), and that includes the translations. If you find this useful, [support the original](https://buckwheat.app/contribute).

Mabele has been modified from Buckwheat since 29 December 2026. The commit history shows what changed. Like Buckwheat, it's licensed under the [GNU GPL v3](LICENSE).
