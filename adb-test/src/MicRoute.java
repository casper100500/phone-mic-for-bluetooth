// MicRoute: runs on the phone as the ADB "shell" user (via app_process), no root.
// It asks Android's audio service to prefer the phone's built-in microphone for
// call-type recording (VOICE_COMMUNICATION = what WhatsApp uses), while call
// sound keeps going to the Bluetooth buds.
//
// Everything is done through reflection, because these are hidden/system APIs
// that are not in the public Android SDK.
//
// Usage (on phone):  app_process / MicRoute <check|set|clear|status>

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

public class MicRoute {

    // MediaRecorder.AudioSource values
    static final int SRC_MIC = 1;
    static final int SRC_VOICE_COMMUNICATION = 7;
    static final int[] PRESETS = {SRC_VOICE_COMMUNICATION, SRC_MIC};

    // AudioDeviceAttributes / AudioDeviceInfo values
    static final int ROLE_INPUT = 1;
    static final int TYPE_BUILTIN_MIC = 15;

    public static void main(String[] args) {
        String cmd = args.length > 0 ? args[0] : "status";
        try {
            Object audio = getAudioService();
            switch (cmd) {
                case "check":
                    check(audio);
                    break;
                case "set":
                    set(audio);
                    status(audio);
                    break;
                case "clear":
                    clear(audio);
                    status(audio);
                    break;
                case "status":
                    status(audio);
                    break;
                default:
                    System.out.println("Unknown command: " + cmd + "  (use check|set|clear|status)");
            }
        } catch (Throwable t) {
            Throwable root = t;
            while (root.getCause() != null) root = root.getCause();
            System.out.println("RESULT: FAILED -> " + root);
            if (root instanceof SecurityException) {
                System.out.println("Meaning: Android refused. ADB does not have the routing permission on this phone.");
            }
        }
    }

    static Object getAudioService() throws Exception {
        Class<?> sm = Class.forName("android.os.ServiceManager");
        Object binder = sm.getMethod("getService", String.class).invoke(null, "audio");
        if (binder == null) throw new IllegalStateException("audio service not found");
        Class<?> stub = Class.forName("android.media.IAudioService$Stub");
        Class<?> ibinder = Class.forName("android.os.IBinder");
        return stub.getMethod("asInterface", ibinder).invoke(null, binder);
    }

    static Method find(Object target, String name) {
        for (Method m : target.getClass().getMethods()) {
            if (m.getName().equals(name)) return m;
        }
        throw new IllegalStateException("Method not available on this Android version: " + name);
    }

    static Object builtinMic() throws Exception {
        Class<?> ada = Class.forName("android.media.AudioDeviceAttributes");
        Constructor<?> c = ada.getConstructor(int.class, int.class, String.class);
        return c.newInstance(ROLE_INPUT, TYPE_BUILTIN_MIC, "");
    }

    static void check(Object audio) throws Exception {
        System.out.println("Android SDK level: " + sdk());
        find(audio, "setPreferredDevicesForCapturePreset");
        System.out.println("API present: yes");
        // Real permission test: set and immediately clear.
        set(audio);
        clear(audio);
        System.out.println("RESULT: OK -> ADB is allowed to change microphone routing on this phone.");
    }

    static void set(Object audio) throws Exception {
        Method m = find(audio, "setPreferredDevicesForCapturePreset");
        List<Object> devices = new ArrayList<>();
        devices.add(builtinMic());
        for (int p : PRESETS) {
            Object r = m.invoke(audio, p, devices);
            System.out.println("set preset " + p + " -> built-in mic, result=" + r + " (0 = success)");
        }
    }

    static void clear(Object audio) throws Exception {
        Method m = find(audio, "clearPreferredDevicesForCapturePreset");
        for (int p : PRESETS) {
            Object r = m.invoke(audio, p);
            System.out.println("clear preset " + p + ", result=" + r + " (0 = success)");
        }
    }

    static void status(Object audio) throws Exception {
        Method m = find(audio, "getPreferredDevicesForCapturePreset");
        for (int p : PRESETS) {
            Object r = m.invoke(audio, p);
            System.out.println("preset " + p + " preferred devices: " + r);
        }
    }

    static int sdk() {
        try {
            return Class.forName("android.os.Build$VERSION").getField("SDK_INT").getInt(null);
        } catch (Exception e) {
            return -1;
        }
    }
}
