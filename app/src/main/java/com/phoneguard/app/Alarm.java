package com.phoneguard.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;

/**
 * Plays a loud alarm (even when the phone is on silent) and blocks until it ends or the owner
 * stops it (notification or app, which needs the PhoneGuard PIN).
 */
final class Alarm {
    private static volatile boolean stopRequested = false;
    private static volatile boolean ringing = false;

    private Alarm() {
    }

    static boolean isRinging() {
        return ringing;
    }

    /** Stops the alarm that is ringing now, if any. */
    static void stop() {
        stopRequested = true;
    }

    @SuppressWarnings("deprecation")
    static void play(Context c, long durationMs) {
        stopRequested = false;
        ringing = true;
        Notifs.showAlarm(c);
        AudioManager am = c.getSystemService(AudioManager.class);
        int oldVolume = -1;
        if (am != null) {
            try {
                oldVolume = am.getStreamVolume(AudioManager.STREAM_ALARM);
                am.setStreamVolume(AudioManager.STREAM_ALARM,
                        am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0);
            } catch (RuntimeException ignored) {
                // Do Not Disturb can block volume changes; play anyway.
            }
        }

        MediaPlayer player = null;
        try {
            Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (uri == null) {
                uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            }
            if (uri != null) {
                player = new MediaPlayer();
                player.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build());
                player.setDataSource(c, uri);
                player.setLooping(true);
                player.prepare();
                player.start();
            }
        } catch (Exception e) {
            if (player != null) {
                player.release();
            }
            player = null;
        }

        ToneGenerator tone = null;
        if (player == null) {
            try {
                tone = new ToneGenerator(AudioManager.STREAM_ALARM, ToneGenerator.MAX_VOLUME);
                tone.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, (int) durationMs);
            } catch (RuntimeException e) {
                tone = null;
            }
        }

        Vibrator vibrator = c.getSystemService(Vibrator.class);
        long[] pattern = {0L, 800L, 400L};
        try {
            if (vibrator != null) {
                if (Build.VERSION.SDK_INT >= 26) {
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0));
                } else {
                    vibrator.vibrate(pattern, 0);
                }
            }
        } catch (RuntimeException ignored) {
            // Vibration is a bonus only.
        }

        try {
            long end = System.currentTimeMillis() + durationMs;
            while (!stopRequested && System.currentTimeMillis() < end) {
                Thread.sleep(250);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            ringing = false;
            Notifs.cancelAlarm(c);
            if (stopRequested) {
                EventLog.add(c, "Alarm stopped by the owner.");
            }
            if (player != null) {
                try {
                    player.stop();
                } catch (RuntimeException ignored) {
                    // Already stopped.
                }
                player.release();
            }
            if (tone != null) {
                tone.stopTone();
                tone.release();
            }
            if (vibrator != null) {
                try {
                    vibrator.cancel();
                } catch (RuntimeException ignored) {
                    // Nothing to stop.
                }
            }
            if (am != null && oldVolume >= 0) {
                try {
                    am.setStreamVolume(AudioManager.STREAM_ALARM, oldVolume, 0);
                } catch (RuntimeException ignored) {
                    // Leave the volume as it is.
                }
            }
        }
    }
}
