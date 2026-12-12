package com.ngcasper.phonemic;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.media.AudioDeviceInfo;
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
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.tabs.TabLayout;

public class MainActivity extends AppCompatActivity {

    private static final int MIC_PERMISSION_CODE = 43;
    private static final int NOTIFY_PERMISSION_CODE = 44;

    private static final int TAB_STATUS = 0;
    private static final int TAB_SETUP = 1;
    private static final int TAB_SECURITY = 2;

    private enum Mic { PHONE, HEADSET, UNKNOWN, CHECKING }

    private TabLayout tabs;
    private View[] pages;

    // Status tab
    private TextView soundText;
    private FrameLayout micCircle;
    private ImageView micIcon;
    private TextView micText;
    private TextView statusTitle;
    private TextView statusText;
    private TextView statusSource;
    private TextView progressText;
    private MaterialButtonToggleGroup micToggle;
    private MaterialButton checkButton;
    private View noticeCard;
    private TextView noticeTitle;
    private TextView noticeText;
    private MaterialButton noticeButton;

    // Set up tab
    private TextView setupIntro;
    private LinearLayout setupSteps;
    private View pairGuide;

    // Security tab
    private LinearLayout securityRows;

    private Mic current = Mic.UNKNOWN;
    private boolean autoChecked;
    private boolean busy;
    private boolean notifyAsked;
    private boolean updatingToggle;
    /** Set after a successful switch: remind the user to turn Auto Blocker back on. */
    private boolean justSwitched;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tabs = findViewById(R.id.tabs);
        pages = new View[]{findViewById(R.id.pageStatus), findViewById(R.id.pageSetup),
                findViewById(R.id.pageSecurity)};

        soundText = findViewById(R.id.soundText);
        micCircle = findViewById(R.id.micCircle);
        micIcon = findViewById(R.id.micIcon);
        micText = findViewById(R.id.micText);
        statusTitle = findViewById(R.id.statusTitle);
        statusText = findViewById(R.id.statusText);
        statusSource = findViewById(R.id.statusSource);
        progressText = findViewById(R.id.progressText);
        micToggle = findViewById(R.id.micToggle);
        checkButton = findViewById(R.id.checkButton);
        noticeCard = findViewById(R.id.noticeCard);
        noticeTitle = findViewById(R.id.noticeTitle);
        noticeText = findViewById(R.id.noticeText);
        noticeButton = findViewById(R.id.noticeButton);
        setupIntro = findViewById(R.id.setupIntro);
        setupSteps = findViewById(R.id.setupSteps);
        pairGuide = findViewById(R.id.pairGuide);
        securityRows = findViewById(R.id.securityRows);

