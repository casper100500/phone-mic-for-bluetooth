package com.ngcasper.phonemic;

import android.annotation.SuppressLint;
import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;

/**
 * Finds out which mic Android uses for calls while the buds are connected, without Shizuku.
 * It briefly sets up a call-style audio link to the buds (like WhatsApp does), starts a
 * call-type recording, and reads which microphone Android routed it to. Then it undoes everything.
 * Needs RECORD_AUDIO permission. Takes 1–3 seconds.
 */
public final class LiveCheck {

    public enum Result { PHONE_MIC, BUDS_MIC, NO_BUDS, NO_PERMISSION, UNKNOWN }

    public interface Callback {
        void onResult(Result result, String detail);
    }

    private LiveCheck() {
    }

    public static AudioDeviceInfo findBuds(AudioManager am) {
        for (AudioDeviceInfo d : am.getAvailableCommunicationDevices()) {
            int t = d.getType();
            if (t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || t == AudioDeviceInfo.TYPE_BLE_HEADSET) return d;
        }
        return null;
    }

    public static void run(Context context, Callback cb) {
        Context app = context.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            Result r;
            String detail = "";
            try {
                Object[] out = check(app);
                r = (Result) out[0];
                detail = (String) out[1];
            } catch (SecurityException e) {
                r = Result.NO_PERMISSION;
            } catch (Throwable t) {
                r = Result.UNKNOWN;
                detail = t.toString();
            }
            Result fr = r;
            String fd = detail;
            main.post(() -> cb.onResult(fr, fd));
        }, "live-check").start();
    }

    @SuppressLint("MissingPermission")
    private static Object[] check(Context ctx) throws InterruptedException {
        AudioManager am = ctx.getSystemService(AudioManager.class);
        AudioDeviceInfo buds = findBuds(am);
        if (buds == null) return new Object[]{Result.NO_BUDS, ""};

        int oldMode = am.getMode();
        AudioRecord rec = null;
        try {
            am.setMode(AudioManager.MODE_IN_COMMUNICATION);
            am.setCommunicationDevice(buds);
            // Wait for the call-style link to the buds to come up.
            for (int i = 0; i < 30; i++) {
                AudioDeviceInfo cur = am.getCommunicationDevice();
                if (cur != null && cur.getId() == buds.getId()) break;
                Thread.sleep(100);
            }

            int rate = 16000;
            int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            rec = new AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(rate)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .build())
                    .setBufferSizeInBytes(Math.max(min, 4096))
                    .build();
            rec.startRecording();

            byte[] buf = new byte[2048];
            AudioDeviceInfo routed = null;
            for (int i = 0; i < 20 && routed == null; i++) {
                rec.read(buf, 0, buf.length); // keep the recording flowing so routing settles
                routed = rec.getRoutedDevice();
                if (routed == null) Thread.sleep(50);
            }
            if (routed == null) return new Object[]{Result.UNKNOWN, "Android did not report a mic"};

            int t = routed.getType();
            String name = String.valueOf(routed.getProductName());
            if (t == AudioDeviceInfo.TYPE_BUILTIN_MIC) return new Object[]{Result.PHONE_MIC, name};
            if (t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || t == AudioDeviceInfo.TYPE_BLE_HEADSET) {
                return new Object[]{Result.BUDS_MIC, name};
            }
            return new Object[]{Result.UNKNOWN, "Mic type " + t + " (" + name + ")"};
        } finally {
            if (rec != null) {
                try { rec.stop(); } catch (Throwable ignored) { }
                rec.release();
            }
            am.clearCommunicationDevice();
            am.setMode(oldMode);
        }
    }
}
