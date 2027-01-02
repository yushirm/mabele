<p align="center">
  <img src="docs/images/hero.webp" width="100%" alt="Can I spend this money today? The app says R185 for today, in front of a field of sorghum. Every stalk is a day, and today's is half eaten.">
</p>

<h1 align="center">Mabele</h1>

<p align="center">
  A budgeting app for Android that tells you what you can spend today.<br>
  No account, no ads, and it can't go online.
</p>

<p align="center">
  <a href="https://github.com/yushirm/mabele/releases/latest/download/mabele.apk"><img src="docs/images/download.webp" width="280" alt="Download for Android"></a>
</p>

<p align="center">
  <a href="https://github.com/yushirm/mabele/releases/latest">What's new</a>
  &nbsp;&nbsp;
  <a href="#installing-it">Installing it</a>
  &nbsp;&nbsp;
  <a href="#privacy">Privacy</a>
</p>

## How it works

1. **Put in what you have**, and the day it has to last until.
2. **Log what you spend.** Type the amount, pick a tag, press the tick.
3. **Look at the number on top.** That's what's left for today.

What you don't spend isn't gone. The next morning you choose: keep it for today, or share it over the days left.

Mabele is sorghum. In the picture every stalk is a day, and today is the green one. What I'm building next is in [the roadmap](docs/ROADMAP.md).

## Know before you buy

<img src="docs/images/today.webp" width="100%" alt="Can I buy it, for headphones of R1000: yes, but it costs you later. And a morning with R185 left over from yesterday.">

Type a price, and see what it does to the days after. If it doesn't fit today, Mabele tells you on which day it will. It can also tell you how long you work for it.

## Money that isn't for today

<img src="docs/images/aside.webp" width="100%" alt="Bills and subscriptions with R100 set aside, and a savings goal for a laptop.">

- **Bills and subscriptions** are set aside when your budget starts, so you never spend the rent by accident. If you like, they come off what's left on the day itself, just like at your bank.
- **Savings goals** show how far you are, and what to put in each month.
- **Who owes whom** remembers who paid for the pizza.
- **Payday** starts your next budget by itself.
- **Something big**, like new tyres, can be spread over the days left.

## A budget for every occasion

<img src="docs/images/budgets.webp" width="100%" alt="A holiday budget with R70 for today, and a list with the holiday and the everyday budget.">

Add one for a holiday or a party, with its own days and currency, and go back and forth. Give weekends more than weekdays, or keep some back for surprises. And if you'd rather not have a budget, Mabele can just track what you spend.

## In the shop

<img src="docs/images/shop.webp" width="100%" alt="A shopping basket of R85 that fits in today, and two packs compared: the second is 11% cheaper.">

- **Add up your basket** before you get to the till.
- **Compare two packs** and see which is cheaper.
- **Log it in one tap** with your favourites, or share the message from your bank.
- **Split the bill**, add a tip, or pay in another currency.

## See where it went

<img src="docs/images/back.webp" width="100%" alt="The summary of a budget, and a whole year with the biggest spend and the tags that cost most.">

Every budget is kept. Look at your year, compare a tag with last time, give it a limit, or search for anything you ever logged. Type what your bank says, and see if you forgot something.

## Without opening the app

<img src="docs/images/outside.webp" width="100%" alt="Widgets with R175 for today and the next bills, and a Quick Settings tile that says what's left.">

There are widgets for today and for what's coming up, a Quick Settings tile, and a reminder in the evening that you can answer right there. Don't want anyone to see? Hide the amounts, and lock the app with your fingerprint.

## Installing it

[Download Mabele](https://github.com/yushirm/mabele/releases/latest/download/mabele.apk), open the file on your phone and allow the install. You need Android 10 or newer.

It isn't in the Play Store, so your phone will ask if you're sure. [The releases page](https://github.com/yushirm/mabele/releases/latest) shows how to check that you have the real one. Updates keep your data, and [Obtainium](https://github.com/ImranR98/Obtainium) can get them for you if you give it the address of this page.

Mabele is young. If you'd like something more settled, please get [the original](https://github.com/danilkinkin/buckwheat#readme). It's good.

## Privacy

The app can't go online, because it doesn't have the permission. So there's no account, no ads and no tracking. Your spends are on your phone.

- **Backups** are files in a place you pick. They aren't locked, so keep them somewhere private.
- **Android's own backup** is switched on. If you use it, a copy may be saved to your Google account.
- **If you share your budget with an AI**, you pick which one, and it goes to the company behind it.
- **If the app crashes**, it offers to write an email with the details. Nothing is sent unless you send it.

## More

<details>
<summary><b>Use it with an AI</b></summary>

<br>

Open Settings and pick Work with an AI.

You can share your whole budget as a text and ask Claude, ChatGPT or any other AI about it. It also works the other way. Give your AI a bank statement with the instructions from the app, and paste what comes back. Any text with a list like this works, so you can make one in a spreadsheet too:

```
date,amount,tag,type
2027-01-05,45.50,Lunch,spend
2027-01-06,500.00,Gift,money in
```

Mabele shows you what it found and leaves out what you logged already. Nothing is saved until you say so.

</details>

<details>
<summary><b>Count calories on the same keypad</b></summary>

<br>

Switch it on in Settings and type in your own number for a day. It never touches your money, and nothing rolls over to the next day.

</details>

<details>
<summary><b>Links, for NFC stickers and Tasker</b></summary>

<br>

`mabele://spend?amount=45.50&tag=Lunch` opens the app with that on the keypad, and `mabele://moneyin?amount=500` does it for money in. Put one on a sticker by the coffee machine. You still press the tick yourself.

</details>

<details>
<summary><b>Build it yourself</b></summary>

<br>

You'll need JDK 17 and the Android SDK (API 36).

```
./gradlew :app:testDebugUnitTest   # run the tests
./gradlew :app:assembleDebug       # build the app
```

GitHub Actions runs the tests on every pull request, builds the app and uses it on a virtual phone before it signs the APK. The app is written in Kotlin with Jetpack Compose. Transactions are stored with Room, and budget settings with DataStore. Notes for coding agents are in [AGENTS.md](AGENTS.md).

</details>

## It started with Buckwheat

Mabele is a personal fork of [Buckwheat](https://github.com/danilkinkin/buckwheat) by [Danil Zakhvatkin](https://github.com/danilkinkin) and [its contributors](https://github.com/danilkinkin/buckwheat/graphs/contributors), and that includes the translations. I used it for a while and the core idea is right, but I needed it to handle a few more things. So I've swapped one grain for another.

If you find this useful, please [support the original](https://buckwheat.app/contribute) too.

Mabele has been modified from Buckwheat since 29 December 2026, and the commit history shows what changed. Like Buckwheat, it's licensed under the [GNU GPL v3](LICENSE).
