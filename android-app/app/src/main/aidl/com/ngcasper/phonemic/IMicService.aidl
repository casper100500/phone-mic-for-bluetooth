package com.ngcasper.phonemic;

// Runs inside Shizuku's process (ADB shell identity), so it may change audio routing.
interface IMicService {
    // Shizuku calls this when the service should stop. The number is fixed by Shizuku.
    void destroy() = 16777114;

    // Prefer the phone's built-in mic for call-type recording. Returns "" on success, else an error.
    String usePhoneMic() = 1;

    // Remove the preference (back to normal: buds' mic in calls). Returns "" on success, else an error.
    String clearPreference() = 2;

    // True when the built-in mic preference is active.
    boolean isPhoneMicActive() = 3;
}
