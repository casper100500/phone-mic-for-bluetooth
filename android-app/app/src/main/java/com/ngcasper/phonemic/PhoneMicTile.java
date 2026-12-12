package com.ngcasper.phonemic;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile: one tap to switch the phone mic on or off. */
public class PhoneMicTile extends TileService {

    public static void requestUpdate(Context ctx) {
        TileService.requestListeningState(ctx, new ComponentName(ctx, PhoneMicTile.class));
    }

    @Override
    public void onStartListening() {
        if (MicController.shizukuState() != MicController.ShizukuState.READY) {
            paint(Tile.STATE_UNAVAILABLE, "Start Shizuku");
            return;
        }
        MicController.run(MicController.ACTION_STATUS, (err, active) -> paintActive(err, active));
    }

    @Override
    public void onClick() {
        if (MicController.shizukuState() != MicController.ShizukuState.READY) {
            openApp();
            return;
        }
        Tile tile = getQsTile();
        boolean turnOn = tile == null || tile.getState() != Tile.STATE_ACTIVE;
        MicController.run(turnOn ? MicController.ACTION_ON : MicController.ACTION_OFF,
                (err, active) -> paintActive(err, active));
    }

    private void paintActive(String err, boolean active) {
        if (!err.isEmpty()) paint(Tile.STATE_INACTIVE, "Error");
        else paint(active ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE, active ? "On" : "Off");
    }

    private void paint(int state, String subtitle) {
        Tile tile = getQsTile();
        if (tile == null) return;
        tile.setState(state);
        tile.setSubtitle(subtitle);
        tile.updateTile();
    }

    @SuppressWarnings("deprecation")
    private void openApp() {
        Intent i = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE));
        } else {
            startActivityAndCollapse(i);
        }
    }
}
