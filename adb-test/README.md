# Test: buds for sound + phone mic on WhatsApp calls (no root)

**Goal:** find out whether ADB (Android's official developer connection) is allowed
to tell Android: *"for call-type recording, use the phone's built-in mic"*,
while the call sound still plays in the Galaxy Buds.

Nothing here is permanent: the setting can be undone with one command, and it
probably resets when you restart the phone.

---

## 1. Prepare the phone (one time)

1. **Settings → About phone → Software information** → tap **Build number** 7 times.
   Enter your PIN if asked. You'll see "Developer mode has been enabled".
2. **Settings → Developer options** → turn on **USB debugging**.
3. Connect the phone to the PC with a USB cable.
4. On the phone, a prompt **"Allow USB debugging?"** appears → tick *Always allow* → **Allow**.

## 2. Prepare the buds

Turn **Calls back ON** for the buds (Bluetooth → ⚙️ next to the buds → Calls ✅).
This time we *want* WhatsApp to send call sound to the buds.

## 3. Run the tests (PowerShell, in this folder)

```powershell
cd D:\NG_Casper_AI_Space\Bluetooth_Mic\adb-test
```

**Test 1: does ADB have the permission?**
```powershell
.\microute.ps1 perm
```

**Test 2: can it really change mic routing?**
```powershell
.\microute.ps1 check
```
- `RESULT: OK` → great, go to step 4.
- `RESULT: FAILED` → copy the output and send it to Claude.

## 4. The real test: a WhatsApp call

1. Turn the setting on:
   ```powershell
   .\microute.ps1 set
   ```
2. Make a WhatsApp call to a friend, with the buds in your ears.
3. **While the call is running**, save diagnostics:
   ```powershell
   .\microute.ps1 dump
   ```
4. Ask your friend: *does it sound like the phone mic or the buds' mic?*
   Easy test: hold the phone near your mouth, then put it far away (other room).
   If your voice gets quieter or louder, the phone mic is being used. ✅

## 5. Undo and clean up

```powershell
.\microute.ps1 clear
```
Banking apps may complain while Developer options are on: turn **Developer options**
off at the top of that screen when you're done. Turning it back on later is fine.

---

**What to send back to Claude:** the output of `perm`, `check`, and `set`, what your
friend heard, and the `dumps\...` folder name (Claude can read it from there).
