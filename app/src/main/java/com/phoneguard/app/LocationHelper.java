package com.phoneguard.app;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.HandlerThread;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

final class LocationHelper {
    private static final long FRESH_ENOUGH_MS = 2L * 60L * 1000L;

    private LocationHelper() {
    }

    static boolean hasFine(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    static boolean hasPermission(Context c) {
        return hasFine(c) || c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    static boolean hasBackground(Context c) {
        if (Build.VERSION.SDK_INT < 29) {
            return hasPermission(c);
        }
        return c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    static boolean isEnabled(Context c) {
        try {
            LocationManager lm = c.getSystemService(LocationManager.class);
            if (lm == null) {
                return false;
            }
            if (Build.VERSION.SDK_INT >= 28) {
                return lm.isLocationEnabled();
            }
            return lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Returns the best location we can get, or null. With waitMs > 0 it also asks for a fresh fix
     * and waits up to waitMs for it.
     */
    static Location get(Context c, long waitMs) {
        if (!hasPermission(c)) {
            return null;
        }
        LocationManager lm = c.getSystemService(LocationManager.class);
        if (lm == null) {
            return null;
        }
        boolean fine = hasFine(c);
        List<String> providers;
        try {
            providers = lm.getProviders(true);
        } catch (RuntimeException e) {
            return null;
        }

        Location best = null;
        for (String p : providers) {
            try {
                best = better(best, lm.getLastKnownLocation(p));
            } catch (RuntimeException ignored) {
                // Provider not allowed for this permission level.
            }
        }
        if (waitMs <= 0) {
            return best;
        }
        if (best != null && System.currentTimeMillis() - best.getTime() < FRESH_ENOUGH_MS
                && best.hasAccuracy() && best.getAccuracy() <= 50f) {
            return best;
        }

        final Location[] fresh = new Location[1];
        final CountDownLatch goodFix = new CountDownLatch(1);
        LocationListener listener = new LocationListener() {
            @Override
            public void onLocationChanged(Location location) {
                synchronized (fresh) {
                    fresh[0] = better(fresh[0], location);
                }
                if (location != null && location.hasAccuracy() && location.getAccuracy() <= 30f) {
                    goodFix.countDown();
                }
            }

            // These three must exist for phones older than Android 11.
            @Override
            public void onStatusChanged(String provider, int status, Bundle extras) {
            }

            @Override
            public void onProviderEnabled(String provider) {
            }

            @Override
            public void onProviderDisabled(String provider) {
            }
        };

        HandlerThread thread = new HandlerThread("location-fix");
        thread.start();
        boolean requested = false;
        try {
            for (String p : providers) {
                if (LocationManager.PASSIVE_PROVIDER.equals(p)) {
                    continue;
                }
                if (LocationManager.GPS_PROVIDER.equals(p) && !fine) {
                    continue;
                }
                try {
                    lm.requestLocationUpdates(p, 1000L, 0f, listener, thread.getLooper());
                    requested = true;
                } catch (RuntimeException ignored) {
                    // Try the other providers.
                }
            }
            if (requested) {
                goodFix.await(waitMs, TimeUnit.MILLISECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            try {
                lm.removeUpdates(listener);
            } catch (RuntimeException ignored) {
                // Nothing more to do.
            }
            thread.quitSafely();
        }
        synchronized (fresh) {
            return better(best, fresh[0]);
        }
    }

    private static Location better(Location a, Location b) {
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        long diff = b.getTime() - a.getTime();
        if (diff > FRESH_ENOUGH_MS) {
            return b;
        }
        if (diff < -FRESH_ENOUGH_MS) {
            return a;
        }
        return accuracy(b) < accuracy(a) ? b : a;
    }

    private static float accuracy(Location l) {
        return l.hasAccuracy() ? l.getAccuracy() : 99999f;
    }
}
