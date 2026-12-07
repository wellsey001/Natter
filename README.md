<h1 align="center">Natter</h1>

<p align="center">
  A friendlier phone app for Android: a dialer, contacts and call screen with a frosted-glass look.
</p>

<p align="center">
  <a href="https://github.com/wellsey001/Natter/releases/latest"><img src="https://img.shields.io/github/v/release/wellsey001/Natter?label=download&color=34D399" alt="Latest release"></a>
  <a href="https://github.com/wellsey001/Natter/actions/workflows/build-apk.yml"><img src="https://github.com/wellsey001/Natter/actions/workflows/build-apk.yml/badge.svg" alt="Build status"></a>
  <img src="https://img.shields.io/badge/Android-12%2B-3DDC84?logo=android&logoColor=white" alt="Android 12+">
  <img src="https://img.shields.io/badge/internet-none-555" alt="No internet">
</p>

---

## Why Natter?

- **It nudges you to keep in touch.** Natter notices when you haven't spoken to a favourite or a regular for a couple of weeks and lists them under *Overdue a natter*.
- **Call notes.** Jot down what you talked about, birthdays and things to ask next time, then see them on the person's page. You can add a note during a call, or straight after one.
- **Private.** Natter has no internet permission. Notes stay on your phone.

## Install

1. On your phone, open the **[latest release](https://github.com/wellsey001/Natter/releases/latest)** and tap **Natter.apk**.
2. If Android asks, allow your browser to *install unknown apps*.
3. Open Natter, tap **Set as default** and choose Natter as your phone app, then tap **Allow**.

**On Oppo / ColorOS:** go to *Settings → Notifications → Natter* and turn on **Banners** and **Lock screen** for *Incoming calls*. Otherwise incoming calls may not pop up on screen.

To go back to the stock phone app, open *Settings → Apps → Default apps → Phone app*.

## Features

| | |
|---|---|
| **Settings** | Tap the gear at the top of Favourites. Turn *Overdue a natter* on or off and choose how many weeks count as overdue (1 to 4). You can also hide *Top natters*, switch off spam warnings, the after-call note button or keypad vibration, and jump to blocked numbers, notification settings or the default phone app. |
| **WhatsApp calls** | Optional, in Settings. With notification access, Natter times your WhatsApp calls from WhatsApp's "ongoing call" notification. It adds them to Top natters, Overdue, and each contact's talk time and history. WhatsApp doesn't share past calls, so only calls from when you turn this on are counted. Calls are matched to contacts by name, Natter only reads WhatsApp's call notifications, and nothing leaves your phone. |
| **Themes** | In Settings, pick from Midnight, Daylight, Wallpaper colours (Material You), Bubbly (bright speech-bubble shapes), or Match system, which switches between Midnight and Daylight with your phone. |
| **Favourites** | Your starred contacts as big avatars. Tap to ring, hold to open their page. *Overdue a natter* lists favourites and regulars you haven't called in two weeks or more. *Top natters this year* ranks people by talk time. |
| **Recents** | Calls grouped by day, with back-to-back calls folded together. Missed calls in red, plus an All / Missed filter. Tap to ring back. |
| **Contacts** | A to Z with a letter strip for jumping, and search by name or number. |
| **Keypad** | Smart search as you type (5-3-6 finds "Jen"), dial tones, long-press 0 for +, long-press 1 for voicemail. Tap call with nothing typed to bring back the last number you rang. |
| **My card** | At the top of Contacts: your own poster, with a big photo, your name in a style and colour you choose, a tagline, number and email. **Show QR code** shows a full-brightness QR that any phone camera can scan to save your details. **Share card** sends a .vcf contact file, photo included. |
| **Posters** | Contacts with a photo get a big poster at the top of their page, and their photo fills the call screen when they ring. |
| **Contact page** | Call, message or edit; every number; your notes; call history; total talk time; favourite star; block or unblock. |
| **Missed calls** | Natter's own notification with **Call back** and **Text**, or **Block** for likely spam. Several missed calls stack into one list. Opening Recents clears it. |
| **Spam warnings** | Worked out on your phone from your call history, with no online lookups. Unknown numbers that keep ringing without you ever answering are flagged *Likely spam*. Premium-rate 09, pricey 087, 070 and international numbers you've never rung are flagged *Be careful*. You'll see warnings on the incoming call screen, in Recents and on the number's page. One tap declines and blocks, and you can mark or unmark spam yourself. Contacts and anyone you've spoken to are never flagged. |
| **Call screen** | Incoming calls with Answer / Decline and quick text replies. During a call: mute, keypad, speaker or Bluetooth, hold, add a call, swap between calls, and notes. The screen turns off at your ear. Dual-SIM phones get a SIM picker. |

## Building

Every push to `main` builds an APK with GitHub Actions and publishes it under Releases. To keep updates installing over the top, add the same `SIGNING_KEYSTORE_BASE64` and `SIGNING_PASSWORD` repository secrets as the other apps.
