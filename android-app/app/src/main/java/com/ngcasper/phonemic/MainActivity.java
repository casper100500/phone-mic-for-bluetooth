package com.ngcasper.phonemic;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.media.AudioManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;

public class MainActivity extends AppCompatActivity {

    private static final int MIC_PERMISSION_CODE = 43;
    private static final int NOTIFY_PERMISSION_CODE = 44;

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

    private TextView controlTitle;
    private LinearLayout setupSteps;
    private View controls;
    private MaterialButton onButton;
    private MaterialButton offButton;
    private TextView progressText;
    private MaterialButton blockerButton;

    private boolean autoChecked;
    private boolean busy;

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
        controlTitle = findViewById(R.id.controlTitle);
        setupSteps = findViewById(R.id.setupSteps);
        controls = findViewById(R.id.controls);
        onButton = findViewById(R.id.onButton);
        offButton = findViewById(R.id.offButton);
        progressText = findViewById(R.id.progressText);
        blockerButton = findViewById(R.id.blockerButton);

        checkButton.setOnClickListener(v -> liveCheck());
        statusCircle.setOnClickListener(v -> onCircleTapped());
        onButton.setOnClickListener(v -> change(MicJob.CMD_ON));
        offButton.setOnClickListener(v -> change(MicJob.CMD_OFF));
        blockerButton.setOnClickListener(v -> openAutoBlocker());
        findViewById(R.id.redoSetupButton).setOnClickListener(v -> {
            MicJob.setPaired(this, false);
            refreshControls();
        });

