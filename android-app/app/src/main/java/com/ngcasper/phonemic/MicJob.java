package com.ngcasper.phonemic;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

import io.github.muntashirakon.adb.AdbPairingRequiredException;

/**
 * One full round, without a PC:
 *   1. switch on Developer options + Wireless debugging (the app may do this itself once it has
 *      WRITE_SECURE_SETTINGS, which it grants itself during the first successful connection)
 *   2. connect to this phone's own Wireless debugging (paired once)
 *   3. run MicRouteMain as the ADB shell user (set / clear / status)
 *   4. switch Wireless debugging, USB debugging and Developer options off again
 */
public final class MicJob {

    public static final String CMD_ON = "set";
    public static final String CMD_OFF = "clear";
    public static final String CMD_STATUS = "status";

    public enum Outcome { ON, OFF, NO_WIFI, AUTO_BLOCKER_ON, NEEDS_PAIRING, CANNOT_CONNECT, FAILED }

    public interface Listener {
        void onProgress(String message);

        void onDone(Outcome outcome, String detail);
    }

    private static final String PREFS = "phonemic";
    private static final String KEY_PAIRED = "paired";
    private static final String KEY_LAST = "last_state";
    private static final Object LOCK = new Object();

    /** Last state the app set or read: "on", "off" or "" (unknown). Reset by a phone restart. */
    public static String lastState(Context c) {
        if (prefs(c).getInt(KEY_BOOT, -1) != bootCount(c)) return "";
        return prefs(c).getString(KEY_LAST, "");
    }

    private static final String KEY_BOOT = "last_boot";

    private static int bootCount(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
    }

    private static void saveLast(Context c, String state) {
        prefs(c).edit().putString(KEY_LAST, state).putInt(KEY_BOOT, bootCount(c)).apply();
        BootReceiver.cancelReminder(c);
    }

    /** The phone mic was forced on, and the phone has restarted since (Android forgets it). */
    public static boolean wasOnBeforeRestart(Context c) {
        return "on".equals(prefs(c).getString(KEY_LAST, ""))
                && prefs(c).getInt(KEY_BOOT, -1) != bootCount(c);
    }

    public static void forgetLastState(Context c) {
        prefs(c).edit().remove(KEY_LAST).apply();
    }

    private MicJob() {
    }

    // ---------- State helpers ----------

