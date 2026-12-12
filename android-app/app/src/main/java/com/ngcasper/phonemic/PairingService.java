package com.ngcasper.phonemic;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import java.net.InetAddress;

import io.github.muntashirakon.adb.android.AdbMdns;

/**
 * One-time pairing with this phone's Wireless debugging.
 * While the user has "Pair device with pairing code" open in Settings, this service finds the
 * pairing port and shows a notification where the 6-digit code can be typed without leaving Settings.
 */
public class PairingService extends Service {

    public static final String ACTION_START = "start";
    private static final String ACTION_CODE = "code";
    private static final String ACTION_STOP = "stop";
    private static final String KEY_CODE = "pairing_code";
    private static final String CHANNEL = "pairing";
    private static final int NOTIFICATION_ID = 7;

    private AdbMdns mdns;
    private volatile int pairingPort = -1;
    private volatile boolean busy;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : String.valueOf(intent.getAction());
        switch (action) {
            case ACTION_CODE:
                Bundle results = RemoteInput.getResultsFromIntent(intent);
                CharSequence code = results == null ? null : results.getCharSequence(KEY_CODE);
                Log.i(TAG, "code entered, port=" + pairingPort);
                if (code != null) pair(code.toString().trim());
                break;
            case ACTION_STOP:
                finish();
                break;
            default:
                start();
        }
        return START_NOT_STICKY;
    }

    private void start() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Pairing", NotificationManager.IMPORTANCE_HIGH));
        Notification n = searching();
        // "Connected device" type: no 3-minute limit (the old "short service" type had one).
        startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        // Give up after 10 minutes so the notification doesn't stay forever.
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(() -> {
            if (!busy) {
                notify(simple("Pairing stopped", "Open Phone Mic and tap “Start” again.", false));
                stopMdns();
                stopForeground(STOP_FOREGROUND_DETACH);
                stopSelf();
            }
        }, 10 * 60_000L);
        if (mdns == null) {
            Log.i(TAG, "starting mDNS discovery for pairing");
            mdns = new AdbMdns(this, AdbMdns.SERVICE_TYPE_TLS_PAIRING, this::onPort);
            mdns.start();
        }
    }

    private static final String TAG = "PhoneMicPair";

    private void onPort(InetAddress host, int port) {
        Log.i(TAG, "pairing service found: " + host + ":" + port);
        if (port <= 0 || busy) return;
        pairingPort = port;
        notify(askCode("Pairing code screen found", "Tap “Enter code” and type the 6-digit Wi‑Fi pairing code shown in Settings."));
    }

    private void pair(String code) {
        if (busy) return;
        if (pairingPort <= 0) {
            notify(searching());
            return;
        }
        busy = true;
        notify(simple("Pairing…", "Please wait.", true));
        new Thread(() -> {
            try {
                boolean ok = AdbManager.get(this).pair("127.0.0.1", pairingPort, code);
                if (!ok) throw new IllegalStateException("pairing refused");
            } catch (Throwable t) {
                Log.e(TAG, "pairing failed", t);
                busy = false;
                notify(askCode("Code not accepted", "Check the 6-digit code in Settings and try again."));
                return;
            }
            MicJob.setPaired(this, true);
            notify(simple("Paired ✓", "Finishing setup…", true));
            try {
                // First connection grants the app the right to switch debugging on/off by itself.
                String[] r = MicJob.runBlocking(this, MicJob.CMD_STATUS, m -> { });
                boolean ok2 = r[0].equals(MicJob.Outcome.ON.name()) || r[0].equals(MicJob.Outcome.OFF.name());
                notify(simple(ok2 ? "Setup complete ✓" : "Paired ✓ – one more step",
                        ok2 ? "Go back to Phone Mic." : "Open Phone Mic → Set up → step 6 “Finish”.", false));
            } catch (Throwable t) {
                Log.e(TAG, "setup after pairing failed", t);
                notify(simple("Paired ✓ – one more step", "Open Phone Mic → Set up → step 6 “Finish”.", false));
            }
            stopMdns();
            stopForeground(STOP_FOREGROUND_DETACH);
            stopSelf();
        }, "pairing").start();
    }

    private void finish() {
        stopMdns();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void stopMdns() {
        if (mdns != null) {
            mdns.stop();
            mdns = null;
        }
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        stopMdns();
        super.onDestroy();
    }

    // ---------- Notifications ----------

    private Notification searching() {
        return base("Phone Mic: waiting for the pairing code",
                "In Settings tap “Wireless debugging” → “Pair device with pairing code”. A 6-digit code appears; "
                        + "then come back here and tap “Enter code”.", true)
                .addAction(stopAction())
                .build();
    }

    private Notification askCode(String title, String text) {
        RemoteInput input = new RemoteInput.Builder(KEY_CODE).setLabel("6-digit code").build();
        Intent i = new Intent(this, PairingService.class).setAction(ACTION_CODE);
        PendingIntent pi = PendingIntent.getService(this, 1, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
        Notification.Action enter = new Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_mic), "Enter code", pi)
                .addRemoteInput(input)
                .build();
        return base(title, text, true).addAction(enter).addAction(stopAction()).build();
    }

    private Notification simple(String title, String text, boolean ongoing) {
        return base(title, text, ongoing).build();
    }

    private Notification.Builder base(String title, String text, boolean ongoing) {
        Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_mic)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setOngoing(ongoing)
                .setOnlyAlertOnce(false)
                .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE));
    }

    private Notification.Action stopAction() {
        Intent i = new Intent(this, PairingService.class).setAction(ACTION_STOP);
        PendingIntent pi = PendingIntent.getService(this, 2, i, PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(null, "Cancel", pi).build();
    }

    private void notify(Notification n) {
        getSystemService(NotificationManager.class).notify(NOTIFICATION_ID, n);
    }
}
