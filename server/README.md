# PhoneGuard mail service

The app sends alert emails through this small Google Apps Script. It runs free on your own
Google account, so app users never type a Gmail password.

## Deploy (once, about 5 minutes — easiest on a computer)

1. Open https://script.google.com and sign in with the Google account that should send the
   alert emails.
2. Click **New project**. Delete the sample code and paste all of `mail-relay.gs`.
3. Click **Save** (disk icon).
4. In the function list at the top choose **authorize**, click **Run**, then **Review
   permissions** → choose your account → **Advanced** → **Go to project (unsafe)** → **Allow**.
   (Google shows "unsafe" for every personal script; it is your own code.)
5. Click **Deploy → New deployment** → gear icon → **Web app**.
   - Execute as: **Me**
   - Who has access: **Anyone**
   Click **Deploy** and copy the **Web app URL** (it ends with `/exec`).
6. Put that URL in `config.json` as `mailRelayUrl` (or send it to Claude to do it).

Installed apps read `config.json` from GitHub, so no new app version is needed.

## Limits

- A free Gmail account can send about 100 emails a day. The script stops at 90, and at 15 a
  day for any one address, so nobody can use it to send spam from your account.
- To change the code later: edit, then **Deploy → Manage deployments → Edit → New version**,
  so the URL stays the same.
