package com.nova.vpn;

import android.app.PendingIntent;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class ToggleTile extends TileService {

    private final Runnable update = this::refresh;

    @Override
    public void onStartListening() {
        super.onStartListening();
        VpnApp.listeners.add(update);
        refresh();
    }

    @Override
    public void onStopListening() {
        super.onStopListening();
        VpnApp.listeners.remove(update);
    }

    @Override
    public void onClick() {
        super.onClick();
        if (VpnApp.state == 2) {
            VpnApp.disconnect();
        } else if (VpnApp.state == 0) {
            if (VpnService.prepare(this) != null || Store.current() == null) {
                openApp();
            } else {
                VpnApp.connect();
            }
        }
    }

    private void openApp() {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) {
            PendingIntent pi = PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE);
            startActivityAndCollapse(pi);
        } else {
            startActivityAndCollapse(i);
        }
    }

    private void refresh() {
        Tile tile = getQsTile();
        if (tile == null) return;
        tile.setState(VpnApp.state == 2 ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setLabel("Nova VPN");
        if (Build.VERSION.SDK_INT >= 29) {
            if (VpnApp.state == 2) tile.setSubtitle(VpnApp.serverName);
            else if (VpnApp.state == 1) tile.setSubtitle("Connecting...");
            else tile.setSubtitle("Off");
        }
        tile.updateTile();
    }
}
