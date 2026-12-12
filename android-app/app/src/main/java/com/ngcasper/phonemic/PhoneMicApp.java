package com.ngcasper.phonemic;

import android.app.Application;

import org.conscrypt.Conscrypt;

import java.security.Security;

public class PhoneMicApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        // Wireless-debugging pairing and connection need TLS 1.3 features from Conscrypt.
        Security.insertProviderAt(Conscrypt.newProvider(), 1);
    }
}