    public static boolean canToggleDebugging(Context c) {
        return c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean isPaired(Context c) {
        return prefs(c).getBoolean(KEY_PAIRED, false);
    }

    public static void setPaired(Context c, boolean paired) {
        prefs(c).edit().putBoolean(KEY_PAIRED, paired).apply();
    }

    /** Setup is complete: paired, and the app may switch debugging on and off by itself. */
    public static boolean isReady(Context c) {
        return isPaired(c) && canToggleDebugging(c);
    }

    public static boolean developerOptionsOn(Context c) {
        return Settings.Global.getInt(c.getContentResolver(),
                Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1;
    }

    /**
     * Samsung Auto Blocker main switch ("rampart"): TRUE = on, FALSE = off, null = unknown
     * (not a Samsung phone, or the value can't be read).
     */
    public static Boolean autoBlockerOn(Context c) {
        try {
            String v = Settings.Secure.getString(c.getContentResolver(), "rampart_main_switch_enabled");
            if (v == null) return null;
            return v.trim().equals("1");
        } catch (Throwable t) {
            Log.w("PhoneMicJob", "Auto Blocker state not readable: " + t);
            return null;
        }
    }

    /** Wireless debugging switch: TRUE/FALSE, or null if this Android doesn't let apps read it. */
    public static Boolean wirelessDebuggingOn(Context c) {
        try {
            return Settings.Global.getInt(c.getContentResolver(), "adb_wifi_enabled") == 1;
        } catch (Settings.SettingNotFoundException e) {
            return false;
        } catch (Throwable t) {
            Log.w("PhoneMicJob", "Wireless debugging state not readable: " + t);
            return null;
        }
    }

    public static boolean usbDebuggingOn(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1;
    }

    /** Only works once the app has WRITE_SECURE_SETTINGS (after the first setup). */
    public static boolean enableDeveloperOptions(Context c) {
        try {
            return Settings.Global.putInt(c.getContentResolver(), Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 1);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Only works once the app has WRITE_SECURE_SETTINGS (after the first setup). */
    public static boolean enableWirelessDebugging(Context c) {
        try {
            ContentResolver cr = c.getContentResolver();
            Settings.Global.putInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 1);
            return Settings.Global.putInt(cr, "adb_wifi_enabled", 1);
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------- Options: what to switch off after each change ----------

    private static final String KEY_OFF_USB = "off_usb";
    private static final String KEY_OFF_DEV = "off_dev";

    public static boolean turnOffUsbAfter(Context c) {
        return prefs(c).getBoolean(KEY_OFF_USB, true);
    }

    public static boolean turnOffDevAfter(Context c) {
        return prefs(c).getBoolean(KEY_OFF_DEV, true);
    }

    public static void setTurnOffUsbAfter(Context c, boolean v) {
        prefs(c).edit().putBoolean(KEY_OFF_USB, v).apply();
    }

    public static void setTurnOffDevAfter(Context c, boolean v) {
        prefs(c).edit().putBoolean(KEY_OFF_DEV, v).apply();
    }

    public static boolean onWifi(Context c) {
        ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
        Network n = cm.getActiveNetwork();
        NetworkCapabilities caps = n == null ? null : cm.getNetworkCapabilities(n);
        return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---------- The job ----------

    public static void run(Context context, String command, Listener listener) {
        Context app = context.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            Outcome outcome;
            String detail = "";
            synchronized (LOCK) {
                try {
                    String[] r = runBlocking(app, command, msg -> main.post(() -> listener.onProgress(msg)));
                    outcome = Outcome.valueOf(r[0]);
                    detail = r[1];
                } catch (Throwable t) {
                    outcome = Outcome.FAILED;
                    detail = t.toString();
                }
            }
            Outcome fo = outcome;
            String fd = detail;
            main.post(() -> listener.onDone(fo, fd));
        }, "mic-job").start();
    }

    interface Progress {
        void say(String message);
    }

    /** Returns {Outcome name, detail}. */
    static String[] runBlocking(Context c, String command, Progress p) throws Exception {
        if (!onWifi(c)) return new String[]{Outcome.NO_WIFI.name(), ""};
        if (Boolean.TRUE.equals(autoBlockerOn(c))) return new String[]{Outcome.AUTO_BLOCKER_ON.name(), ""};

        boolean selfToggle = canToggleDebugging(c);
        if (selfToggle) {
            p.say("Switching on Wireless debugging…");
            ContentResolver cr = c.getContentResolver();
            Settings.Global.putInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 1);
            Settings.Global.putInt(cr, "adb_wifi_enabled", 1);
        }

        AdbManager adb = AdbManager.get(c);
        try {
            p.say("Connecting…");
            boolean connected;
            try {
                connected = adb.isConnected() || adb.autoConnect(c, 20_000);
            } catch (AdbPairingRequiredException e) {
                setPaired(c, false);
                return new String[]{Outcome.NEEDS_PAIRING.name(), ""};
            }
            Log.i("PhoneMicJob", "connected=" + connected);
            if (!connected) return new String[]{Outcome.CANNOT_CONNECT.name(), ""};
            setPaired(c, true);

            if (!selfToggle) {
                // First connection: let the app switch debugging on/off by itself from now on,
                // and stop Android from forgetting the pairing after 7 days of not using it.
                p.say("Finishing setup…");
                adb.exec("pm grant " + c.getPackageName() + " android.permission.WRITE_SECURE_SETTINGS");
                adb.exec("settings put global adb_allowed_connection_time 0");
            }

            p.say(command.equals(CMD_STATUS) ? "Reading setting…" : "Applying…");
            String apk = c.getApplicationInfo().sourceDir;
            String out = adb.exec("CLASSPATH=" + apk + " app_process /system/bin "
                    + MicRouteMain.class.getName() + " " + command);
            Log.i("PhoneMicJob", "mic command output: " + out);
            if (out.contains("STATE:ON")) {
                saveLast(c, "on");
                return new String[]{Outcome.ON.name(), ""};
            }
            if (out.contains("STATE:OFF")) {
                saveLast(c, "off");
                return new String[]{Outcome.OFF.name(), ""};
            }
            return new String[]{Outcome.FAILED.name(), out};
        } finally {
            try {
                adb.disconnect();
            } catch (Throwable ignored) {
            }
            switchDebuggingOff(c, p);
        }
    }

    /** After a change: Wireless debugging off, plus USB debugging / Developer options as chosen. */
    static void switchDebuggingOff(Context c, Progress p) {
        if (!canToggleDebugging(c)) return;
        p.say("Switching debugging off…");
        switchOff(c, turnOffUsbAfter(c), turnOffDevAfter(c));
    }

    /** "Switch all debugging off" button. Returns false if the app isn't allowed to. */
    public static boolean switchAllDebuggingOff(Context c) {
        if (!canToggleDebugging(c)) return false;
        switchOff(c, true, true);
        return true;
    }

    private static void switchOff(Context c, boolean usb, boolean dev) {
        ContentResolver cr = c.getContentResolver();
        try {
            Settings.Global.putInt(cr, "adb_wifi_enabled", 0);
            if (usb || dev) Settings.Global.putInt(cr, Settings.Global.ADB_ENABLED, 0);
            if (dev) Settings.Global.putInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0);
        } catch (Throwable ignored) {
        }
    }
}
