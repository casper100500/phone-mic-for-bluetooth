package com.ngcasper.phonemic;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile: one tap to switch the phone mic on or off (Auto Blocker must be off). */
public class PhoneMicTile extends TileService {

    public static void requestUpdate(Context ctx) {
        TileService.requestListeningState(ctx, new ComponentName(ctx, PhoneMicTile.class));
    }

    @Override
    public void onStartListening() {
        if (!MicJob.isReady(this)) {
            paint(Tile.STATE_INACTIVE, "Set up in app");
            return;
        }
        String last = MicJob.lastState(this);
        if (last.equals("on")) paint(Tile.STATE_ACTIVE, "On");
        else paint(Tile.STATE_INACTIVE, last.equals("off") ? "Off" : "Tap to switch");
    }

    @Override
    public void onClick() {
        if (!MicJob.isReady(this)) {
            openApp();
            return;
        }
        Tile tile = getQsTile();
        boolean turnOn = tile == null || tile.getState() != Tile.STATE_ACTIVE;
        paint(Tile.STATE_UNAVAILABLE, "Working…");
        MicJob.run(this, turnOn ? MicJob.CMD_ON : MicJob.CMD_OFF, new MicJob.Listener() {
            @Override
            public void onProgress(String message) {
            }

            @Override
            public void onDone(MicJob.Outcome outcome, String detail) {
                if (outcome == MicJob.Outcome.ON) paint(Tile.STATE_ACTIVE, "On");
                else if (outcome == MicJob.Outcome.OFF) paint(Tile.STATE_INACTIVE, "Off");
                else paint(Tile.STATE_INACTIVE, "Failed – open app");
            }
        });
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
