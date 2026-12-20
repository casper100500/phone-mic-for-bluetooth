package com.ngcasper.phonemic;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Android forgets the forced mic when the phone restarts. If the phone mic was on before,
 * show a reminder that opens the app, where one tap switches it back.
 */
public final class BootReceiver extends BroadcastReceiver {

    private static final String CHANNEL = "restart";
    private static final int ID = 3;

    @Override
    public void onReceive(Context c, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        if (MicJob.wasOnBeforeRestart(c)) showReminder(c);
    }

    static void showReminder(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(
                CHANNEL, "After a restart", NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent open = PendingIntent.getActivity(c, 0,
                new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE);
        String text = "The restart switched calls and recordings back to the headphones mic. "
                + "Tap to open Phone Mic and switch to the phone mic again.";
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_mic)
                .setContentTitle("Phone mic is off after the restart")
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build();
        try {
            nm.notify(ID, n);
        } catch (SecurityException e) {
            Log.w("PhoneMicBoot", "No notification permission: " + e);
        }
    }

    static void cancelReminder(Context c) {
        c.getSystemService(NotificationManager.class).cancel(ID);
    }
}
