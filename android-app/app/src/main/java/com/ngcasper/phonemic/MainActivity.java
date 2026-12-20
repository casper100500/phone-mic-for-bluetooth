package com.ngcasper.phonemic;

import android.Manifest;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.database.ContentObserver;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.EditText;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;

public class MainActivity extends AppCompatActivity {

    private static final int MIC_PERMISSION_CODE = 43;
    private static final int NOTIFY_PERMISSION_CODE = 44;

    private static final int TAB_STATUS = 0;
    private static final int TAB_SETUP = 1;

    private enum Mic { PHONE, HEADSET, UNKNOWN, WORKING }

    private TabLayout tabs;
    private View[] pages;

    // Status tab
    private TextView soundText;
    private TextView statusTitle;
    private ImageView ilHeadsetMic;
    private ImageView ilMic;
    private ImageView ilPhoneGlow;
    private ImageView ilBtSign;
    private ValueAnimator pictureAnim;
    private ImageView ilMicGlow;
    private MaterialCardView optHeadset;
    private MaterialCardView optPhone;
    private View headsetCircle;
    private View phoneCircle;
    private View progressBar;
    private TextView statusText;
    private MaterialButton checkButton;
    private View noticeCard;
    private TextView noticeTitle;
    private TextView noticeText;
    private MaterialButton noticeButton;

    // Settings tab: set-up steps
    private TextView setupIntro;
    private LinearLayout setupSteps;
    private View pairGuide;

    // Settings tab: phone switches
    private LinearLayout securityRows;

    private Mic current = Mic.UNKNOWN;
    private boolean autoChecked;
    private boolean busy;
    private boolean notifyAsked;

    // In-app pairing code box
    private AlertDialog pairDialog;
    private TextView pairStatus;
    private EditText pairInput;

