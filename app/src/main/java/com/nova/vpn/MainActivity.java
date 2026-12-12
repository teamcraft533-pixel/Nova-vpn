package com.nova.vpn;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.net.VpnService;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {

    private final int pickCode = 10;
    private final int vpnCode = 11;

    private final int bg = 0xFF0B0F1A;
    private final int card = 0xFF151C2E;
    private final int card2 = 0xFF1C2540;
    private final int muted = 0xFF8A94A8;
    private final int white = 0xFFFFFFFF;
    private int accent;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private FrameLayout content;
    private LinearLayout tabBar;
    private int tab = 0;

    private PowerButton power;
    private TextView statusText, timerText, pill, serverName, serverHost, serverBadge;
    private TextView downSpeed, downTotal, upSpeed, upTotal, ipText, ipLoc;
    private TextView sessionData, sessionTime;
    private long lastRx = -1, lastTx = -1;
    private String cachedIp = null, cachedLoc = "";

    private final Runnable onVpn = this::vpnChanged;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateLive();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(card);
        buildUi();

        if (Store.autoConnect() && VpnApp.state == 0 && Store.current() != null && VpnService.prepare(this) == null) {
            VpnApp.connect();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        VpnApp.listeners.add(onVpn);
        handler.post(tick);
        vpnChanged();
        if (cachedIp == null) loadIp();
    }

    @Override
    protected void onPause() {
        super.onPause();
        VpnApp.listeners.remove(onVpn);
        handler.removeCallbacks(tick);
    }

    private void buildUi() {
        accent = Store.accent();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable grad = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF111A30, bg, bg});
        root.setBackground(grad);

        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setBackgroundColor(card);
        tabBar.setPadding(0, dp(8), 0, dp(8));
        root.addView(tabBar, new LinearLayout.LayoutParams(-1, -2));

        setContentView(root);
        showTab(tab);
    }

    private void showTab(int i) {
        tab = i;
        content.removeAllViews();
        power = null;
        statusText = null;
        sessionData = null;
        View page;
        if (i == 0) page = homePage();
        else if (i == 1) page = serversPage();
        else if (i == 2) page = statsPage();
        else page = settingsPage();
        content.addView(page);
        page.setAlpha(0f);
        page.setTranslationY(dp(12));
        page.animate().alpha(1f).translationY(0).setDuration(220).start();
        drawTabs();
        if (i == 0) refreshHome();
    }

    private void drawTabs() {
        tabBar.removeAllViews();
        String[] names = {"Home", "Servers", "Stats", "Settings"};
        int[] icons = {R.drawable.ic_home, R.drawable.ic_globe, R.drawable.ic_chart, R.drawable.ic_gear};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            int col = i == tab ? accent : muted;

            ImageView img = new ImageView(this);
            img.setImageResource(icons[i]);
            img.setColorFilter(col);
            FrameLayout iconWrap = new FrameLayout(this);
            iconWrap.setPadding(dp(16), dp(4), dp(16), dp(4));
            if (i == tab) iconWrap.setBackground(round(withAlpha(accent, 0.15f), 16));
            iconWrap.addView(img, new FrameLayout.LayoutParams(dp(22), dp(22)));
            item.addView(iconWrap);

            TextView label = text(names[i], 11, col, i == tab);
            label.setPadding(0, dp(3), 0, 0);
            item.addView(label);

            item.setOnClickListener(v -> {
                if (tab != idx) {
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    showTab(idx);
                }
            });
            tabBar.addView(item, new LinearLayout.LayoutParams(0, -2, 1f));
        }
    }

    private View homePage() {
        LinearLayout col = column();

        LinearLayout top = row();
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(text("Nova VPN", 26, white, true));
        titles.addView(text("Fast. Private. Simple.", 13, muted, false));
        top.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        pill = text("OFF", 12, white, true);
        pill.setPadding(dp(12), dp(6), dp(12), dp(6));
        top.addView(pill);
        col.addView(top);

        power = new PowerButton(this);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(260), dp(260));
        plp.gravity = Gravity.CENTER_HORIZONTAL;
        plp.topMargin = dp(6);
        power.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            power.bounce();
            toggle();
        });
        col.addView(power, plp);

        statusText = text("Disconnected", 24, white, true);
        statusText.setGravity(Gravity.CENTER);
        col.addView(statusText, new LinearLayout.LayoutParams(-1, -2));
        timerText = text("Tap to connect", 15, muted, false);
        timerText.setGravity(Gravity.CENTER);
        timerText.setTypeface(Typeface.MONOSPACE);
        timerText.setPadding(0, dp(4), 0, dp(10));
        col.addView(timerText, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout serverCard = card();
        LinearLayout srow = row();
        serverBadge = text("?", 18, white, true);
        serverBadge.setGravity(Gravity.CENTER);
        serverBadge.setBackground(round(withAlpha(accent, 0.2f), 14));
        srow.addView(serverBadge, new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout stexts = new LinearLayout(this);
        stexts.setOrientation(LinearLayout.VERTICAL);
        stexts.setPadding(dp(14), 0, 0, 0);
        serverName = text("No server", 16, white, true);
        serverHost = text("Tap to add one", 13, muted, false);
        stexts.addView(serverName);
        stexts.addView(serverHost);
        srow.addView(stexts, new LinearLayout.LayoutParams(0, -2, 1f));
        srow.addView(text("›", 26, muted, false));
        serverCard.addView(srow);
        tap(serverCard, () -> showTab(1));
        col.addView(serverCard);

        LinearLayout stats = row();
        stats.setPadding(0, dp(12), 0, 0);
        LinearLayout downCard = miniCard();
        downCard.addView(text("↓  Download", 13, accent, true));
        downSpeed = text("0 KB/s", 20, white, true);
        downTotal = text("0 B total", 12, muted, false);
        downCard.addView(downSpeed);
        downCard.addView(downTotal);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(0, -2, 1f);
        dl.rightMargin = dp(6);
        stats.addView(downCard, dl);
        LinearLayout upCard = miniCard();
        upCard.addView(text("↑  Upload", 13, 0xFF60A5FA, true));
        upSpeed = text("0 KB/s", 20, white, true);
        upTotal = text("0 B total", 12, muted, false);
        upCard.addView(upSpeed);
        upCard.addView(upTotal);
        LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(0, -2, 1f);
        ul.leftMargin = dp(6);
        stats.addView(upCard, ul);
        col.addView(stats);

        LinearLayout ipCard = card();
        LinearLayout irow = row();
        LinearLayout itexts = new LinearLayout(this);
        itexts.setOrientation(LinearLayout.VERTICAL);
        itexts.addView(text("Your IP address", 13, muted, false));
        ipText = text(cachedIp == null ? "Checking..." : cachedIp, 18, white, true);
        ipLoc = text(cachedLoc, 13, muted, false);
        itexts.addView(ipText);
        itexts.addView(ipLoc);
        irow.addView(itexts, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView refresh = text("Refresh", 13, accent, true);
        refresh.setPadding(dp(14), dp(8), dp(14), dp(8));
        refresh.setBackground(round(withAlpha(accent, 0.15f), 12));
        tap(refresh, this::loadIp);
        irow.addView(refresh);
        ipCard.addView(irow);
        col.addView(ipCard);

        return scroll(col);
    }

    private void refreshHome() {
        if (power == null) return;
        int s = VpnApp.state;
        power.setMode(s, accent);
        if (s == 2) {
            statusText.setText("Protected");
            statusText.setTextColor(accent);
            pill.setText("● ON");
            pill.setTextColor(accent);
            pill.setBackground(round(withAlpha(accent, 0.15f), 20));
        } else if (s == 1) {
            statusText.setText("Connecting...");
            statusText.setTextColor(white);
            timerText.setText("Hang tight");
            pill.setText("● ...");
            pill.setTextColor(0xFFF59E0B);
            pill.setBackground(round(0x33F59E0B, 20));
        } else {
            statusText.setText("Not protected");
            statusText.setTextColor(white);
            timerText.setText("Tap the button to connect");
            pill.setText("● OFF");
            pill.setTextColor(0xFFEF4444);
            pill.setBackground(round(0x33EF4444, 20));
        }

        JSONObject cur = Store.current();
        if (cur == null) {
            serverBadge.setText("+");
            serverName.setText("No server yet");
            serverHost.setText("Tap here to add one");
        } else {
            String name = cur.optString("name", "Server");
            serverBadge.setText(name.isEmpty() ? "S" : name.substring(0, 1).toUpperCase());
            serverName.setText(name);
            serverHost.setText(Store.hostOf(cur.optString("conf")));
        }
        updateLive();
    }

    private void updateLive() {
        long[] t = VpnApp.traffic();
        if (power != null && timerText != null && VpnApp.state == 2) {
            timerText.setText(clock((System.currentTimeMillis() - VpnApp.connectedAt) / 1000));
            long dRate = lastRx < 0 ? 0 : Math.max(0, t[0] - lastRx);
            long uRate = lastTx < 0 ? 0 : Math.max(0, t[1] - lastTx);
            downSpeed.setText(size(dRate) + "/s");
            upSpeed.setText(size(uRate) + "/s");
            downTotal.setText(size(t[0]) + " total");
            upTotal.setText(size(t[1]) + " total");
        } else if (power != null && VpnApp.state == 0) {
            downSpeed.setText("0 KB/s");
            upSpeed.setText("0 KB/s");
            downTotal.setText("Not connected");
            upTotal.setText("Not connected");
        }
        if (sessionData != null) {
            if (VpnApp.state == 2) {
                sessionData.setText(size(t[0] + t[1]));
                sessionTime.setText(clock((System.currentTimeMillis() - VpnApp.connectedAt) / 1000));
            } else {
                sessionData.setText("—");
                sessionTime.setText("—");
            }
        }
        lastRx = VpnApp.state == 2 ? t[0] : -1;
        lastTx = VpnApp.state == 2 ? t[1] : -1;
    }

    private void vpnChanged() {
        if (VpnApp.lastError != null) {
            Toast.makeText(this, VpnApp.lastError, Toast.LENGTH_LONG).show();
            VpnApp.lastError = null;
        }
        if (tab == 0) refreshHome();
        if (VpnApp.state != 1) handler.postDelayed(this::loadIp, 1200);
    }

    private void toggle() {
        if (VpnApp.state == 2) {
            VpnApp.disconnect();
            return;
        }
        if (VpnApp.state == 1) return;
        if (Store.current() == null) {
            Toast.makeText(this, "Add a server first", Toast.LENGTH_SHORT).show();
            showTab(1);
            return;
        }
        Intent ask = VpnService.prepare(this);
        if (ask != null) startActivityForResult(ask, vpnCode);
        else VpnApp.connect();
    }

    private void loadIp() {
        if (ipText != null) ipText.setText("Checking...");
        new Thread(() -> {
            String ip = "Couldn't check";
            String loc = "";
            try {
                HttpURLConnection c = (HttpURLConnection) new URL("https://ipwho.is/").openConnection();
                c.setConnectTimeout(7000);
                c.setReadTimeout(7000);
                String body = read(c.getInputStream());
                JSONObject o = new JSONObject(body);
                ip = o.optString("ip", ip);
                JSONObject flag = o.optJSONObject("flag");
                String emoji = flag != null ? flag.optString("emoji", "") : "";
                String city = o.optString("city", "");
                String country = o.optString("country", "");
                loc = (emoji + "  " + city + (city.isEmpty() ? "" : ", ") + country).trim();
            } catch (Exception ignored) {
            }
            String fip = ip, floc = loc;
            runOnUiThread(() -> {
                cachedIp = fip;
                cachedLoc = floc;
                if (ipText != null) {
                    ipText.setText(fip);
                    ipLoc.setText(floc);
                }
            });
        }).start();
    }

    private View serversPage() {
        LinearLayout col = column();
        col.addView(text("Servers", 26, white, true));
        col.addView(text("Pick where your internet goes through", 13, muted, false));

        LinearLayout buttons = row();
        buttons.setPadding(0, dp(14), 0, 0);
        TextView imp = bigButton("Import file", true);
        tap(imp, this::pickFile);
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, dp(50), 1f);
        a.rightMargin = dp(6);
        buttons.addView(imp, a);
        TextView paste = bigButton("Paste config", false);
        tap(paste, this::pasteDialog);
        LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(0, dp(50), 1f);
        b.leftMargin = dp(6);
        buttons.addView(paste, b);
        col.addView(buttons);

        JSONArray list = Store.servers();
        int sel = Store.selected();
        if (list.length() == 0) {
            LinearLayout empty = card();
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.addView(text("🌐", 40, white, false));
            empty.addView(text("No servers yet", 17, white, true));
            TextView hint = text("Import a WireGuard .conf file or paste one to get started.", 13, muted, false);
            hint.setGravity(Gravity.CENTER);
            empty.addView(hint);
            col.addView(empty);
        }
        for (int i = 0; i < list.length(); i++) {
            final int idx = i;
            JSONObject s = list.optJSONObject(i);
            if (s == null) continue;
            boolean on = i == sel;
            LinearLayout c = card();
            if (on) {
                GradientDrawable d = round(card, 20);
                d.setStroke(dp(2), accent);
                c.setBackground(d);
            }
            LinearLayout r = row();
            String name = s.optString("name", "Server");
            TextView badge = text(name.isEmpty() ? "S" : name.substring(0, 1).toUpperCase(), 18, white, true);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(round(on ? withAlpha(accent, 0.25f) : card2, 14));
            r.addView(badge, new LinearLayout.LayoutParams(dp(44), dp(44)));
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(dp(14), 0, 0, 0);
            texts.addView(text(name, 16, white, true));
            texts.addView(text(Store.hostOf(s.optString("conf")), 13, muted, false));
            r.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView more = text("⋮", 22, muted, true);
            more.setPadding(dp(12), dp(4), dp(4), dp(4));
            more.setOnClickListener(v -> serverMenu(idx));
            if (on) {
                TextView check = text("✓", 20, accent, true);
                check.setPadding(dp(8), 0, 0, 0);
                r.addView(check);
            }
            r.addView(more);
            c.addView(r);
            tap(c, () -> {
                if (idx == Store.selected()) return;
                Store.setSelected(idx);
                if (VpnApp.state == 2) Toast.makeText(this, "Turn the VPN off and on to switch", Toast.LENGTH_SHORT).show();
                showTab(1);
            });
            c.setOnLongClickListener(v -> {
                serverMenu(idx);
                return true;
            });
            col.addView(c);
        }

        LinearLayout help = card();
        help.setBackground(round(withAlpha(accent, 0.08f), 20));
        help.addView(text("Where do I get a server?", 15, accent, true));
        TextView ht = text("Make a free Proton VPN account, go to Downloads → WireGuard configuration, pick a free server and download the file. Then tap Import file here.", 13, 0xFFC5CCDA, false);
        ht.setPadding(0, dp(6), 0, 0);
        help.addView(ht);
        col.addView(help);

        return scroll(col);
    }

    private void serverMenu(int idx) {
        new AlertDialog.Builder(this)
                .setItems(new String[]{"Rename", "Delete"}, (d, w) -> {
                    if (w == 0) renameDialog(idx);
                    else confirmDelete(idx);
                })
                .show();
    }

    private void renameDialog(int idx) {
        JSONArray list = Store.servers();
        JSONObject s = list.optJSONObject(idx);
        if (s == null) return;
        EditText box = input("Server name");
        box.setText(s.optString("name"));
        new AlertDialog.Builder(this)
                .setTitle("Rename server")
                .setView(pad(box))
                .setPositiveButton("Save", (d, w) -> {
                    try {
                        s.put("name", box.getText().toString().trim());
                        list.put(idx, s);
                        Store.saveServers(list);
                    } catch (Exception ignored) {
                    }
                    showTab(1);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmDelete(int idx) {
        new AlertDialog.Builder(this)
                .setTitle("Delete this server?")
                .setPositiveButton("Delete", (d, w) -> {
                    Store.removeServer(idx);
                    showTab(1);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private View statsPage() {
        LinearLayout col = column();
        col.addView(text("Stats", 26, white, true));
        col.addView(text("How much you've used the VPN", 13, muted, false));

        LinearLayout now = row();
        now.setPadding(0, dp(14), 0, 0);
        LinearLayout c1 = miniCard();
        c1.addView(text("This session", 12, muted, false));
        sessionData = text("—", 20, white, true);
        c1.addView(sessionData);
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, -2, 1f);
        l1.rightMargin = dp(6);
        now.addView(c1, l1);
        LinearLayout c2 = miniCard();
        c2.addView(text("Time on", 12, muted, false));
        sessionTime = text("—", 20, white, true);
        c2.addView(sessionTime);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, -2, 1f);
        l2.leftMargin = dp(6);
        now.addView(c2, l2);
        col.addView(now);

        JSONArray hist = Store.history();
        long totalBytes = 0, totalSecs = 0;
        for (int i = 0; i < hist.length(); i++) {
            JSONObject h = hist.optJSONObject(i);
            if (h == null) continue;
            totalBytes += h.optLong("down") + h.optLong("up");
            totalSecs += h.optLong("secs");
        }
        LinearLayout all = card();
        all.addView(text("All time", 15, accent, true));
        LinearLayout nums = row();
        nums.setPadding(0, dp(10), 0, 0);
        nums.addView(stat(String.valueOf(hist.length()), "sessions"), new LinearLayout.LayoutParams(0, -2, 1f));
        nums.addView(stat(size(totalBytes), "data"), new LinearLayout.LayoutParams(0, -2, 1f));
        nums.addView(stat(shortTime(totalSecs), "time"), new LinearLayout.LayoutParams(0, -2, 1f));
        all.addView(nums);
        col.addView(all);

        LinearLayout head = row();
        head.setPadding(dp(4), dp(18), dp(4), dp(4));
        head.addView(text("History", 17, white, true), new LinearLayout.LayoutParams(0, -2, 1f));
        if (hist.length() > 0) {
            TextView clear = text("Clear", 13, 0xFFEF4444, true);
            tap(clear, () -> new AlertDialog.Builder(this)
                    .setTitle("Clear history?")
                    .setPositiveButton("Clear", (d, w) -> {
                        Store.clearHistory();
                        showTab(2);
                    })
                    .setNegativeButton("Cancel", null)
                    .show());
            head.addView(clear);
        }
        col.addView(head);

        if (hist.length() == 0) {
            TextView none = text("No sessions yet. Connect once and it'll show up here.", 13, muted, false);
            none.setPadding(dp(4), dp(6), dp(4), 0);
            col.addView(none);
        }
        SimpleDateFormat fmt = new SimpleDateFormat("MMM d, h:mm a", Locale.getDefault());
        for (int i = 0; i < hist.length(); i++) {
            JSONObject h = hist.optJSONObject(i);
            if (h == null) continue;
            LinearLayout c = card();
            LinearLayout r = row();
            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            left.addView(text(h.optString("server", "Server"), 15, white, true));
            left.addView(text(fmt.format(new Date(h.optLong("start"))), 12, muted, false));
            r.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout right = new LinearLayout(this);
            right.setOrientation(LinearLayout.VERTICAL);
            right.setGravity(Gravity.END);
            right.addView(text(size(h.optLong("down") + h.optLong("up")), 15, accent, true));
            right.addView(text(shortTime(h.optLong("secs")), 12, muted, false));
            r.addView(right);
            c.addView(r);
            col.addView(c);
        }
        updateLive();
        return scroll(col);
    }

    private View settingsPage() {
        LinearLayout col = column();
        col.addView(text("Settings", 26, white, true));
        col.addView(text("Make it yours", 13, muted, false));

        LinearLayout theme = card();
        theme.addView(text("Theme color", 15, white, true));
        LinearLayout dots = row();
        dots.setPadding(0, dp(12), 0, 0);
        for (int i = 0; i < Store.accents.length; i++) {
            final int idx = i;
            View dot = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(Store.accents[i]);
            if (i == Store.accentIndex()) g.setStroke(dp(3), white);
            dot.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(36), dp(36));
            lp.rightMargin = dp(12);
            dot.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                Store.setAccent(idx);
                accent = Store.accent();
                showTab(3);
            });
            dots.addView(dot, lp);
        }
        theme.addView(dots);
        col.addView(theme);

        LinearLayout dnsCard = card();
        dnsCard.addView(text("DNS & ad blocking", 15, white, true));
        TextView dnsHint = text("Pick AdGuard to block ads in apps and websites.", 12, muted, false);
        dnsHint.setPadding(0, dp(2), 0, dp(6));
        dnsCard.addView(dnsHint);
        String curDns = Store.dns();
        for (int i = 0; i < Store.dnsKeys.length; i++) {
            final String key = Store.dnsKeys[i];
            boolean on = key.equals(curDns);
            LinearLayout r = row();
            r.setPadding(0, dp(10), 0, dp(10));
            View radio = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            if (on) {
                g.setColor(accent);
                g.setStroke(dp(4), withAlpha(accent, 0.35f));
            } else {
                g.setColor(Color.TRANSPARENT);
                g.setStroke(dp(2), muted);
            }
            radio.setBackground(g);
            r.addView(radio, new LinearLayout.LayoutParams(dp(20), dp(20)));
            LinearLayout t = new LinearLayout(this);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setPadding(dp(14), 0, 0, 0);
            t.addView(text(Store.dnsNames[i], 15, white, on));
            t.addView(text(Store.dnsInfo[i], 12, muted, false));
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            r.setOnClickListener(v -> {
                Store.setDns(key);
                if (VpnApp.state == 2) Toast.makeText(this, "Reconnect to use the new DNS", Toast.LENGTH_SHORT).show();
                showTab(3);
            });
            dnsCard.addView(r);
        }
        col.addView(dnsCard);

        LinearLayout split = card();
        LinearLayout sr = row();
        LinearLayout st = new LinearLayout(this);
        st.setOrientation(LinearLayout.VERTICAL);
        st.addView(text("Split tunneling", 15, white, true));
        int count = Store.excluded().size();
        st.addView(text(count == 0 ? "All apps use the VPN" : count + " app" + (count == 1 ? "" : "s") + " skip the VPN", 12, muted, false));
        sr.addView(st, new LinearLayout.LayoutParams(0, -2, 1f));
        sr.addView(text("›", 26, muted, false));
        split.addView(sr);
        tap(split, this::appPicker);
        col.addView(split);

        LinearLayout auto = card();
        LinearLayout ar = row();
        LinearLayout at = new LinearLayout(this);
        at.setOrientation(LinearLayout.VERTICAL);
        at.addView(text("Auto-connect", 15, white, true));
        at.addView(text("Connect when you open the app", 12, muted, false));
        ar.addView(at, new LinearLayout.LayoutParams(0, -2, 1f));
        Switch sw = new Switch(this);
        sw.setChecked(Store.autoConnect());
        int[][] states = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(states, new int[]{accent, 0xFFB0B8C8}));
        sw.setTrackTintList(new ColorStateList(states, new int[]{withAlpha(accent, 0.5f), 0xFF3A4560}));
        sw.setOnCheckedChangeListener((v, on) -> Store.setAutoConnect(on));
        ar.addView(sw);
        auto.addView(ar);
        col.addView(auto);

        LinearLayout kill = card();
        LinearLayout kr = row();
        LinearLayout kt = new LinearLayout(this);
        kt.setOrientation(LinearLayout.VERTICAL);
        kt.addView(text("Kill switch & always-on", 15, white, true));
        TextView kd = text("Opens Android's VPN settings. Tap the gear next to Nova VPN and turn on Always-on VPN and Block connections without VPN.", 12, muted, false);
        kt.addView(kd);
        kr.addView(kt, new LinearLayout.LayoutParams(0, -2, 1f));
        kr.addView(text("›", 26, muted, false));
        kill.addView(kr);
        tap(kill, () -> {
            try {
                startActivity(new Intent(Settings.ACTION_VPN_SETTINGS));
            } catch (Exception e) {
                Toast.makeText(this, "Couldn't open VPN settings", Toast.LENGTH_SHORT).show();
            }
        });
        col.addView(kill);

        LinearLayout tile = card();
        tile.addView(text("Quick toggle", 15, white, true));
        tile.addView(text("Swipe down your notification bar, tap the pencil/edit button and drag the Nova VPN tile in. Then you can turn it on and off without opening the app.", 12, muted, false));
        col.addView(tile);

        TextView about = text("Nova VPN 2.0 · Powered by WireGuard", 12, muted, false);
        about.setGravity(Gravity.CENTER);
        about.setPadding(0, dp(18), 0, dp(10));
        col.addView(about, new LinearLayout.LayoutParams(-1, -2));

        return scroll(col);
    }

    private void appPicker() {
        Toast.makeText(this, "Loading apps...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            PackageManager pm = getPackageManager();
            Intent launcher = new Intent(Intent.ACTION_MAIN);
            launcher.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> found = pm.queryIntentActivities(launcher, 0);
            List<String[]> apps = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (ResolveInfo ri : found) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(getPackageName()) || !seen.add(pkg)) continue;
                apps.add(new String[]{ri.loadLabel(pm).toString(), pkg});
            }
            Collections.sort(apps, (x, y) -> x[0].compareToIgnoreCase(y[0]));
            runOnUiThread(() -> showPicker(apps));
        }).start();
    }

    private void showPicker(List<String[]> apps) {
        Set<String> chosen = Store.excluded();
        String[] labels = new String[apps.size()];
        boolean[] checked = new boolean[apps.size()];
        for (int i = 0; i < apps.size(); i++) {
            labels[i] = apps.get(i)[0];
            checked[i] = chosen.contains(apps.get(i)[1]);
        }
        new AlertDialog.Builder(this)
                .setTitle("Apps that skip the VPN")
                .setMultiChoiceItems(labels, checked, (d, w, on) -> checked[w] = on)
                .setPositiveButton("Save", (d, w) -> {
                    Set<String> out = new HashSet<>();
                    for (int i = 0; i < apps.size(); i++) if (checked[i]) out.add(apps.get(i)[1]);
                    Store.setExcluded(out);
                    if (VpnApp.state == 2) Toast.makeText(this, "Reconnect to apply", Toast.LENGTH_SHORT).show();
                    showTab(3);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void pickFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, pickCode);
    }

    private void pasteDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        EditText name = input("Server name (like USA 1)");
        EditText conf = input("[Interface]\nPrivateKey = ...\n\n[Peer]\n...");
        conf.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        conf.setMinLines(6);
        conf.setGravity(Gravity.TOP);
        box.addView(name);
        box.addView(conf);
        new AlertDialog.Builder(this)
                .setTitle("Paste WireGuard config")
                .setView(pad(box))
                .setPositiveButton("Save", (d, w) -> addServer(name.getText().toString().trim(), conf.getText().toString()))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void addServer(String name, String conf) {
        if (!Store.isValid(conf)) {
            Toast.makeText(this, "That config doesn't look right", Toast.LENGTH_LONG).show();
            return;
        }
        if (name.isEmpty()) name = "Server " + (Store.servers().length() + 1);
        try {
            Store.addServer(name, conf);
            Toast.makeText(this, "Server added", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't save server", Toast.LENGTH_SHORT).show();
        }
        showTab(tab);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == vpnCode) {
            if (resultCode == RESULT_OK) VpnApp.connect();
            else Toast.makeText(this, "You need to allow the VPN to connect", Toast.LENGTH_SHORT).show();
        } else if (requestCode == pickCode && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                String conf = read(getContentResolver().openInputStream(uri));
                addServer(fileName(uri), conf);
            } catch (Exception e) {
                Toast.makeText(this, "Couldn't read that file", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private String fileName(Uri uri) {
        String name = "";
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int col = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (col >= 0) name = c.getString(col);
            }
        } catch (Exception ignored) {
        }
        if (name == null) name = "";
        if (name.toLowerCase().endsWith(".conf")) name = name.substring(0, name.length() - 5);
        return name.replace('_', ' ').replace('-', ' ').trim();
    }

    private String read(InputStream in) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
        }
        return sb.toString();
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private int withAlpha(int color, float a) {
        return Color.argb((int) (a * 255), Color.red(color), Color.green(color), Color.blue(color));
    }

    private GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(r));
        return g;
    }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return t;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20), dp(22), dp(20), dp(24));
        return l;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(card, 20));
        l.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(12);
        l.setLayoutParams(lp);
        return l;
    }

    private LinearLayout miniCard() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(card, 20));
        l.setPadding(dp(16), dp(14), dp(16), dp(14));
        return l;
    }

    private LinearLayout stat(String big, String small) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        l.addView(text(big, 18, white, true));
        l.addView(text(small, 12, muted, false));
        return l;
    }

    private TextView bigButton(String label, boolean filled) {
        TextView t = text(label, 15, filled ? 0xFF0B0F1A : white, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(filled ? accent : card2, 16));
        return t;
    }

    private void tap(View v, Runnable action) {
        v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), null, round(Color.WHITE, 20)));
        v.setOnClickListener(x -> {
            x.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            action.run();
        });
    }

    private ScrollView scroll(View inner) {
        ScrollView s = new ScrollView(this);
        s.setVerticalScrollBarEnabled(false);
        s.setOverScrollMode(View.OVER_SCROLL_NEVER);
        s.addView(inner, new ViewGroup.LayoutParams(-1, -2));
        return s;
    }

    private EditText input(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(false);
        return e;
    }

    private View pad(View v) {
        FrameLayout f = new FrameLayout(this);
        f.setPadding(dp(20), dp(8), dp(20), 0);
        f.addView(v);
        return f;
    }

    private String size(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return String.format(Locale.US, "%.1f KB", b / 1024f);
        if (b < 1024L * 1024 * 1024) return String.format(Locale.US, "%.1f MB", b / 1048576f);
        return String.format(Locale.US, "%.2f GB", b / 1073741824f);
    }

    private String clock(long secs) {
        return String.format(Locale.US, "%02d:%02d:%02d", secs / 3600, (secs / 60) % 60, secs % 60);
    }

    private String shortTime(long secs) {
        if (secs < 60) return secs + "s";
        if (secs < 3600) return (secs / 60) + "m";
        return (secs / 3600) + "h " + ((secs / 60) % 60) + "m";
    }
}
