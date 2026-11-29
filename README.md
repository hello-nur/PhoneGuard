# PhoneGuard (ফোন রক্ষা)

An Android app that helps get a stolen phone back in Bangladesh.

When a thief puts a new SIM into the phone, the app quietly sends an SMS to your trusted
contacts **from that new SIM**. So your family gets the thief's number, the phone's location
and both IMEI numbers. Give that SMS to the police along with your GD.

চোর ফোনে নতুন সিম ঢোকালে অ্যাপটি চুপচাপ **সেই নতুন সিম থেকেই** আপনার বিশ্বস্ত মানুষদের
এসএমএস পাঠায়। ফলে আপনার পরিবার চোরের নম্বর, ফোনের লোকেশন আর দুটি আইএমইআই পেয়ে যায়।
জিডির সঙ্গে সেই এসএমএস পুলিশকে দিন।

## What it does

| Feature | How |
| --- | --- |
| New SIM alert | SMS to up to 3 trusted contacts, with location and IMEI, sent from the new SIM |
| Lost mode | Turns on by itself after a new SIM; location about every hour |
| Wrong screen lock | Alert after 3 wrong tries (device admin) |
| Police report | Fills a bilingual report to share with the thana or APBn cyber team |
| Updates | Finds new GitHub releases and installs them |

The app only **sends** SMS. It does not read incoming SMS: Google Play Protect blocks
apps installed outside the Play Store that receive SMS, because scam apps use that to steal
OTP codes. Remote commands will come later through the website, over the internet.

## Install

1. Open the **Releases** page of this repository on the phone and download the newest `.apk`.
2. Open it and allow installing from this source.
3. Open the app and make every item in the checklist green.
4. On Android 13 and newer, Android may block SMS and device admin for apps installed outside the
   Play Store. Open **App info → ⋮ (top right) → Allow restricted settings**, then allow them.
5. Tap **Send a test alert** and check that your contacts got it.

## Limits (be honest with users)

- The alert is a normal SMS. The new SIM needs balance, or the SMS cannot go out.
- A factory reset removes the app. Google's reset protection still locks the phone, and the
  IMEI does not change, so police tracking through the GD still works.
- Location needs GPS turned on. Indoors it may only be approximate.
- Never go to the location yourself. Give the information to the police.

## Publishing a new version

1. Raise `VERSION_NAME` in `version.properties` (for example `1.0.0` → `1.0.1`).
2. Write the changes in `release-notes.md`.
3. Commit and push to `main`.

GitHub Actions builds the APK, signs it with the same key and publishes the release.
Installed apps see it on their next start (or with **Check for updates**) and install it.
Settings are kept.

## Signing key — important

The APK is signed with `signing/release.keystore.enc`, which is encrypted. The password is the
GitHub secret `SIGNING_PASSWORD`. **Keep a copy of that password somewhere safe.** Without the
same key, Android will refuse updates and every user would have to uninstall and install again.

## Build on your computer

Open the folder in Android Studio, or run `./gradlew assembleDebug`. A debug build has a
different key, so it cannot update a release build (uninstall first).
