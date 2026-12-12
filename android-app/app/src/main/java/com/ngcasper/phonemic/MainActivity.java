package com.ngcasper.phonemic;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;

import rikka.shizuku.Shizuku;

public class MainActivity extends AppCompatActivity {

    private static final int SHIZUKU_PERMISSION_CODE = 42;
    private static final int MIC_PERMISSION_CODE = 43;
    private static final String SHIZUKU_PACKAGE = "moe.shizuku.privileged.api";

    private enum Status { ON, OFF, UNKNOWN, CHECKING }

    private FrameLayout statusCircle;
    private ImageView statusIcon;
    private TextView statusTitle;
    private TextView statusText;
    private TextView statusSource;
    private View routeRow;
    private ImageView micRouteIcon;
    private TextView micRouteText;
    private MaterialButton checkButton;
    private ImageView shizukuIcon;
    private TextView shizukuText;
    private MaterialButton onButton;
    private MaterialButton offButton;
    private MaterialButton permissionButton;
    private MaterialButton getShizukuButton;

    private boolean autoChecked;

    private final Shizuku.OnBinderReceivedListener binderReceived = this::onShizukuChanged;
    private final Shizuku.OnBinderDeadListener binderDead = this::onShizukuChanged;
    private final Shizuku.OnRequestPermissionResultListener permissionResult =
            (code, result) -> onShizukuChanged();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusCircle = findViewById(R.id.statusCircle);
        statusIcon = findViewById(R.id.statusIcon);
        statusTitle = findViewById(R.id.statusTitle);
        statusText = findViewById(R.id.statusText);
        statusSource = findViewById(R.id.statusSource);
        routeRow = findViewById(R.id.routeRow);
        micRouteIcon = findViewById(R.id.micRouteIcon);
        micRouteText = findViewById(R.id.micRouteText);
        checkButton = findViewById(R.id.checkButton);
        shizukuIcon = findViewById(R.id.shizukuIcon);
        shizukuText = findViewById(R.id.shizukuText);
        onButton = findViewById(R.id.onButton);
        offButton = findViewById(R.id.offButton);
        permissionButton = findViewById(R.id.permissionButton);
        getShizukuButton = findViewById(R.id.getShizukuButton);

        checkButton.setOnClickListener(v -> checkStatus());
        onButton.setOnClickListener(v -> change(MicController.ACTION_ON));
        offButton.setOnClickListener(v -> change(MicController.ACTION_OFF));
        permissionButton.setOnClickListener(v -> Shizuku.requestPermission(SHIZUKU_PERMISSION_CODE));
        getShizukuButton.setOnClickListener(v -> openShizukuOrStore());

        Shizuku.addBinderReceivedListenerSticky(binderReceived);
        Shizuku.addBinderDeadListener(binderDead);
        Shizuku.addRequestPermissionResultListener(permissionResult);