        showStatus(Status.UNKNOWN, "Not checked yet", "Tap “Check now” to see which mic calls use.", "");
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshControls();
        if (!autoChecked) {
            autoChecked = true;
            liveCheck();
        }
    }

    // ---------- Status (live check, no debugging needed) ----------

    private void liveCheck() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            showStatus(Status.UNKNOWN, "Mic permission needed",
                    "The check makes a short test recording in “call mode” to see which mic Android picks. "
                            + "Nothing is saved.", "");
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
            switch (result) {
                case PHONE_MIC:
                    showSetting(true, "Live test with your buds");
                    break;
                case BUDS_MIC:
                    showSetting(false, "Live test with your buds");
                    break;
                case NO_BUDS:
                    showStatus(Status.UNKNOWN, "Connect your buds", "The check needs Bluetooth buds connected.", "");
                    break;
                default:
                    showStatus(Status.UNKNOWN, "Couldn’t tell", "Android didn’t say which mic it would use.", detail);
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (requestCode == MIC_PERMISSION_CODE && granted) liveCheck();
        if (requestCode == NOTIFY_PERMISSION_CODE) startPairing();
    }

    private void showSetting(boolean phoneMic, String source) {
        currentlyOn = phoneMic;
        if (MicJob.isReady(this)) source = source + "\nTap the circle to switch";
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

    // ---------- Setup checklist / everyday controls ----------

    private void refreshControls() {
        boolean ready = MicJob.isReady(this);
        controlTitle.setText(ready ? "Change setting" : "One-time setup");
        controls.setVisibility(ready ? View.VISIBLE : View.GONE);
        setupSteps.setVisibility(ready ? View.GONE : View.VISIBLE);
        if (!ready) buildSetupSteps();
        else updateBlockerHint();
        onButton.setEnabled(!busy);
        offButton.setEnabled(!busy);
    }

    private void buildSetupSteps() {
        setupSteps.removeAllViews();
        addIntro("Needed once. Afterwards the app switches debugging on and off by itself.");
        addStep(MicJob.onWifi(this), "1. Connect to Wi-Fi",
                "Wireless debugging only works on Wi-Fi.",
                "Wi-Fi", () -> startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)));
        Boolean blocker = MicJob.autoBlockerOn(this);
        addStep(Boolean.FALSE.equals(blocker), "2. Turn Auto Blocker OFF",
                blocker == null ? "Couldn’t read it. Make sure it’s off: Security and privacy → Auto Blocker."
                        : blocker ? "It’s ON and blocks debugging. Turn it off (you can turn it back on later)."
                        : "Off. You can turn it back on after setup.",
                Boolean.FALSE.equals(blocker) ? null : "Open", this::openAutoBlocker);
        boolean dev = MicJob.developerOptionsOn(this);
        addStep(dev, "3. Developer options ON",
                dev ? "Done." : "About phone → Software information → tap “Build number” 7 times.",
                dev ? null : "Open", () -> {
                    startActivity(new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS));
                    toast("Tap Software information → Build number 7 times");
                });
        boolean paired = MicJob.isPaired(this);
        addStep(paired, "4. Pair with Wireless debugging",
                paired ? "Done." : "Tap Start. Then: Wireless debugging → turn ON (tick “Always allow on this network”) "
                        + "→ Pair device with pairing code. Type the 6-digit code into the Phone Mic notification.",
                paired ? null : "Start", this::startPairing);
        if (paired) {
            addStep(MicJob.canToggleDebugging(this), "5. Finish setup",
                    "Lets the app switch debugging on and off by itself.",
                    "Finish", () -> change(MicJob.CMD_STATUS));
        }
    }

    private void addIntro(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
        t.setPadding(0, dp(6), 0, dp(6));
        setupSteps.addView(t);
    }

    private void addStep(boolean done, String title, String text, String buttonText, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));

        ImageView icon = new ImageView(this);
        icon.setImageResource(done ? R.drawable.ic_check_circle : R.drawable.ic_circle_outline);
        icon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(this,
                done ? R.color.ng_green : R.color.ng_grey)));
        row.addView(icon, new LinearLayout.LayoutParams(dp(24), dp(24)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, dp(8), 0);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall);
        TextView d = new TextView(this);
        d.setText(text);
        d.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        texts.addView(t);
        texts.addView(d);
        row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        if (buttonText != null) {
            MaterialButton b = new MaterialButton(this, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            b.setText(buttonText);
            b.setOnClickListener(v -> action.run());
            row.addView(b);
        }
        setupSteps.addView(row);
    }

    private void startPairing() {
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !notifyAsked) {
            notifyAsked = true;
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFY_PERMISSION_CODE);
            return;
        }
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            toast("Notifications are needed to type the pairing code. Allow them in app settings.");
            return;
        }
        startForegroundService(new Intent(this, PairingService.class).setAction(PairingService.ACTION_START));
        openWirelessDebugging();
        toast("Tap “Wireless debugging” → switch ON → “Pair device with pairing code”. "
                + "Then type the code into the Phone Mic notification.");
    }

    /** Opens Developer options scrolled to (and highlighting) the Wireless debugging row. */
    private void openWirelessDebugging() {
        startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                .putExtra(":settings:fragment_args_key", "toggle_adb_wireless"));
    }

    private boolean notifyAsked;

    private void openAutoBlocker() {
        try {
            // Samsung's own Auto Blocker screen.
            startActivity(new Intent("com.samsung.android.rampart.action.MAIN_SETTING_ACTIVITY"));
            return;
        } catch (Exception ignored) {
        }
        try {
            startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
            toast("Tap “Auto Blocker”");
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    /** Tap on the big mic circle: switch to the other state. */
    private void onCircleTapped() {
        if (busy) return;
        if (!MicJob.isReady(this)) {
            toast("First finish the one-time setup below.");
            ((android.widget.ScrollView) findViewById(R.id.root)).smoothScrollTo(0, controlTitle.getTop() + 400);
            return;
        }
        change(currentlyOn ? MicJob.CMD_OFF : MicJob.CMD_ON);
    }

    private boolean currentlyOn;

    private void updateBlockerHint() {
        Boolean blocker = MicJob.autoBlockerOn(this);
        TextView hint = findViewById(R.id.blockerHint);
        if (Boolean.TRUE.equals(blocker)) {
            hint.setText("Auto Blocker is ON. Turn it off to switch the phone mic, then back on afterwards.");
            blockerButton.setText("Turn Auto Blocker off");
        } else if (Boolean.FALSE.equals(blocker)) {
            hint.setText("Auto Blocker is off. Tap a button (or the mic circle) to switch. "
                    + "Debugging is switched on and off automatically. Needs Wi-Fi.");
            blockerButton.setText("Turn Auto Blocker back on");
        } else {
            hint.setText("Make sure Auto Blocker is off and you’re on Wi-Fi, then tap a button.");
            blockerButton.setText("Open Auto Blocker settings");
        }
    }

    // ---------- Switching ----------

    private void change(String command) {
        busy = true;
        onButton.setEnabled(false);
        offButton.setEnabled(false);
        progressText.setText("");
        showStatus(Status.CHECKING, "Working…", "", "");
        MicJob.run(this, command, new MicJob.Listener() {
            @Override
            public void onProgress(String message) {
                progressText.setText(message);
                statusText.setText(message);
            }

            @Override
            public void onDone(MicJob.Outcome outcome, String detail) {
                busy = false;
                refreshControls();
                switch (outcome) {
                    case ON:
                    case OFF:
                        showSetting(outcome == MicJob.Outcome.ON, "Read from Android’s audio settings");
                        progressText.setText("Done ✓ Debugging is switched off again.\n"
                                + "You can now turn Auto Blocker back on.");
                        break;
                    case AUTO_BLOCKER_ON:
                        showStatus(Status.UNKNOWN, "Auto Blocker is ON",
                                "It blocks debugging. Turn it off, come back and tap again.", "");
                        openAutoBlocker();
                        break;
                    case NO_WIFI:
                        showStatus(Status.UNKNOWN, "Wi-Fi needed", "Connect to Wi-Fi and try again.", "");
                        break;
                    case NEEDS_PAIRING:
                        showStatus(Status.UNKNOWN, "Pairing needed", "Please redo the one-time pairing.", "");
                        refreshControls();
                        break;
                    case CANNOT_CONNECT:
                        showStatus(Status.UNKNOWN, "Couldn’t start Wireless debugging",
                                "Check that Auto Blocker is OFF and you’re on Wi-Fi. If Android asks "
                                        + "“Allow wireless debugging on this network?”, tick Always allow.", "");
                        blockerButton.setText("Open Auto Blocker settings");
                        break;
                    default:
                        showStatus(Status.UNKNOWN, "Something went wrong", detail, "");
                }
                PhoneMicTile.requestUpdate(MainActivity.this);
            }
        });
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
