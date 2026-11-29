/**
 * PhoneGuard mail service (Google Apps Script).
 *
 * The PhoneGuard app sends alert details here; this script emails them with your Google
 * account. Users of the app never need a password.
 *
 * Deploy once: see server/README.md.
 */

// Must match "mailRelayKey" in config.json in the repository.
const KEY = 'pg_gFew5JpzT8vUl9PibOAHAVTo';

// Limits that stop anyone from using the service to send spam from your account.
const MAX_PER_ADDRESS_PER_DAY = 15;
const MAX_TOTAL_PER_DAY = 90;
const MAX_RECIPIENTS = 3;

function doPost(e) {
  try {
    const data = JSON.parse(e.postData.contents);
    if (data.key !== KEY) {
      return reply({ ok: false, error: 'bad key' });
    }
    const to = String(data.to || '')
      .split(/[,;\s]+/)
      .map(function (s) { return s.trim(); })
      .filter(function (s) { return /^[^@\s<>,;]+@[^@\s<>,;]+\.[^@\s<>,;]+$/.test(s); })
      .slice(0, MAX_RECIPIENTS);
    if (to.length === 0) {
      return reply({ ok: false, error: 'no valid email address' });
    }

    const lock = LockService.getScriptLock();
    lock.waitLock(15000);
    try {
      const props = PropertiesService.getScriptProperties();
      const day = Utilities.formatDate(new Date(), 'GMT', 'yyyyMMdd');
      const counts = JSON.parse(props.getProperty('counts_' + day) || '{}');
      const total = counts['*'] || 0;
      if (total + to.length > MAX_TOTAL_PER_DAY || MailApp.getRemainingDailyQuota() < to.length) {
        return reply({ ok: false, error: 'daily email limit reached, try again tomorrow' });
      }
      for (var i = 0; i < to.length; i++) {
        if ((counts[to[i]] || 0) >= MAX_PER_ADDRESS_PER_DAY) {
          return reply({ ok: false, error: 'daily limit for ' + to[i] + ' reached' });
        }
      }

      const subject = 'PhoneGuard: ' + String(data.subject || 'Alert')
        .replace(/^PhoneGuard:?\s*/i, '').slice(0, 150);
      const body = String(data.body || '').slice(0, 8000)
        + '\n\n--\nPhoneGuard app ' + String(data.app || '').slice(0, 20);
      MailApp.sendEmail({ to: to.join(','), subject: subject, body: body, name: 'PhoneGuard' });

      counts['*'] = total + to.length;
      to.forEach(function (a) { counts[a] = (counts[a] || 0) + 1; });
      props.setProperty('counts_' + day, JSON.stringify(counts));
      cleanOldCounts(props, day);
    } finally {
      lock.releaseLock();
    }
    return reply({ ok: true });
  } catch (err) {
    return reply({ ok: false, error: String(err).slice(0, 200) });
  }
}

/** Opening the web app address in a browser shows that the service is running. */
function doGet() {
  return reply({ ok: true, service: 'PhoneGuard mail service', remainingToday: MailApp.getRemainingDailyQuota() });
}

/** Run this once from the editor to give the script permission to send email. */
function authorize() {
  Logger.log('Emails left today: ' + MailApp.getRemainingDailyQuota());
}

function cleanOldCounts(props, today) {
  const all = props.getKeys();
  for (var i = 0; i < all.length; i++) {
    if (all[i].indexOf('counts_') === 0 && all[i] !== 'counts_' + today) {
      props.deleteProperty(all[i]);
    }
  }
}

function reply(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}
