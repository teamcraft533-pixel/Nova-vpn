package com.nova.vpn;

import android.app.Application;
import android.content.ComponentName;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.TileService;

import com.wireguard.android.backend.GoBackend;
import com.wireguard.android.backend.Statistics;
import com.wireguard.android.backend.Tunnel;
import com.wireguard.config.Config;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class VpnApp extends Application {

    static VpnApp app;
    static GoBackend backend;
    static Handler main;
    static final ExecutorService worker = Executors.newSingleThreadExecutor();
    static final List<Runnable> listeners = new ArrayList<>();

    static int state = 0;
    static long connectedAt = 0;
    static String serverName = "";
    static String lastError = null;

    static final Tunnel tunnel = new Tunnel() {
        @Override
        public String getName() {
            return "nova";
        }

        @Override
        public void onStateChange(State newState) {
            if (newState == State.DOWN && state == 2) {
                endSession();
                setState(0);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        app = this;
        main = new Handler(Looper.getMainLooper());
        backend = new GoBackend(this);
    }

    static void setState(int s) {
        state = s;
        main.post(() -> {
            for (Runnable r : new ArrayList<>(listeners)) r.run();
            try {
                TileService.requestListeningState(app, new ComponentName(app, ToggleTile.class));
            } catch (Exception ignored) {
            }
        });
    }

    static void connect() {
        if (state != 0) return;
        JSONObject server = Store.current();
        if (server == null) {
            lastError = "Add a server first";
            setState(0);
            return;
        }
        serverName = server.optString("name", "Server");
        setState(1);
        worker.execute(() -> {
            try {
                String text = Store.buildConfig();
                Config cfg = Config.parse(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
                backend.setState(tunnel, Tunnel.State.UP, cfg);
                connectedAt = System.currentTimeMillis();
                setState(2);
            } catch (Exception e) {
                String msg = e.getMessage();
                lastError = "Couldn't connect" + (msg != null ? ": " + msg : "");
                try {
                    backend.setState(tunnel, Tunnel.State.DOWN, null);
                } catch (Exception ignored) {
                }
                setState(0);
            }
        });
    }

    static void disconnect() {
        if (state == 0) return;
        worker.execute(() -> {
            try {
                backend.setState(tunnel, Tunnel.State.DOWN, null);
            } catch (Exception ignored) {
            }
            if (state != 0) {
                endSession();
                setState(0);
            }
        });
    }

    static long[] traffic() {
        if (state != 2) return new long[]{0, 0};
        try {
            Statistics st = backend.getStatistics(tunnel);
            return new long[]{st.totalRx(), st.totalTx()};
        } catch (Exception e) {
            return new long[]{0, 0};
        }
    }

    private static void endSession() {
        if (connectedAt == 0) return;
        long[] t = traffic();
        long secs = (System.currentTimeMillis() - connectedAt) / 1000;
        try {
            JSONObject h = new JSONObject();
            h.put("server", serverName);
            h.put("start", connectedAt);
            h.put("secs", secs);
            h.put("down", t[0]);
            h.put("up", t[1]);
            Store.addHistory(h);
        } catch (Exception ignored) {
        }
        connectedAt = 0;
    }
}