        showStatus(Status.UNKNOWN, "Not checked yet", "Tap “Check now” to see which mic calls use.", "");
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateShizukuCard();
        if (!autoChecked) {
            autoChecked = true;
            checkStatus();
        }
    }

    @Override
    protected void onDestroy() {
        Shizuku.removeBinderReceivedListener(binderReceived);
        Shizuku.removeBinderDeadListener(binderDead);
        Shizuku.removeRequestPermissionResultListener(permissionResult);
        super.onDestroy();
    }

    private void onShizukuChanged() {
        updateShizukuCard();
        if (MicController.shizukuState() == MicController.ShizukuState.READY) checkStatus();
    }

    // ---------- Status ----------

    private void checkStatus() {
        if (MicController.shizukuState() == MicController.ShizukuState.READY) {
            showStatus(Status.CHECKING, "Checking…", "", "");
            MicController.run(MicController.ACTION_STATUS, (err, active) -> {
                if (!err.isEmpty()) {
                    liveCheck();
                } else {
                    showSetting(active, "Read from Android’s audio settings (via Shizuku)");
                }
            });
            return;
        }
        liveCheck();
    }

    private void liveCheck() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            showStatus(Status.UNKNOWN, "Mic permission needed",
                    "To test which mic calls use, allow microphone access, then tap “Check now”.", "");
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERMISSION_CODE);
            return;
        }
        AudioManager am = getSystemService(AudioManager.class);
        if (LiveCheck.findBuds(am) == null) {
            showStatus(Status.UNKNOWN, "Connect your buds",
                    "The check needs Bluetooth buds connected. Then tap “Check now”.", "");
            return;
        }
        showStatus(Status.CHECKING, "Checking…", "Testing a call-style connection to your buds (1–3 s).", "");
        checkButton.setEnabled(false);
        LiveCheck.run(this, (result, detail) -> {
            checkButton.setEnabled(true);
            String source = "Live test with your buds";
            switch (result) {
                case PHONE_MIC:
                    showSetting(true, source);
                    break;
                case BUDS_MIC:
                    showSetting(false, source);
                    break;
                case NO_BUDS:
                    showStatus(Status.UNKNOWN, "Connect your buds",
                            "The check needs Bluetooth buds connected.", "");
                    break;
                case NO_PERMISSION:
                    showStatus(Status.UNKNOWN, "Mic permission needed",
                            "Allow microphone access to run the check.", "");
                    break;
                default:
                    showStatus(Status.UNKNOWN, "Couldn’t tell",
                            "Android didn’t say which mic it would use.", detail);
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == MIC_PERMISSION_CODE && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            liveCheck();
        }
    }

    private void showSetting(boolean phoneMic, String source) {
        if (phoneMic) {
            showStatus(Status.ON, "Phone mic is ON",
                    "In calls with your buds, people hear you through the phone’s mic.", source);
        } else {
            showStatus(Status.OFF, "Phone mic is OFF",
                    "Calls use the buds’ own mic (normal Android behaviour).", source);
        }
    }

    private void showStatus(Status s, String title, String text, String source) {
        int color;
        int icon;
        switch (s) {
            case ON:
                color = R.color.ng_green;
                icon = R.drawable.ic_mic;
                break;
            case OFF:
                color = R.color.ng_grey;
                icon = R.drawable.ic_mic_off;
                break;
            case CHECKING:
                color = R.color.ng_blue;
                icon = R.drawable.ic_refresh;
                break;
            default:
                color = R.color.ng_amber;
                icon = R.drawable.ic_info;
        }
        statusCircle.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, color)));
        statusIcon.setImageResource(icon);
        statusTitle.setText(title);
        statusText.setText(text);
        statusSource.setText(source);
        statusSource.setVisibility(source.isEmpty() ? View.GONE : View.VISIBLE);

        boolean known = s == Status.ON || s == Status.OFF;
        routeRow.setVisibility(known ? View.VISIBLE : View.GONE);
        if (known) {
            micRouteIcon.setImageResource(s == Status.ON ? R.drawable.ic_smartphone : R.drawable.ic_headphones);
            micRouteText.setText(s == Status.ON ? "Phone mic" : "Buds mic");
        }
    }

    // ---------- Change (needs Shizuku) ----------

    private void change(int action) {
        onButton.setEnabled(false);
        offButton.setEnabled(false);
        showStatus(Status.CHECKING, "Applying…", "", "");
        MicController.run(action, (err, active) -> {
            onButton.setEnabled(true);
            offButton.setEnabled(true);
            if (!err.isEmpty()) {
                showStatus(Status.UNKNOWN, "Couldn’t change it", err, "");
            } else {
                showSetting(active, "Read from Android’s audio settings (via Shizuku)");
            }
            PhoneMicTile.requestUpdate(this);
        });
    }

    private void updateShizukuCard() {
        boolean installed = isInstalled(SHIZUKU_PACKAGE);
        MicController.ShizukuState s = MicController.shizukuState();
        boolean ready = s == MicController.ShizukuState.READY;

        onButton.setVisibility(ready ? View.VISIBLE : View.GONE);
        offButton.setVisibility(ready ? View.VISIBLE : View.GONE);
        permissionButton.setVisibility(s == MicController.ShizukuState.NO_PERMISSION ? View.VISIBLE : View.GONE);
        getShizukuButton.setVisibility(s == MicController.ShizukuState.NOT_RUNNING ? View.VISIBLE : View.GONE);
        getShizukuButton.setText(installed ? "Open Shizuku" : "Get Shizuku (Google Play)");

        int tint;
        if (ready) {
            shizukuText.setText("Shizuku is running — you can switch the phone mic on or off.");
            tint = R.color.ng_green;
        } else if (s == MicController.ShizukuState.NO_PERMISSION) {
            shizukuText.setText("Shizuku is running. Allow this app to use it.");
            tint = R.color.ng_amber;
        } else if (installed) {
            shizukuText.setText("Shizuku is installed but not started. Start it to change the setting.");
            tint = R.color.ng_amber;
        } else {
            shizukuText.setText("Changing the setting needs the free Shizuku app.");
            tint = R.color.ng_grey;
        }
        shizukuIcon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(this, tint)));
    }

    private boolean isInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void openShizukuOrStore() {
        Intent launch = getPackageManager().getLaunchIntentForPackage(SHIZUKU_PACKAGE);
        if (launch != null) {
            startActivity(launch);
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + SHIZUKU_PACKAGE)));
        } catch (Exception e) {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=" + SHIZUKU_PACKAGE)));
        }
    }
}
