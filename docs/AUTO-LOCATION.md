# Turn Location on automatically — one-time setup

**English** · [বাংলা](#বাংলা)

Android does not let any app turn Location (GPS) on by itself, and a thief can switch it off.
After this **one-time** setup, PhoneGuard can switch Location back on by itself in Lost mode,
after a new SIM, and before "Locate now". It is **optional**: everything else in PhoneGuard
works without it.

**You need:** a computer (Windows, Mac or Linux), a USB cable that can transfer data, about
5 minutes. Do it again only if PhoneGuard is uninstalled and installed again.

## On the phone

**1. Turn on Developer options.** Settings → About phone → tap **Build number** 7 times →
enter the screen lock. "You are now a developer" appears.

| Phone | Where Build number is |
| --- | --- |
| OnePlus | Settings → About device → Version → Build number |
| Samsung | Settings → About phone → Software information → Build number |
| Xiaomi / Redmi / POCO | Settings → About phone → OS version (tap 7 times) |
| Realme / Oppo | Settings → About device → Version → Build number |

**2. Turn on USB debugging.** Settings → System (or Additional settings) → Developer options →
**USB debugging** ON.
- Xiaomi / Redmi / POCO: also turn on **USB debugging (Security settings)** (may need a SIM and a Mi account).
- Oppo / Realme: turn off **Disable permission monitoring** if you see it.

**3. Connect** the phone to the computer with the cable. If asked, choose **File transfer**.
On the question **"Allow USB debugging?"** tick *Always allow from this computer* → **Allow**.

## On the computer

**4. Open the Terminal** (the window where you type commands).
- Windows: press the **Windows** key, type `Terminal` (or `PowerShell`), press Enter.
- Mac: **Cmd + Space**, type `Terminal`, press Enter.

**5. Install ADB** (the Android tool), once:

```
winget install Google.PlatformTools
```

Close the Terminal and open a new one afterwards. On a Mac: `brew install android-platform-tools`.

*If Windows says `winget` is not recognized:* download **SDK Platform-Tools for Windows** from
https://developer.android.com/tools/releases/platform-tools, extract the zip, open the
`platform-tools` folder, right-click an empty space → **Open in Terminal**, and type `.\adb`
instead of `adb` below.

**6. Check the connection:**

```
adb devices
```

You should see a line ending with `device`.
- `unauthorized` → tap **Allow** on the phone and run it again.
- Nothing → another cable or USB port, choose *File transfer*, check step 2.

**7. Give PhoneGuard the permission:**

```
adb shell pm grant com.phoneguard.app android.permission.WRITE_SECURE_SETTINGS
```

No output means it worked.

**8. Check.** On the phone: PhoneGuard → Extra safety → **Turn Location on automatically** →
**Check again**. It turns green. Unplug the phone; you may turn USB debugging off again — the
permission stays.

### Problems

| Message | Fix |
| --- | --- |
| `adb is not recognized` | Open a new Terminal after installing, or use `.\adb` in the platform-tools folder |
| `more than one device` | Unplug other phones |
| `Unknown package: com.phoneguard.app` | PhoneGuard is not installed on this phone |
| `SecurityException` / not allowed (Xiaomi) | Turn on *USB debugging (Security settings)* (step 2) |

---

## বাংলা

অ্যান্ড্রয়েড কোনো অ্যাপকে নিজে লোকেশন (জিপিএস) চালু করতে দেয় না, আর চোর এটি বন্ধ করে দিতে পারে।
**একবারের** এই সেটআপের পর লস্ট মোডে, নতুন সিমের পরে এবং "Locate now" এর আগে ফোন রক্ষা নিজেই লোকেশন
চালু করতে পারে। এটি **ঐচ্ছিক**।

**যা লাগবে:** একটি কম্পিউটার, ডেটা ট্রান্সফার করতে পারে এমন USB কেবল, প্রায় ৫ মিনিট।

**ফোনে**
1. **Developer options চালু করুন:** Settings → About phone → **Build number** এ ৭ বার চাপুন (উপরের টেবিল দেখুন)।
2. **USB debugging চালু করুন:** Settings → System (বা Additional settings) → Developer options → **USB debugging**। শাওমিতে **USB debugging (Security settings)** ও চালু করুন।
3. **কেবল দিয়ে কম্পিউটারে লাগান।** "Allow USB debugging?" এ *Always allow* টিক দিয়ে **Allow** চাপুন।

**কম্পিউটারে**

4. **টার্মিনাল খুলুন:** Windows কী চাপুন, `Terminal` লিখে Enter।
5. **ADB ইনস্টল করুন:** `winget install Google.PlatformTools` — তারপর টার্মিনাল বন্ধ করে নতুন খুলুন।
6. **সংযোগ দেখুন:** `adb devices` — `device` লেখা লাইন দেখা উচিত। `unauthorized` হলে ফোনে Allow চাপুন।
7. **অনুমতি দিন:**
   `adb shell pm grant com.phoneguard.app android.permission.WRITE_SECURE_SETTINGS`
   কিছু না দেখালে কাজ হয়েছে।
8. **যাচাই:** ফোন রক্ষা → Extra safety → **লোকেশন নিজে থেকে চালু করুন** → **আবার দেখুন**। সবুজ হবে।
   এরপর USB debugging বন্ধ করতে পারেন — অনুমতি থেকে যাবে।

কম্পিউটার নেই? মোবাইলের দোকান এক মিনিটে করে দিতে পারবে।
