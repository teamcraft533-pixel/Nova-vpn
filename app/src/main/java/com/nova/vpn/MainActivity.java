package com.nova.vpn;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.net.VpnService;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.wireguard.android.backend.Tunnel;
import com.wireguard.config.Config;
import com.wireguard.config.InetEndpoint;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private final int pickCode = 10;
    private final int vpnCode = 11;

    private TextView status, power, timer, server;
    private SharedPreferences prefs;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean isUp = false;
    private boolean busy = false;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (isUp && VpnApp.connectedAt > 0) {
                long secs = (System.currentTimeMillis() - VpnApp.connectedAt) / 1000;
                timer.setText(String.format("%02d:%02d:%02d", secs / 3600, (secs / 60) % 60, secs % 60));
            } else {
                timer.setText("");
            }
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        status = findViewById(R.id.status);
        power = findViewById(R.id.power);
        timer = findViewById(R.id.timer);
        server = findViewById(R.id.server);
        prefs = getSharedPreferences("nova", MODE_PRIVATE);

        power.setOnClickListener(v -> toggle());
        findViewById(R.id.importBtn).setOnClickListener(v -> pickFile());
        findViewById(R.id.pasteBtn).setOnClickListener(v -> pasteDialog());

        showServer();
    }

    @Override
    protected void onResume() {
        super.onResume();
        worker.execute(() -> {
            boolean up = false;
            try {
                up = VpnApp.backend.getState(VpnApp.tunnel) == Tunnel.State.UP;
            } catch (Exception ignored) {
            }
            boolean finalUp = up;
            runOnUiThread(() -> setUi(finalUp));
        });
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    private void toggle() {
        if (busy) return;
        if (isUp) {
            disconnect();
            return;
        }
        if (prefs.getString("config", null) == null) {
            Toast.makeText(this, "Add a server config first", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent ask = VpnService.prepare(this);
        if (ask != null) {
            startActivityForResult(ask, vpnCode);
        } else {
            connect();
        }
    }

    private void connect() {
        busy = true;
        status.setText("Connecting...");
        String text = prefs.getString("config", "");
        worker.execute(() -> {
            try {
                Config cfg = Config.parse(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
                VpnApp.backend.setState(VpnApp.tunnel, Tunnel.State.UP, cfg);
                VpnApp.connectedAt = System.currentTimeMillis();
                runOnUiThread(() -> setUi(true));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setUi(false);
                    Toast.makeText(this, "Couldn't connect: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void disconnect() {
        busy = true;
        status.setText("Disconnecting...");
        worker.execute(() -> {
            try {
                VpnApp.backend.setState(VpnApp.tunnel, Tunnel.State.DOWN, null);
            } catch (Exception ignored) {
            }
            VpnApp.connectedAt = 0;
            runOnUiThread(() -> setUi(false));
        });
    }

    private void setUi(boolean up) {
        busy = false;
        isUp = up;
        if (up) {
            power.setBackgroundResource(R.drawable.circle_on);
            power.setText("ON");
            status.setText("Protected");
            status.setTextColor(getColor(R.color.on));
            if (VpnApp.connectedAt == 0) VpnApp.connectedAt = System.currentTimeMillis();
        } else {
            power.setBackgroundResource(R.drawable.circle_off);
            power.setText("CONNECT");
            status.setText("Not connected");
            status.setTextColor(getColor(R.color.muted));
        }
    }

    private void pickFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, pickCode);
    }

    private void pasteDialog() {
        EditText box = new EditText(this);
        box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        box.setMinLines(6);
        box.setHint("[Interface]\nPrivateKey = ...\n\n[Peer]\n...");
        new AlertDialog.Builder(this)
                .setTitle("Paste WireGuard config")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> saveConfig(box.getText().toString()))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void saveConfig(String text) {
        try {
            Config.parse(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            Toast.makeText(this, "That config doesn't look right", Toast.LENGTH_LONG).show();
            return;
        }
        prefs.edit().putString("config", text).apply();
        showServer();
        Toast.makeText(this, "Server saved", Toast.LENGTH_SHORT).show();
        if (isUp) {
            disconnect();
        }
    }

    private void showServer() {
        String text = prefs.getString("config", null);
        if (text == null) {
            server.setText("No server added");
            return;
        }
        try {
            Config cfg = Config.parse(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
            String host = "unknown";
            if (!cfg.getPeers().isEmpty()) {
                Optional<InetEndpoint> ep = cfg.getPeers().get(0).getEndpoint();
                if (ep.isPresent()) host = ep.get().getHost();
            }
            server.setText("Server: " + host);
        } catch (Exception e) {
            server.setText("No server added");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == vpnCode) {
            if (resultCode == RESULT_OK) connect();
            else Toast.makeText(this, "VPN permission is needed to connect", Toast.LENGTH_SHORT).show();
        } else if (requestCode == pickCode && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri == null) return;
            try (InputStream in = getContentResolver().openInputStream(uri);
                 BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) sb.append(line).append('\n');
                saveConfig(sb.toString());
            } catch (Exception e) {
                Toast.makeText(this, "Couldn't read that file", Toast.LENGTH_SHORT).show();
            }
        }
    }
}