    // Live refresh: redraw the ticks as soon as a setting or Wi-Fi changes.
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable refreshSoon = this::refreshAll;
    private final ContentObserver settingsObserver = new ContentObserver(mainHandler) {
        @Override
        public void onChange(boolean selfChange) {
            scheduleRefresh();
        }
    };
    private final ConnectivityManager.NetworkCallback wifiCallback = new ConnectivityManager.NetworkCallback() {
        @Override
        public void onAvailable(Network network) {
            scheduleRefresh();
        }

        @Override
        public void onLost(Network network) {
            scheduleRefresh();
        }

        @Override
        public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
            scheduleRefresh();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tabs = findViewById(R.id.tabs);
        pages = new View[]{findViewById(R.id.pageStatus), findViewById(R.id.pageSetup),
                findViewById(R.id.pageAbout)};
        setupAbout();

        soundText = findViewById(R.id.soundText);
        statusTitle = findViewById(R.id.statusTitle);
        ilHeadsetMic = findViewById(R.id.ilHeadsetMic);
        ilMic = findViewById(R.id.ilMic);
        ilPhoneGlow = findViewById(R.id.ilPhoneGlow);
        ilBtSign = findViewById(R.id.ilBtSign);
        // The layers are drawn on a 680x600 canvas; each glow grows around its mic: (334,285) and (530,428).
        ilPhoneGlow.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            v.setPivotX((r - l) * 530f / 680f);
            v.setPivotY((b - t) * 428f / 600f);
        });
        ilMicGlow = findViewById(R.id.ilMicGlow);
        ilMicGlow.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            v.setPivotX((r - l) * 334f / 680f);
            v.setPivotY((b - t) * 285f / 600f);
        });
        optHeadset = findViewById(R.id.optHeadset);
        optPhone = findViewById(R.id.optPhone);
        headsetCircle = findViewById(R.id.headsetCircle);
        phoneCircle = findViewById(R.id.phoneCircle);
        progressBar = findViewById(R.id.progressBar);
        statusText = findViewById(R.id.statusText);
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
        tabs.addTab(tabs.newTab().setText("Settings").setIcon(R.drawable.ic_setup));
        tabs.addTab(tabs.newTab().setText("About").setIcon(R.drawable.ic_info));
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

        checkButton.setOnClickListener(v -> liveCheck(true));
        findViewById(R.id.appsButton).setOnClickListener(v -> showTestedApps());
        optHeadset.setOnClickListener(v -> requestChange(false));
        optPhone.setOnClickListener(v -> requestChange(true));

        findViewById(R.id.debugOffButton).setOnClickListener(v -> switchAllDebuggingOff());
        findViewById(R.id.debugOnButton).setOnClickListener(v -> switchDebuggingOnForUpdate());
        findViewById(R.id.setupRefreshButton).setOnClickListener(v -> {
            refreshAll();
            toast("Checked again ✓");
        });
        findViewById(R.id.redoSetupButton).setOnClickListener(v -> {
            MicJob.setPaired(this, false);
            refreshAll();
            selectTab(TAB_SETUP);
        });

        showMic(Mic.UNKNOWN, "");
        showPage(TAB_STATUS);
    }

    @Override
    protected void onStart() {
        super.onStart();
        PairingService.setListener(this::onPairingState);
        animatePicture(current);
        android.content.ContentResolver cr = getContentResolver();
        cr.registerContentObserver(Settings.Global.getUriFor(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED),
                false, settingsObserver);
        cr.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ADB_ENABLED), false, settingsObserver);
        cr.registerContentObserver(Settings.Global.getUriFor("adb_wifi_enabled"), false, settingsObserver);
        cr.registerContentObserver(Settings.Secure.getUriFor("rampart_main_switch_enabled"), false, settingsObserver);
        try {
            getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(wifiCallback, mainHandler);
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onStop() {
        PairingService.setListener(null);
        getContentResolver().unregisterContentObserver(settingsObserver);
        try {
            getSystemService(ConnectivityManager.class).unregisterNetworkCallback(wifiCallback);
        } catch (Exception ignored) {
        }
        mainHandler.removeCallbacks(refreshSoon);
        if (pictureAnim != null) pictureAnim.cancel();
        super.onStop();
    }

    /** The pull-down panel or a split-screen window doesn't pause the app, so also re-check on focus. */
    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) scheduleRefresh();
    }

    private void scheduleRefresh() {
        mainHandler.removeCallbacks(refreshSoon);
        mainHandler.postDelayed(refreshSoon, 300);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshAll();
        if (PairingService.isActive() && !MicJob.isPaired(this)) showPairDialog();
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

    private static final String GITHUB_URL = "https://github.com/casper100500/phone-mic-for-bluetooth";

    /** About tab: version of the installed build and the project's GitHub page. */
    private void setupAbout() {
        ((TextView) findViewById(R.id.aboutVersion)).setText(
                "Version " + BuildConfig.VERSION_NAME + " (build " + BuildConfig.VERSION_CODE + ")");
        ((TextView) findViewById(R.id.aboutBuilt)).setText("Built " + BuildConfig.BUILD_TIME);
        findViewById(R.id.aboutGithubButton).setOnClickListener(v -> openLink(GITHUB_URL));
        findViewById(R.id.aboutIssueButton).setOnClickListener(v -> openLink(GITHUB_URL + "/issues"));
    }

    private void openLink(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, "No browser found. Address: " + url, Toast.LENGTH_LONG).show();
        }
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

    private boolean micExplained;
    private AlertDialog micDialog;

    /** Apps the phone mic was tried in: {name, package, result}. */
    private static final String[][] TESTED_APPS = {
            {"Telegram", "org.telegram.messenger", "Works"},
            {"Viber", "com.viber.voip", "Works"},
            {"WhatsApp", "com.whatsapp", "Works"},
            {"Duolingo", "com.duolingo", "Works"},
            {"ChatGPT", "com.openai.chatgpt", "Works"},
            {"Claude", "com.anthropic.claude", "Try twice"},
            {"Gemini", "com.google.android.apps.bard", "Unreliable"},
    };

    /** Short list of tested apps, with each app's own icon when it is installed. */
    private androidx.appcompat.app.AlertDialog appsDialog;

    private void showTestedApps() {
        float dp = getResources().getDisplayMetrics().density;
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = (int) (24 * dp);
        box.setPadding(pad, (int) (12 * dp), pad, 0);
        for (String[] app : TESTED_APPS) {
            android.widget.LinearLayout row = new android.widget.LinearLayout(this);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setPadding(0, (int) (3 * dp), 0, (int) (3 * dp));
            android.widget.ImageView icon = new android.widget.ImageView(this);
            try {
                icon.setImageDrawable(getPackageManager().getApplicationIcon(app[1]));
            } catch (Exception notInstalled) {
                icon.setImageResource(R.drawable.ic_mic);
            }
            int size = (int) (30 * dp);
            row.addView(icon, new android.widget.LinearLayout.LayoutParams(size, size));
            TextView name = new TextView(this);
            name.setText(app[0]);
            name.setTextSize(17);
            name.setPadding((int) (14 * dp), 0, 0, 0);
            row.addView(name, new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
            boolean ok = "Works".equals(app[2]);
            TextView result = new TextView(this);
            result.setText(ok ? "✓ Works" : app[2]);
            result.setTextSize(15);
            result.setTextColor(ok ? 0xFF2EAD5F : 0xFFE39A2D);
            row.addView(result);
            box.addView(row);
        }
        TextView tip = new TextView(this);
        tip.setText("Doesn’t hear you? Close other voice apps and reopen that one. "
                + "Gemini may need 2–3 restarts.");
        tip.setTextSize(14);
        tip.setPadding(0, (int) (12 * dp), 0, (int) (8 * dp));
        box.addView(tip);
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(box);
        MaterialButton ok = new MaterialButton(this);
        ok.setText("OK");
        ok.setTextSize(16);
        android.widget.LinearLayout.LayoutParams okSize =
                new android.widget.LinearLayout.LayoutParams(-1, (int) (52 * dp));
        okSize.setMargins(0, (int) (6 * dp), 0, (int) (16 * dp));
        box.addView(ok, okSize);
        if (appsDialog != null && appsDialog.isShowing()) return;
        appsDialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Tested apps")
                .setView(scroll)
                .show();
        ok.setOnClickListener(v -> appsDialog.dismiss());
    }

    /**
     * Android's own dialog only says "record audio", which sounds alarming. Say first, in plain
     * words, what the microphone is opened for. Shown once by itself, and again whenever the
     * user taps "Check again".
     */
    private void explainMicPermission(boolean userAsked) {
        if (micDialog != null && micDialog.isShowing()) return;
        if (micExplained && !userAsked) return;
        micExplained = true;
        micDialog = new MaterialAlertDialogBuilder(this)
                .setIcon(R.drawable.ic_mic)
                .setTitle("Why Phone Mic asks for the microphone")
                .setMessage("To show which microphone your calls use, Phone Mic opens the microphone "
                        + "for 1–3 seconds and looks at which one Android picked.\n\n"
                        + "Nothing is recorded, saved or sent anywhere.\n\n"
                        + "Next, Android will ask you to allow it. If you say no, switching still "
                        + "works, but the Status picture can’t confirm the result.")
                .setPositiveButton("Continue", (d, w) -> requestPermissions(
                        new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERMISSION_CODE))
                .setNegativeButton("Not now", null)
                .show();
    }

    private void liveCheck() {
        liveCheck(false);
    }

    private void liveCheck(boolean userAsked) {
        if (busy) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            showMic(Mic.UNKNOWN, "Allow the microphone so the app can test which mic calls use. "
                    + "Nothing is saved or sent.");
            explainMicPermission(userAsked);
            return;
        }
        AudioManager am = getSystemService(AudioManager.class);
        AudioDeviceInfo headset = LiveCheck.findHeadset(am);
        if (headset == null) {
            showNoHeadset();
            return;
        }
        CharSequence name = headset.getProductName();
        soundText.setText("Sound: "
                + (name == null || name.length() == 0 ? "Bluetooth headphones" : name));
        showMic(Mic.WORKING, "Checking…");
        checkButton.setEnabled(false);
        LiveCheck.run(this, (result, detail) -> {
            checkButton.setEnabled(true);
            switch (result) {
                case PHONE_MIC:
                    showMic(Mic.PHONE, "Checked with a live test ✓");
                    break;
                case HEADSET_MIC:
                    showMic(Mic.HEADSET, "Checked with a live test ✓");
                    break;
                case NO_HEADSET:
                    showNoHeadset();
                    break;
                default:
                    showMic(Mic.UNKNOWN, "Couldn’t tell which mic Android would use.");
            }
        });
    }

    /** No headphones connected: show what the app last set, if it knows. */
    private void showNoHeadset() {
        soundText.setText("Bluetooth headphones are not connected");
        String last = MicJob.lastState(this);
        if (last.equals("on")) showMic(Mic.PHONE, "Connect your headphones to test it live.");
        else if (last.equals("off")) showMic(Mic.HEADSET, "Connect your headphones to test it live.");
        else showMic(Mic.UNKNOWN, "Connect your Bluetooth headphones, then tap “Check again”.");
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (requestCode == MIC_PERMISSION_CODE && granted) liveCheck();
        if (requestCode == NOTIFY_PERMISSION_CODE) startPairing();
    }

    /** Highlights the card of the mic in use and shows one short line under the cards. */
    private void showMic(Mic m, String text) {
        boolean working = m == Mic.WORKING;
        if (!working) current = m;
        styleOption(optHeadset, headsetCircle, m == Mic.HEADSET, R.color.ng_blue);
        styleOption(optPhone, phoneCircle, m == Mic.PHONE, R.color.ng_green);

        // The picture: headphones and boom mic are blue in both modes (the sound always plays there). In Phone
        // mode the boom mic is crossed out in red. A green glow pulses on the mic that is in use.
        boolean known = m == Mic.HEADSET || m == Mic.PHONE;
        ilHeadsetMic.setVisibility(known ? View.VISIBLE : View.INVISIBLE);
        ilMic.setVisibility(known ? View.VISIBLE : View.INVISIBLE);
        findViewById(R.id.ilMicOff).setVisibility(known ? View.INVISIBLE : View.VISIBLE);
        findViewById(R.id.ilMicCross).setVisibility(m == Mic.PHONE ? View.VISIBLE : View.INVISIBLE);
        findViewById(R.id.appsButton).setVisibility(m == Mic.PHONE ? View.VISIBLE : View.GONE);
        animatePicture(m);

        switch (m) {
            case PHONE:
                statusTitle.setText("Phone mic in use");
                break;
            case HEADSET:
                statusTitle.setText("Headphones mic in use");
                break;
            case WORKING:
                statusTitle.setText("One moment…");
                break;
            default:
                statusTitle.setText("Mic not checked yet");
        }
        optHeadset.setEnabled(!working);
        optPhone.setEnabled(!working);
        optHeadset.setAlpha(working ? 0.6f : 1f);
        optPhone.setAlpha(working ? 0.6f : 1f);
        progressBar.setVisibility(working ? View.VISIBLE : View.GONE);
        statusText.setText(text);
        statusText.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /**
     * The Bluetooth sign on the ear cup is shown steadily in both modes (sound arrives there). Only the mic
     * in use flashes: a green glow pulses on the boom mic in Headphones mode, or on the bottom of the phone
     * in Phone mode.
     */
    private void animatePicture(Mic m) {
        boolean headset = m == Mic.HEADSET, phone = m == Mic.PHONE;
        ilBtSign.setVisibility(headset || phone ? View.VISIBLE : View.INVISIBLE);
        ilMicGlow.setVisibility(headset ? View.VISIBLE : View.INVISIBLE);
        ilPhoneGlow.setVisibility(phone ? View.VISIBLE : View.INVISIBLE);
        if (!headset && !phone) {
            if (pictureAnim != null) pictureAnim.cancel();
            return;
        }
        if (pictureAnim == null) {
            pictureAnim = ValueAnimator.ofFloat(0f, 1f);
            pictureAnim.setDuration(1400);
            pictureAnim.setInterpolator(new android.view.animation.LinearInterpolator());
            pictureAnim.setRepeatCount(ValueAnimator.INFINITE);
            pictureAnim.addUpdateListener(a -> {
                float f = (float) a.getAnimatedValue();
                // Lights up quickly, then fades until the next beat.
                float beat = f < 0.15f ? f / 0.15f : 1f - (f - 0.15f) / 0.85f;
                float scale = 0.6f + 1.0f * f;
                for (View glow : new View[]{ilMicGlow, ilPhoneGlow}) {
                    glow.setScaleX(scale);
                    glow.setScaleY(scale);
                    glow.setAlpha(beat);
                }
            });
        }
        if (!pictureAnim.isStarted()) pictureAnim.start();
    }

    private void styleOption(MaterialCardView card, View circle, boolean selected, int colorRes) {
        int color = ContextCompat.getColor(this, colorRes);
        int grey = ContextCompat.getColor(this, R.color.ng_grey);
        card.setStrokeWidth(dp(selected ? 3 : 1));
        card.setStrokeColor(selected ? color : grey);
        card.setCardBackgroundColor(selected ? ColorUtils.setAlphaComponent(color, 48) : Color.TRANSPARENT);
        circle.setBackgroundTintList(ColorStateList.valueOf(selected ? color : grey));
    }

    /** The user tapped a card: phone mic (true) or headphones mic (false). */
    private void requestChange(boolean phoneMic) {
        if (busy) return;
        if ((phoneMic && current == Mic.PHONE) || (!phoneMic && current == Mic.HEADSET)) return;
        if (!MicJob.isReady(this)) {
            toast("Finish the one-time set-up first. Tap “Open Settings” below.");
            return;
        }
        change(phoneMic ? MicJob.CMD_ON : MicJob.CMD_OFF);
    }

    /** The card under the two options appears only when the user has to do something. */
    private void refreshNotice() {
        if (busy) return;
        if (!MicJob.isReady(this)) {
            showNotice("Set-up not finished",
                    "Switching the mic needs a one-time set-up, about 2 minutes.",
                    "Open Settings", () -> selectTab(TAB_SETUP));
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
        Mic before = current;
        noticeCard.setVisibility(View.GONE);
        checkButton.setEnabled(false);
        showMic(Mic.WORKING, "Switching…");
        statusTitle.setText("Switching: can take up to 30 seconds");
        MicJob.run(this, command, new MicJob.Listener() {
            @Override
            public void onProgress(String message) {
                statusText.setText(message);
            }

            @Override
            public void onDone(MicJob.Outcome outcome, String detail) {
                busy = false;
                checkButton.setEnabled(true);
                switch (outcome) {
                    case ON:
                    case OFF:
                        showMic(outcome == MicJob.Outcome.ON ? Mic.PHONE : Mic.HEADSET, "Switched ✓");
                        refreshAll();
                        if (outcome == MicJob.Outcome.ON && !isFinishing()) showTestedApps();
                        break;
                    case AUTO_BLOCKER_ON:
                        showMic(before, "");
                        showNotice("Auto Blocker is ON", "It blocks switching. Turn it off, come back and tap again.",
                                "Open Auto Blocker", MainActivity.this::openAutoBlocker);
                        break;
                    case NO_WIFI:
                        showMic(before, "");
                        showNotice("Wi-Fi needed to switch",
                                "Connect to any Wi-Fi network and tap again. "
                                        + "The current setting keeps working without Wi-Fi.",
                                "Wi-Fi settings", () -> startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)));
                        break;
                    case NEEDS_PAIRING:
                        showMic(before, "");
                        refreshAll();
                        showNotice("Pairing needed", "Android forgot the pairing. Please pair again.",
                                "Open Settings", () -> selectTab(TAB_SETUP));
                        break;
                    case CANNOT_CONNECT:
                        showMic(before, "");
                        showNotice("Couldn’t switch",
                                "Check that Auto Blocker is off and you’re on Wi-Fi. If Android asks "
                                        + "“Allow wireless debugging on this network?”, tick “Always allow” and tap Allow.",
                                "Open Auto Blocker", MainActivity.this::openAutoBlocker);
                        break;
                    default:
                        showMic(before, "");
                        showNotice("Something went wrong", detail, "OK",
                                () -> noticeCard.setVisibility(View.GONE));
                }
                PhoneMicTile.requestUpdate(MainActivity.this);
            }
        });
    }

    // =====================================================================================
    // Settings tab: set-up steps
    // =====================================================================================

    private void buildSetupSteps() {
        setupSteps.removeAllViews();
        boolean ready = MicJob.isReady(this);
        boolean canToggle = MicJob.canToggleDebugging(this);
        boolean paired = MicJob.isPaired(this);

        // One list at a time: the steps until set-up is done, the phone switches afterwards.
        findViewById(R.id.setupStepsCard).setVisibility(ready ? View.GONE : View.VISIBLE);
        findViewById(R.id.switchesCard).setVisibility(ready ? View.VISIBLE : View.GONE);
        // Always shown, so the three buttons never move. Dimmed until the app may switch debugging
        // by itself; tapping it then says why.
        findViewById(R.id.debugOnButton).setAlpha(canToggle ? 1f : 0.45f);
        findViewById(R.id.redoSetupButton).setVisibility(paired ? View.VISIBLE : View.GONE);
        TextView title = findViewById(R.id.setupTitle);
        if (ready) {
            title.setText("On your phone right now");
            setupIntro.setText("Ready ✓  Use the Status tab to switch the mic.");
            pairGuide.setVisibility(View.GONE);
            return;
        }
        title.setText("One-time set-up");
        setupIntro.setText("Do the steps from top to bottom.");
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
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Why Phone Mic asks for notifications")
                    .setMessage("Phone Mic uses a notification while you type the pairing code, and to "
                            + "remind you when a phone restart has reset the microphone choice.\n\n"
                            + "It sends no other notifications. Next, Android will ask you to allow it.")
                    .setPositiveButton("Continue", (d, w) -> requestPermissions(
                            new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFY_PERMISSION_CODE))
                    .setNegativeButton("Not now", (d, w) -> notifyAsked = false)
                    .show();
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
        // Settings opens next to Phone Mic (split screen), so the code can be typed in our own box
        // while Android's pairing box stays open. Phones without split screen just open Settings.
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                    .putExtra(":settings:fragment_args_key", "toggle_adb_wireless")
                    .addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT | Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
        } catch (Exception e) {
            openWirelessDebugging();
        }
        showPairDialog();
        toast("In Settings tap “Wireless debugging” → “Pair device with pairing code”. "
                + "Then type the code into the Phone Mic box.");
    }

    // ---------- In-app pairing code box ----------

    private void showPairDialog() {
        if (pairDialog != null && pairDialog.isShowing()) {
            onPairingState(PairingService.state());
            return;
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(8), dp(24), 0);

        pairStatus = new TextView(this);
        pairStatus.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
        box.addView(pairStatus);

        pairInput = new EditText(this);
        pairInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        pairInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        pairInput.setHint("6-digit code");
        pairInput.setGravity(Gravity.CENTER);
        pairInput.setTextSize(28);
        pairInput.setLetterSpacing(0.3f);
        pairInput.setSingleLine(true);
        pairInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        pairInput.setOnEditorActionListener((v, id, ev) -> {
            submitPairCode();
            return true;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        box.addView(pairInput, lp);

        pairDialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Enter pairing code")
                .setView(box)
                .setCancelable(false)
                .setPositiveButton("Pair", null)
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Hide", null)
                .create();
        pairDialog.setOnShowListener(d -> {
            pairDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> submitPairCode());
            pairDialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v -> {
                startService(new Intent(this, PairingService.class).setAction(PairingService.ACTION_STOP));
                pairDialog.dismiss();
            });
            // "Hide": close the box but keep pairing running (the notification still works).
            pairDialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> pairDialog.dismiss());
            onPairingState(PairingService.state());
        });
        pairDialog.show();
    }

    private void submitPairCode() {
        String code = pairInput.getText().toString().trim();
        if (code.length() != 6) {
            pairStatus.setText("The code has 6 digits. It’s shown in Settings under “Wi‑Fi pairing code”.");
            return;
        }
        startService(new Intent(this, PairingService.class).setAction(PairingService.ACTION_CODE)
                .putExtra(PairingService.EXTRA_CODE, code));
        if (PairingService.state() != PairingService.State.READY) {
            pairStatus.setText("Code saved. It will be used as soon as Android’s pairing box is open.");
        }
    }

    private void onPairingState(PairingService.State s) {
        if (pairDialog == null || !pairDialog.isShowing()) {
            if (s == PairingService.State.DONE || s == PairingService.State.NEEDS_FINISH) refreshAll();
            return;
        }
        android.widget.Button pair = pairDialog.getButton(AlertDialog.BUTTON_POSITIVE);
        pair.setEnabled(s != PairingService.State.PAIRING);
        pairInput.setEnabled(s != PairingService.State.PAIRING);
        switch (s) {
            case SEARCHING:
                pairStatus.setText("In Settings, tap “Wireless debugging” → “Pair device with pairing code”. "
                        + "Keep that box open and type its 6-digit code here.");
                break;
            case READY:
                pairStatus.setText("Pairing box found ✓  Type the 6-digit “Wi‑Fi pairing code” shown in Settings.");
                pairInput.requestFocus();
                break;
            case PAIRING:
                pairStatus.setText("Pairing… please wait.");
                break;
            case FAILED:
                pairStatus.setText("Code not accepted. Check the code in Settings and try again.");
                pairInput.selectAll();
                break;
            case DONE:
            case NEEDS_FINISH:
                pairStatus.setText(s == PairingService.State.DONE ? "Setup complete ✓"
                        : "Paired ✓  One more step: tap “Finish” in step 6.");
                pairInput.setEnabled(false);
                pair.setEnabled(false);
                mainHandler.postDelayed(() -> {
                    if (pairDialog != null) pairDialog.dismiss();
                    refreshAll();
                }, 1500);
                break;
            case STOPPED:
                pairDialog.dismiss();
                refreshAll();
                break;
        }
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
    // Settings tab: phone switches
    // =====================================================================================

    /** What is ON and OFF on the phone right now. Plain labels: no ticks, no "good/bad" colours. */
    private void buildSecurityRows() {
        securityRows.removeAllViews();
        boolean ready = MicJob.isReady(this);
        boolean wifi = MicJob.onWifi(this);
        boolean dev = MicJob.developerOptionsOn(this);
        boolean usb = dev && MicJob.usbDebuggingOn(this);
        Boolean wd = dev ? MicJob.wirelessDebuggingOn(this) : Boolean.FALSE;
        Boolean blocker = MicJob.autoBlockerOn(this);
        String auto = ready ? "The app turns it on by itself while switching, then off again."
                : "Needed for set-up.";

        addSwitchRow("Wi-Fi", wifi ? "ON" : "OFF", wifi,
                "Needed only at the moment you switch the mic.",
                wifi ? null : "Open", () -> startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)));
        addSwitchRow("Auto Blocker", blocker == null ? "?" : blocker ? "ON" : "OFF", Boolean.TRUE.equals(blocker),
                blocker == null ? "This phone doesn’t let apps read it. Tap Open to check. It must be OFF to switch."
                        : blocker ? "It blocks switching. Turn it OFF before you switch the mic."
                        : "Switching can work. You can turn it back ON when you’re done.",
                "Open", this::openAutoBlocker);
        addSwitchRow("Developer options", dev ? "ON" : "OFF", dev, auto, null, null);
        addSwitchRow("Wireless debugging", wd == null ? "?" : wd ? "ON" : "OFF", Boolean.TRUE.equals(wd),
                auto, null, null);
        addSwitchRow("USB debugging", usb ? "ON" : "OFF", usb, "Not needed by Phone Mic.", null, null);
        boolean paired = MicJob.isPaired(this);
        addSwitchRow("Phone Mic pairing", paired ? "DONE" : "NOT YET", paired,
                paired ? "Paired with Wireless debugging. Needed only once." : "Do the set-up steps above.",
                null, null);
    }

    /** One row: a label pill ("ON" filled, "OFF" outlined), the name, a short note, and maybe a button. */
    private void addSwitchRow(String title, String label, boolean on, String note, String buttonText,
                              Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));

        int blue = ContextCompat.getColor(this, R.color.ng_blue);
        int grey = ContextCompat.getColor(this, R.color.ng_grey);
        TextView pill = new TextView(this);
        pill.setText(label);
        pill.setGravity(Gravity.CENTER);
        pill.setTextSize(12);
        pill.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        pill.setTextColor(on ? Color.WHITE : grey);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dp(12));
        if (on) bg.setColor(blue);
        else bg.setStroke(dp(2), grey);
        pill.setBackground(bg);
        pill.setPadding(dp(6), dp(4), dp(6), dp(4));
        pill.setMinWidth(dp(54));
        row.addView(pill);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, dp(8), 0);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall);
        TextView d = new TextView(this);
        d.setText(note);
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
        securityRows.addView(row);
    }

    /** Developer options + Wireless debugging on, so a new version can be installed from the PC over Wi-Fi. */
    private void switchDebuggingOnForUpdate() {
        if (!MicJob.canToggleDebugging(this)) {
            toast("Finish the set-up steps first. After that the app can turn debugging on by itself.");
            return;
        }
        if (!MicJob.onWifi(this)) {
            toast("Connect to Wi-Fi first.");
            return;
        }
        boolean ok = MicJob.enableWirelessDebugging(this);
        refreshAll();
        toast(ok ? "Wireless debugging is ON. It stays on until you switch the mic or tap “Switch all debugging off”."
                : "Couldn’t turn it on. Check that Auto Blocker is off.");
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
