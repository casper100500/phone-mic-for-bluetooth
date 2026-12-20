package com.ngcasper.phonemic;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs as the ADB shell user, started by the app over its own wireless-debugging connection:
 *   CLASSPATH=<this apk> app_process /system/bin com.ngcasper.phonemic.MicRouteMain set|clear|status
 * Prints "STATE:ON" or "STATE:OFF", or "ERROR:<reason>".
 * Same calls as the PC test tool (adb-test/MicRoute), proven on Galaxy S23 Ultra / Android 17.
 */
public final class MicRouteMain {

    private static final int[] PRESETS = {7, 1}; // VOICE_COMMUNICATION, MIC
    /**
     * Other recording modes that voice assistants and dictation use:
     * VOICE_RECOGNITION, UNPROCESSED, VOICE_PERFORMANCE, DEFAULT,
     * and CAMCORDER (sound of videos recorded in apps).
     * Best effort: a phone that refuses one of these still gets the main two.
     */
    private static final int[] EXTRA_PRESETS = {6, 9, 10, 0, 5};
    private static final int ROLE_INPUT = 1;
    private static final int TYPE_BUILTIN_MIC = 15;

    public static void main(String[] args) {
        String cmd = args.length > 0 ? args[0] : "status";
        try {
            Object audio = audioService();
            if (cmd.equals("set")) {
                Method set = find(audio, "setPreferredDevicesForCapturePreset");
                List<Object> devices = new ArrayList<>();
                devices.add(builtinMic());
                for (int p : PRESETS) set.invoke(audio, p, devices);
                for (int p : EXTRA_PRESETS) {
                    try {
                        set.invoke(audio, p, devices);
                    } catch (Throwable ignored) {
                        System.err.println("preset " + p + " not set");
                    }
                }
            } else if (cmd.equals("clear")) {
                Method clear = find(audio, "clearPreferredDevicesForCapturePreset");
                for (int p : PRESETS) clear.invoke(audio, p);
                for (int p : EXTRA_PRESETS) {
                    try {
                        clear.invoke(audio, p);
                    } catch (Throwable ignored) {
                        System.err.println("preset " + p + " not cleared");
                    }
                }
            }
            System.out.println(isOn(audio) ? "STATE:ON" : "STATE:OFF");
        } catch (Throwable t) {
            while (t.getCause() != null) t = t.getCause();
            System.out.println("ERROR:" + t);
        }
    }

    private static boolean isOn(Object audio) throws Exception {
        Object list = find(audio, "getPreferredDevicesForCapturePreset").invoke(audio, PRESETS[0]);
        if (!(list instanceof List)) return false;
        for (Object d : (List<?>) list) {
            Object type = d.getClass().getMethod("getType").invoke(d);
            if (type instanceof Integer && (Integer) type == TYPE_BUILTIN_MIC) return true;
        }
        return false;
    }

    private static Object audioService() throws Exception {
        Class<?> sm = Class.forName("android.os.ServiceManager");
        Object binder = sm.getMethod("getService", String.class).invoke(null, "audio");
        if (binder == null) throw new IllegalStateException("audio service not found");
        Class<?> stub = Class.forName("android.media.IAudioService$Stub");
        Class<?> ibinder = Class.forName("android.os.IBinder");
        return stub.getMethod("asInterface", ibinder).invoke(null, binder);
    }

    private static Method find(Object target, String name) {
        for (Method m : target.getClass().getMethods()) {
            if (m.getName().equals(name)) return m;
        }
        throw new IllegalStateException("Not available on this Android version: " + name);
    }

    private static Object builtinMic() throws Exception {
        Class<?> ada = Class.forName("android.media.AudioDeviceAttributes");
        Constructor<?> c = ada.getConstructor(int.class, int.class, String.class);
        return c.newInstance(ROLE_INPUT, TYPE_BUILTIN_MIC, "");
    }
}
