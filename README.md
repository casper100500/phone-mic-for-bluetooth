# Phone Mic for Bluetooth

[![Release](https://img.shields.io/github/v/release/casper100500/phone-mic-for-bluetooth)](https://github.com/casper100500/phone-mic-for-bluetooth/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/casper100500/phone-mic-for-bluetooth/total)](https://github.com/casper100500/phone-mic-for-bluetooth/releases)
[![Licence](https://img.shields.io/github/license/casper100500/phone-mic-for-bluetooth)](LICENSE)
![Platform](https://img.shields.io/badge/platform-Android%2012%2B-3DDC84?logo=android&logoColor=white)
![No root](https://img.shields.io/badge/root-not%20needed-blue)

**Keep listening through Bluetooth headphones, talk through the phone's microphone.**

An Android app that lets you keep listening through your Bluetooth headphones
while calls and recordings use the **phone's own microphone** instead of the
headphones' microphone. No root, no PC, and no helper app needed.

<p>
  <img src="docs/screenshots/status.png" width="270" alt="Status tab: the phone microphone is in use">
  <img src="docs/screenshots/settings.png" width="270" alt="Settings tab: set-up state and the phone switches the app depends on">
  <img src="docs/screenshots/about.png" width="270" alt="About tab: version and project links">
</p>

## Does it work in my app?

In most apps, yes. A few need a second try.

| | App | Result |
| :-: | --- | --- |
| <img src="docs/icons/telegram.svg" width="18" alt=""> | Telegram | ✅ Works |
| <img src="docs/icons/viber.svg" width="18" alt=""> | Viber | ✅ Works |
| <img src="docs/icons/whatsapp.svg" width="18" alt=""> | WhatsApp | ✅ Works |
| <img src="docs/icons/duolingo.svg" width="18" alt=""> | Duolingo | ✅ Works |
| | ChatGPT | ✅ Works |
| <img src="docs/icons/claude.svg" width="18" alt=""> | Claude | 🔁 Try twice |
| <img src="docs/icons/googlegemini.svg" width="18" alt=""> | Gemini | ⚠️ Unreliable |

**An app doesn't hear you?** Close other voice apps (two open at once can
confuse each other) and reopen that app. Gemini may need two or three restarts,
and even then it is not guaranteed. The fallback is always the **Headphones**
mode.

Tested on a Samsung Galaxy S23 Ultra, December 2026.
[Report another app](https://github.com/casper100500/phone-mic-for-bluetooth/issues).

⭐ **Did it help you?** Leave a star at the top of this page, so other people can find it too.

## Why

Bluetooth headphone microphones are often poor: the other side hears you muffled,
and on many headphones the sound quality drops as soon as the mic is in use.
Android has no setting to say "play sound in the headphones, but record with the
phone". This app adds that switch for the whole phone, so it also works in
other apps such as WhatsApp, Telegram or a voice recorder.

## What you get

- **Status tab:** a picture showing which microphone is in use, and two cards to
  switch between *Headphones mic* and *Phone mic*.
- **Settings tab:** the one-time set-up steps, and a plain ON/OFF list of the
  phone switches the app depends on.
- **Quick Settings tile:** switch from the notification shade.
- **Reminder after a restart:** Android forgets the choice when the phone
  restarts; the app tells you so you can switch it back with one tap.

## How it works

Changing the microphone that *other* apps use is a system-level action. A normal
app is not allowed to do it; only the system, root, or the ADB "shell" user are.

Phone Mic uses the last of these, on the phone itself:

1. It turns on Developer options and Wireless debugging.
2. It connects to the phone's own Wireless debugging service (paired once,
   with a 6-digit code).
3. As the shell user it asks Android's audio service to prefer the built-in
   microphone for the call and recording modes
   (`setPreferredDevicesForCapturePreset`).
4. It turns Wireless debugging and Developer options off again.

After the one-time pairing, every switch is a single tap. Wi-Fi must be connected
at the moment you switch, because Wireless debugging needs it; nothing leaves the
phone.

### Why some apps behave differently

Android has no single "microphone" setting. It keeps one per **recording mode**,
and every app chooses its own mode:

| Recording mode | Used by, for example |
| --- | --- |
| Normal recording | Telegram, Viber, ChatGPT, voice recorders |
| Call | Phone and video calls |
| Voice recognition | Claude, Gemini, dictation |
| Video | Camera apps |

Phone Mic switches all of these modes at once. It contains no code for any
particular app. An app that also opens the headphones' call channel itself (as
Claude and Gemini do) can get confused the first time, which is why it may need
a second try.

## Permissions

Android describes permissions in fixed, general words, which can sound more
alarming than what the app does. Before each request the app explains it in
plain language.

| Android asks | What Phone Mic does with it |
|---|---|
| **Record audio** (microphone) | To show which microphone your calls use, the app opens the microphone for 1–3 seconds and reads which one Android picked. The sound is discarded: nothing is recorded, saved or sent. If you refuse, switching still works, but the Status picture cannot confirm the result. |
| **Notifications** | A notification to type the pairing code into during set-up, and a reminder when a phone restart has reset the microphone choice. |
| **Network / Wi-Fi** | Only to connect to the phone's own Wireless debugging service. The app has no server and sends no data off the phone. |

The app contains no ads, analytics or tracking.

## Requirements

- Android 12 or newer.
- Developed and tested on a **Samsung Galaxy S23 Ultra**. The method is standard
  Android, so other brands should work, but they are untested, and the set-up
  guide uses Samsung's menu names.
- On Samsung, **Auto Blocker** must be off while switching, because it blocks
  debugging connections.

## Limitations

- The choice is reset when the phone restarts.
- It is "best effort": an app that picks its microphone itself can ignore the
  preference.
- Wi-Fi is needed at the moment of switching.

## Install

Download the latest `PhoneMicForBluetooth-<version>.apk` from the
[Releases page](https://github.com/casper100500/phone-mic-for-bluetooth/releases/latest).
Copy it to the phone, open it, and allow installing from this source when
Android asks. Then open the app and follow the steps on the **Settings** tab.

## Build from source

```sh
cd android-app
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

You need JDK 17 or newer and the Android SDK (Android Studio provides both).

## Repository layout

| Folder | Contents |
|---|---|
| `android-app/` | The app (Java, Material 3) |
| `adb-test/` | The original PC test tool that proved the method over USB |
| `design/` | Source image and script that generate the Status picture layers |

## Credits

- [libadb-android](https://github.com/MuntashirAkon/libadb-android) by Muntashir
  Al-Islam, the ADB client library, used under the Apache-2.0 licence.
- The Status picture is based on an AI-generated illustration.
- App icons in the table come from [Simple Icons](https://simpleicons.org).
  The names and logos belong to their owners; this project is not affiliated
  with them.

## Licence

Apache License 2.0, see [LICENSE](LICENSE).