        tabs.addTab(tabs.newTab().setText("Status").setIcon(R.drawable.ic_mic));
        tabs.addTab(tabs.newTab().setText("Set up").setIcon(R.drawable.ic_setup));
        tabs.addTab(tabs.newTab().setText("Security").setIcon(R.drawable.ic_shield));
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                showPage(tab.getPosition());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
                showPage(tab.getPosition());
            }
        });

        checkButton.setOnClickListener(v -> liveCheck());
        micCircle.setOnClickListener(v -> {
            if (current == Mic.PHONE) requestChange(false);
            else if (current == Mic.HEADSET) requestChange(true);
            else liveCheck();
        });
        micToggle.addOnButtonCheckedListener((group, id, checked) -> {
            if (updatingToggle || !checked) return;
            requestChange(id == R.id.usePhoneMic);
        });

        findViewById(R.id.debugOffButton).setOnClickListener(v -> switchAllDebuggingOff());
        findViewById(R.id.redoSetupButton).setOnClickListener(v -> {
            MicJob.setPaired(this, false);
            refreshAll();
            selectTab(TAB_SETUP);
        });

        showMic(Mic.UNKNOWN, "Not checked yet", "Tap “Check again” to see which mic calls use.", "");
        showPage(TAB_STATUS);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshAll();
        if (!autoChecked) {
            autoChecked = true;
            liveCheck();
        }
    }

    private void refreshAll() {
        refreshNotice();
        buildSetupSteps();
        buildSecurityRows();
    }

    private void selectTab(int index) {
        TabLayout.Tab t = tabs.getTabAt(index);
        if (t != null) t.select();
    }

    private void showPage(int index) {
        for (int i = 0; i < pages.length; i++) pages[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
        refreshAll();
    }

    // =====================================================================================
    // Status tab
    // =====================================================================================

    private void liveCheck() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            showMic(Mic.UNKNOWN, "Mic permission needed",
                    "The check makes a short test recording in “call mode” to see which mic Android picks. "
                            + "Nothing is saved or sent.", "");
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERMISSION_CODE);
            return;
        }
        AudioManager am = getSystemService(AudioManager.class);
        AudioDeviceInfo headset = LiveCheck.findHeadset(am);
        if (headset == null) {
            soundText.setText("Bluetooth headphones");
            showMic(Mic.UNKNOWN, "Connect your headphones",
                    "The check needs Bluetooth headphones connected. Then tap “Check again”.", "");
            return;
        }
        CharSequence name = headset.getProductName();
        soundText.setText(name == null || name.length() == 0 ? "Bluetooth headphones" : name);
        showMic(Mic.CHECKING, "Checking…", "Testing a call-style connection (1–3 s).", "");
        checkButton.setEnabled(false);
        LiveCheck.run(this, (result, detail) -> {
            checkButton.setEnabled(true);
            switch (result) {
                case PHONE_MIC:
                    showSetting(true, "Live test with your headphones");
                    break;
                case HEADSET_MIC:
                    showSetting(false, "Live test with your headphones");
                    break;
                case NO_HEADSET:
                    showMic(Mic.UNKNOWN, "Connect your headphones",
                            "The check needs Bluetooth headphones connected.", "");
                    break;
                default:
                    showMic(Mic.UNKNOWN, "Couldn’t tell", "Android didn’t say which mic it would use.", detail);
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
        if (phoneMic) {
            showMic(Mic.PHONE, "Phone mic is ON",
                    "You hear the call in your Bluetooth headphones. People hear you through the phone’s mic.",
                    source);
        } else {
            showMic(Mic.HEADSET, "Phone mic is OFF",
                    "Calls use your headphones’ own mic over Bluetooth (normal Android behaviour).", source);
        }
    }

    private void showMic(Mic m, String title, String text, String source) {
        if (m != Mic.CHECKING) current = m;
        int color;
        int icon;
        String label;
        switch (m) {
            case PHONE:
                color = R.color.ng_green;
                icon = R.drawable.ic_phone_mic;
                label = "Phone mic";
                break;
            case HEADSET:
                color = R.color.ng_blue;
                icon = R.drawable.ic_headset_bt;
                label = "Headphones mic\n(Bluetooth)";
                break;
            case CHECKING:
                color = R.color.ng_grey;
                icon = R.drawable.ic_refresh;
                label = "…";
                break;
            default:
                color = R.color.ng_amber;
                icon = R.drawable.ic_info;
                label = "Unknown";
        }
        micCircle.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, color)));
        micIcon.setImageResource(icon);
        micText.setText(label);
        statusTitle.setText(title);
        statusText.setText(text);
        statusSource.setText(source);
        statusSource.setVisibility(source.isEmpty() ? View.GONE : View.VISIBLE);
        findViewById(R.id.soundCircle).setBackgroundTintList(
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.ng_blue)));
        if (m != Mic.CHECKING) syncToggle();
    }

    /** Shows the current state on the two toggle buttons, without starting a change. */
    private void syncToggle() {
        updatingToggle = true;
        if (current == Mic.PHONE) micToggle.check(R.id.usePhoneMic);
        else if (current == Mic.HEADSET) micToggle.check(R.id.useHeadsetMic);
        else micToggle.clearChecked();
        updatingToggle = false;
    }

    /** The user wants the phone mic on (true) or off (false). */
    private void requestChange(boolean phoneMic) {
        if (busy) {
            syncToggle();
            return;
        }
        if ((phoneMic && current == Mic.PHONE) || (!phoneMic && current == Mic.HEADSET)) {
            syncToggle();
            return;
        }
        if (!MicJob.isReady(this)) {
            syncToggle();
            toast("First do the one-time setup.");
            selectTab(TAB_SETUP);
            return;
        }
        if (Boolean.TRUE.equals(MicJob.autoBlockerOn(this))) {
            syncToggle();
            showNotice("Auto Blocker is ON",
                    "It blocks the switching. Turn it off, come back and tap again. "
                            + "You can turn it back on right after.",
                    "Turn Auto Blocker off", this::openAutoBlocker);
            return;
        }
        change(phoneMic ? MicJob.CMD_ON : MicJob.CMD_OFF);
    }

    private void refreshNotice() {
        if (busy) return;
        if (!MicJob.isReady(this)) {
            showNotice("One-time setup needed",
                    "To switch the mic, the app needs a one-time setup (about 2 minutes).",
                    "Open Set up", () -> selectTab(TAB_SETUP));
        } else if (Boolean.TRUE.equals(MicJob.autoBlockerOn(this))) {
            showNotice("Auto Blocker is ON",
                    "That’s good for safety, but it blocks switching. To switch: turn it off, switch, "
                            + "then turn it back on (Security tab).",
                    "Turn Auto Blocker off", this::openAutoBlocker);
        } else if (!MicJob.onWifi(this)) {
            showNotice("Wi-Fi needed to switch",
                    "Switching uses Wireless debugging, which only works on Wi-Fi (any network).",
                    "Wi-Fi settings", () -> startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)));
        } else if (justSwitched) {
            showNotice("Done ✓",
                    "Debugging was switched off again. Turn Auto Blocker back on for full protection.",
                    "Turn Auto Blocker on", this::openAutoBlocker);
        } else {
            noticeCard.setVisibility(View.GONE);
        }
    }

    private void showNotice(String title, String text, String button, Runnable action) {
        noticeCard.setVisibility(View.VISIBLE);
        noticeTitle.setText(title);
        noticeText.setText(text);
        noticeButton.setText(button);
        noticeButton.setOnClickListener(v -> action.run());
    }

    private void change(String command) {
        busy = true;
        micToggle.setEnabled(false);
        Mic before = current;
        noticeCard.setVisibility(View.GONE);
        showMic(Mic.CHECKING, "Working…", "This takes a few seconds.", "");
        MicJob.run(this, command, new MicJob.Listener() {
            @Override
            public void onProgress(String message) {
                progressText.setText(message);
            }

            @Override
            public void onDone(MicJob.Outcome outcome, String detail) {
                busy = false;
                micToggle.setEnabled(true);
                progressText.setText("");
                current = before;
                switch (outcome) {
                    case ON:
                    case OFF:
                        justSwitched = true;
                        showSetting(outcome == MicJob.Outcome.ON, "Read from Android’s audio settings");
                        refreshAll();
                        break;
                    case AUTO_BLOCKER_ON:
                        restore();
                        showNotice("Auto Blocker is ON", "It blocks debugging. Turn it off, come back and tap again.",
                                "Turn Auto Blocker off", MainActivity.this::openAutoBlocker);
                        break;
                    case NO_WIFI:
                        restore();
                        showNotice("Wi-Fi needed", "Connect to any Wi-Fi network and try again.",
                                "Wi-Fi settings", () -> startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)));
                        break;
                    case NEEDS_PAIRING:
                        restore();
                        refreshAll();
                        showNotice("Pairing needed", "Android forgot the pairing. Please pair again.",
                                "Open Set up", () -> selectTab(TAB_SETUP));
                        break;
                    case CANNOT_CONNECT:
                        restore();
                        showNotice("Couldn’t start Wireless debugging",
                                "Check that Auto Blocker is OFF and you’re on Wi-Fi. If Android asks "
                                        + "“Allow wireless debugging on this network?”, tick “Always allow” and tap Allow.",
                                "Open Auto Blocker", MainActivity.this::openAutoBlocker);
                        break;
                    default:
                        restore();
                        showNotice("Something went wrong", detail, "Try again", () -> refreshAll());
                }
                PhoneMicTile.requestUpdate(MainActivity.this);
            }

            private void restore() {
                if (current == Mic.PHONE || current == Mic.HEADSET) {
                    showSetting(current == Mic.PHONE, "");
                } else {
                    showMic(Mic.UNKNOWN, "Not changed", "", "");
                }
            }
        });
    }

    // =====================================================================================
    // Set up tab
    // =====================================================================================

    private void buildSetupSteps() {
        setupSteps.removeAllViews();
        boolean ready = MicJob.isReady(this);
        boolean canToggle = MicJob.canToggleDebugging(this);
        boolean paired = MicJob.isPaired(this);

        if (ready) {
            setupIntro.setText("All set ✓  Go to the Status tab to switch the mic.");
            pairGuide.setVisibility(View.GONE);
            addRow(setupSteps, true, "Paired with Wireless debugging", "Done. Needed only once.", null, null);
            addRow(setupSteps, true, "Developer options and Wireless debugging",
                    "Handled automatically: the app turns them on for a few seconds while switching, "
                            + "then off again. You don’t need to touch them.", null, null);
            boolean wifiNow = MicJob.onWifi(this);
            addRow(setupSteps, wifiNow, "When you switch: be on Wi-Fi",
                    wifiNow ? "Connected now." : "Not on Wi-Fi now. Any Wi-Fi network works.",
                    wifiNow ? null : "Open", () -> startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)));
            addRow(setupSteps, false, "When you switch: Auto Blocker off",
                    "Android doesn’t let apps see it, so check it yourself.", "Open", this::openAutoBlocker);
            return;
        } else {
            setupIntro.setText("Needed once. Do the steps from top to bottom. "
                    + "Afterwards the app switches debugging on and off by itself.");
        }
        pairGuide.setVisibility(paired ? View.GONE : View.VISIBLE);

        boolean wifi = MicJob.onWifi(this);
        addRow(setupSteps, wifi, "1. Connect to Wi-Fi",
                wifi ? "Connected." : "Any Wi-Fi network. Wireless debugging doesn’t work on mobile data.",
                wifi ? null : "Open", () -> startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)));

        Boolean blocker = MicJob.autoBlockerOn(this);
        addRow(setupSteps, Boolean.FALSE.equals(blocker), "2. Turn Auto Blocker OFF",
                blocker == null ? "Open it and make sure it’s off (this phone doesn’t let apps read it)."
                        : blocker ? "It’s ON and blocks debugging. Turn it off. You can turn it back on later."
                        : "Off.",
                Boolean.FALSE.equals(blocker) ? null : "Open", this::openAutoBlocker);

        boolean dev = MicJob.developerOptionsOn(this);
        if (dev) {
            addRow(setupSteps, true, "3. Developer options ON", "On.", null, null);
        } else if (canToggle) {
            addRow(setupSteps, false, "3. Developer options ON", "The app can turn them on for you.",
                    "Turn on", () -> {
                        MicJob.enableDeveloperOptions(this);
                        refreshAll();
                    });
        } else {
            addRow(setupSteps, false, "3. Developer options ON",
                    "Opens “Software information”. Tap “Build number” 7 times, enter your PIN, then come back.",
                    "Open", this::openSoftwareInfo);
        }

        Boolean wd = MicJob.wirelessDebuggingOn(this);
        if (!dev) {
            addRow(setupSteps, false, "4. Wireless debugging ON", "Do step 3 first.", null, null);
        } else if (Boolean.TRUE.equals(wd)) {
            addRow(setupSteps, true, "4. Wireless debugging ON", "On.", null, null);
        } else if (canToggle) {
            addRow(setupSteps, false, "4. Wireless debugging ON", "The app can turn it on for you.",
                    "Turn on", () -> {
                        MicJob.enableWirelessDebugging(this);
                        refreshAll();
                    });
        } else {
            addRow(setupSteps, false, "4. Wireless debugging ON",
                    "Opens Developer options at “Wireless debugging”. Turn the switch ON, tick "
                            + "“Always allow on this network” and tap Allow.",
                    "Open", this::openWirelessDebugging);
        }

        if (paired) {
            addRow(setupSteps, true, "5. Pair Phone Mic with Wireless debugging", "Done.", null, null);
        } else {
            addRow(setupSteps, false, "5. Pair Phone Mic with Wireless debugging",
                    "Tap Start, then follow “How pairing works” below.", "Start", this::startPairing);
        }

        if (paired) {
            addRow(setupSteps, canToggle, "6. Let the app switch debugging by itself",
                    canToggle ? "Done." : "Tap Finish (needs Wi-Fi and Auto Blocker off).",
                    canToggle ? null : "Finish", () -> {
                        selectTab(TAB_STATUS);
                        change(MicJob.CMD_STATUS);
                    });
        }
    }

    private void startPairing() {
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !notifyAsked) {
            notifyAsked = true;
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFY_PERMISSION_CODE);
            return;
        }
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            toast("Notifications are needed to type the pairing code. Allow them in the app’s settings.");
            return;
        }
        if (!MicJob.developerOptionsOn(this)) {
            toast("Do step 3 first: Developer options.");
            return;
        }
        startForegroundService(new Intent(this, PairingService.class).setAction(PairingService.ACTION_START));
        openWirelessDebugging();
        toast("Tap the words “Wireless debugging” → “Pair device with pairing code”. "
                + "Then type the code into the Phone Mic notification.");
    }

    /** Opens Developer options scrolled to (and highlighting) the Wireless debugging row. */
    private void openWirelessDebugging() {
        startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                .putExtra(":settings:fragment_args_key", "toggle_adb_wireless"));
    }

    /** Samsung: About phone → Software information (where "Build number" is). */
    private void openSoftwareInfo() {
        try {
            startActivity(new Intent().setClassName("com.android.settings",
                    "com.android.settings.Settings$SoftwareInfoSettingsActivity"));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS));
            toast("Tap “Software information”, then “Build number” 7 times.");
            return;
        }
        toast("Tap “Build number” 7 times, then enter your PIN.");
    }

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

    // =====================================================================================
    // Security tab
    // =====================================================================================

    private void buildSecurityRows() {
        securityRows.removeAllViews();
        boolean dev = MicJob.developerOptionsOn(this);
        boolean usb = dev && MicJob.usbDebuggingOn(this);
        Boolean wd = dev ? MicJob.wirelessDebuggingOn(this) : Boolean.FALSE;
        Boolean blocker = MicJob.autoBlockerOn(this);

        addRow(securityRows, !dev, "Developer options", dev ? "On" : "Off ✓", null, null);
        addRow(securityRows, !usb, "USB debugging", usb ? "On" : "Off ✓", null, null);
        addRow(securityRows, Boolean.FALSE.equals(wd), "Wireless debugging",
                wd == null ? "Unknown" : wd ? "On" : "Off ✓", null, null);
        addRow(securityRows, Boolean.TRUE.equals(blocker), "Auto Blocker",
                blocker == null ? "Can’t be read by apps. Tap Open to check." : blocker ? "On ✓" : "Off",
                Boolean.TRUE.equals(blocker) ? null : "Open", this::openAutoBlocker);
    }

    private void switchAllDebuggingOff() {
        if (MicJob.switchAllDebuggingOff(this)) {
            toast("Debugging switched off ✓");
            refreshAll();
        } else {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
            toast("Turn off the “Developer options” switch at the top.");
        }
    }

    // =====================================================================================
    // Helpers
    // =====================================================================================

    private void addRow(LinearLayout parent, boolean ok, String title, String text, String buttonText,
                        Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));

        ImageView icon = new ImageView(this);
        icon.setImageResource(ok ? R.drawable.ic_check_circle : R.drawable.ic_circle_outline);
        icon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(this,
                ok ? R.color.ng_green : R.color.ng_amber)));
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
        parent.addView(row);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
