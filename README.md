# Phone Mic for Bluetooth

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

In most apps, yes. But every app decides for itself how it uses the microphone,
so a few need an extra step, and some ignore the switch.

| App | Result |
| --- | --- |
| Telegram | ✅ Works |
| Viber | ✅ Works |
| ChatGPT (voice) | ✅ Works |
| Claude (voice) | 🔁 Works on the second try |
| Gemini (voice) | ❌ Not working yet |
| WhatsApp and others | ❔ Not tested yet |

**If an app doesn't hear you, don't give up:**

1. Stop the microphone in that app and start it again.
2. Close that app completely and open it again.
3. Still nothing? Tap **Headphones** in Phone Mic for Bluetooth and use the
   headphones' microphone for that app.

Tested by hand on a Samsung Galaxy S23 Ultra with Galaxy Buds2 in December 2026.
App updates can change the result. If an app behaves differently for you, please
[tell me](https://github.com/casper100500/phone-mic-for-bluetooth/issues) the
app's name and your phone model. The same list is inside the app, on the Status
tab.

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

## Licence

Apache License 2.0, see [LICENSE](LICENSE).
