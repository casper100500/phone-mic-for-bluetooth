package com.ngcasper.phonemic;

import android.content.ComponentName;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;

import java.util.ArrayList;
import java.util.List;

import rikka.shizuku.Shizuku;

/** Talks to Shizuku and to MicService. All callbacks arrive on the main thread. */
public final class MicController {

    public enum ShizukuState { NOT_RUNNING, NO_PERMISSION, READY }

    public static final int ACTION_STATUS = 0;
    public static final int ACTION_ON = 1;
    public static final int ACTION_OFF = 2;

    public interface Callback {
        /** error is "" on success. */
        void onResult(String error, boolean phoneMicActive);
    }

    private static IMicService service;
    private static boolean binding;
    private static final List<Runnable> pending = new ArrayList<>();

    private MicController() {
    }

    public static ShizukuState shizukuState() {
        try {
            if (!Shizuku.pingBinder()) return ShizukuState.NOT_RUNNING;
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                return ShizukuState.NO_PERMISSION;
            }
            return ShizukuState.READY;
        } catch (Throwable t) {
            return ShizukuState.NOT_RUNNING;
        }
    }

    public static void run(int action, Callback cb) {
        if (shizukuState() != ShizukuState.READY) {
            cb.onResult("Shizuku is not ready", false);
            return;
        }
        Runnable task = () -> {
            if (service == null) {
                cb.onResult(lastError.isEmpty() ? "Shizuku service did not start" : lastError, false);
                return;
            }
            try {
                String err = "";
                if (action == ACTION_ON) err = service.usePhoneMic();
                else if (action == ACTION_OFF) err = service.clearPreference();
                cb.onResult(err, service.isPhoneMicActive());
            } catch (Throwable t) {
                service = null;
                cb.onResult(t.toString(), false);
            }
        };
        if (service != null && service.asBinder().pingBinder()) {
            task.run();
            return;
        }
        service = null;
        pending.add(task);
        bind();
    }

    private static Shizuku.UserServiceArgs args() {
        return new Shizuku.UserServiceArgs(
                new ComponentName(BuildConfig.APPLICATION_ID, MicService.class.getName()))
                .daemon(false)
                .processNameSuffix("mic")
                .debuggable(BuildConfig.DEBUG)
                .version(BuildConfig.VERSION_CODE);
    }

    private static void bind() {
        if (binding) return;
        binding = true;
        try {
            Shizuku.bindUserService(args(), connection);
        } catch (Throwable t) {
            binding = false;
            failPending(t.toString());
        }
    }

    private static String lastError = "";

    private static void failPending(String error) {
        lastError = error;
        List<Runnable> copy = new ArrayList<>(pending);
        pending.clear();
        // Run with service == null: each task reports the failure through its callback.
        for (Runnable r : copy) r.run();
    }

    private static final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            binding = false;
            if (binder == null || !binder.pingBinder()) {
                failPending("Shizuku service did not start");
                return;
            }
            service = IMicService.Stub.asInterface(binder);
            List<Runnable> copy = new ArrayList<>(pending);
            pending.clear();
            for (Runnable r : copy) r.run();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            binding = false;
            service = null;
        }
    };
}
