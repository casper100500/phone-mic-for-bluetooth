package com.ngcasper.phonemic;

import android.os.IBinder;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Shizuku "user service": Shizuku starts this class in its own process with the ADB shell
 * identity, which holds MODIFY_AUDIO_ROUTING. Same calls as the PC test tool (adb-test/MicRoute),
 * done by reflection because IAudioService is a hidden API.
 */
public class MicService extends IMicService.Stub {

    // MediaRecorder.AudioSource: VOICE_COMMUNICATION (WhatsApp, Telegram, Meet...) and MIC
    private static final int[] PRESETS = {7, 1};
    private static final int ROLE_INPUT = 1;
    private static final int TYPE_BUILTIN_MIC = 15;

    public MicService() {
    }

    @Override
    public void destroy() {
        System.exit(0);
    }

    @Override
    public String usePhoneMic() {
        try {
            Object audio = audioService();
            Method set = find(audio, "setPreferredDevicesForCapturePreset");
            List<Object> devices = new ArrayList<>();
            devices.add(builtinMic());
            for (int p : PRESETS) {
                Object r = set.invoke(audio, p, devices);
                if (r instanceof Integer && (Integer) r != 0) return "Android returned error " + r;
            }
            return "";
        } catch (Throwable t) {
            return describe(t);
        }
    }

    @Override
    public String clearPreference() {
        try {
            Object audio = audioService();
            Method clear = find(audio, "clearPreferredDevicesForCapturePreset");
            for (int p : PRESETS) clear.invoke(audio, p);
            return "";
        } catch (Throwable t) {
            return describe(t);
        }
    }

    @Override
    public boolean isPhoneMicActive() {
        try {
            Object audio = audioService();
            Method get = find(audio, "getPreferredDevicesForCapturePreset");
            Object list = get.invoke(audio, PRESETS[0]);
            if (!(list instanceof List)) return false;
            for (Object d : (List<?>) list) {
                Object type = d.getClass().getMethod("getType").invoke(d);
                if (type instanceof Integer && (Integer) type == TYPE_BUILTIN_MIC) return true;
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Object audioService() throws Exception {
        Class<?> sm = Class.forName("android.os.ServiceManager");
        IBinder binder = (IBinder) sm.getMethod("getService", String.class).invoke(null, "audio");
        if (binder == null) throw new IllegalStateException("audio service not found");
        Class<?> stub = Class.forName("android.media.IAudioService$Stub");
        return stub.getMethod("asInterface", IBinder.class).invoke(null, binder);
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

    private static String describe(Throwable t) {
        while (t.getCause() != null) t = t.getCause();
        return t.toString();
    }
}
