package com.phoneguard.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

import java.util.Locale;

/**
 * SMS commands from any phone: "LOCATE 1234", "ALARM 1234", "LOCK 1234", "LOST 1234",
 * "FOUND 1234" (1234 = the owner's PIN). "PR" may be put in front, like "PR LOCATE 1234".
 */
public class SmsCommandReceiver extends BroadcastReceiver {
    static final String CMD_LOCATE = "LOCATE";
    static final String CMD_ALARM = "ALARM";
    static final String CMD_LOCK = "LOCK";
    static final String CMD_LOST = "LOST";
    static final String CMD_FOUND = "FOUND";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) {
            return;
        }
        SmsMessage[] messages;
        try {
            messages = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        } catch (RuntimeException e) {
            return;
        }
        if (messages == null || messages.length == 0 || messages[0] == null) {
            return;
        }
        String from = messages[0].getOriginatingAddress();
        StringBuilder body = new StringBuilder();
        for (SmsMessage m : messages) {
            if (m != null && m.getMessageBody() != null) {
                body.append(m.getMessageBody());
            }
        }
        String[] cmd = parse(body.toString());
        if (cmd == null || from == null || !Prefs.isSetupDone(context)) {
            return;
        }

        long now = System.currentTimeMillis();
        if (Prefs.commandsLockedOut(context, now)) {
            EventLog.add(context, "Ignored SMS command from " + from + " (too many wrong PINs).");
            return;
        }
        if (!Prefs.checkPin(context, cmd[1])) {
            Prefs.recordBadCommand(context, now);
            EventLog.add(context, "SMS command with WRONG PIN from " + from);
            return;
        }

        int subId = intent.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX",
                intent.getIntExtra("subscription", -1));
        String name = cmd[0];
        EventLog.add(context, "SMS command " + name + " from " + from);

        switch (name) {
            case CMD_LOCK: {
                boolean ok = AdminHelper.lockNow(context);
                SmsHelper.send(context, subId, from, Messages.locked(context, ok));
                return;
            }
            case CMD_FOUND: {
                Prefs.setLost(context, false, null, now);
                SmsHelper.send(context, subId, from, Messages.lostOff(context));
                return;
            }
            case CMD_LOST: {
                Prefs.setLost(context, true, from, now);
                SmsHelper.send(context, subId, from, Messages.lostOn(context));
                Guard.dispatch(context, Guard.task(Guard.T_LOST_TICK, subId, null), goAsync());
                return;
            }
            case CMD_ALARM: {
                Guard.dispatch(context, Guard.task(Guard.T_ALARM, subId, from), goAsync());
                return;
            }
            case CMD_LOCATE: {
                Guard.dispatch(context, Guard.task(Guard.T_LOCATE, subId, from), goAsync());
                return;
            }
            default:
                // parse() only returns the commands above.
                break;
        }
    }

    /** Returns {COMMAND, PIN} or null if the text is not a command. */
    static String[] parse(String text) {
        if (text == null) {
            return null;
        }
        String[] w = text.trim().toUpperCase(Locale.US).split("\\s+");
        int i = 0;
        if (w.length == 3 && ("PR".equals(w[0]) || "PHONEGUARD".equals(w[0]))) {
            i = 1;
        } else if (w.length != 2) {
            return null;
        }
        String c = w[i];
        String pin = w[i + 1];
        boolean known = CMD_LOCATE.equals(c) || CMD_ALARM.equals(c) || CMD_LOCK.equals(c)
                || CMD_LOST.equals(c) || CMD_FOUND.equals(c);
        if (!known || !pin.matches("\\d{4,8}")) {
            return null;
        }
        return new String[]{c, pin};
    }
}
