package com.nova.vpn;

import android.app.Application;

import com.wireguard.android.backend.GoBackend;
import com.wireguard.android.backend.Tunnel;

public class VpnApp extends Application {

    static GoBackend backend;
    static long connectedAt = 0;

    static final Tunnel tunnel = new Tunnel() {
        @Override
        public String getName() {
            return "nova";
        }

        @Override
        public void onStateChange(State newState) {
            if (newState == State.DOWN) connectedAt = 0;
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        backend = new GoBackend(this);
    }
}
