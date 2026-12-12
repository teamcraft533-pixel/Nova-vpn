package com.nova.vpn;

import android.content.SharedPreferences;

import com.wireguard.config.Config;
import com.wireguard.config.InetEndpoint;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

public class Store {

    static final String[] dnsKeys = {"auto", "cloudflare", "adguard", "google", "quad9", "family"};
    static final String[] dnsNames = {"Server default", "Cloudflare", "AdGuard", "Google", "Quad9", "Family Safe"};
    static final String[] dnsInfo = {
            "Use whatever your server says",
            "Fast and private (1.1.1.1)",
            "Blocks ads and trackers",
            "Google Public DNS (8.8.8.8)",
            "Blocks bad and scam sites",
            "Blocks adult and bad sites"
    };
    static final String[] dnsValues = {
            null,
            "1.1.1.1, 1.0.0.1",
            "94.140.14.14, 94.140.15.15",
            "8.8.8.8, 8.8.4.4",
            "9.9.9.9, 149.112.112.112",
            "1.1.1.3, 1.0.0.3"
    };

    static final int[] accents = {0xFF2ECC71, 0xFF3B82F6, 0xFF8B5CF6, 0xFFEC4899, 0xFFF59E0B, 0xFF14B8A6};

    static SharedPreferences prefs() {
        return VpnApp.app.getSharedPreferences("nova", 0);
    }

    static JSONArray servers() {
        SharedPreferences p = prefs();
        JSONArray list;
        try {
            list = new JSONArray(p.getString("servers", "[]"));
        } catch (Exception e) {
            list = new JSONArray();
        }
        String old = p.getString("config", null);
        if (list.length() == 0 && old != null) {
            try {
                JSONObject s = new JSONObject();
                s.put("name", "My Server");
                s.put("conf", old);
                list.put(s);
                p.edit().putString("servers", list.toString()).remove("config").apply();
            } catch (Exception ignored) {
            }
        }
        return list;
    }

    static void saveServers(JSONArray list) {
        prefs().edit().putString("servers", list.toString()).apply();
    }

    static void addServer(String name, String conf) throws Exception {
        JSONArray list = servers();
        JSONObject s = new JSONObject();
        s.put("name", name);
        s.put("conf", conf);
        list.put(s);
        saveServers(list);
        setSelected(list.length() - 1);
    }

    static void removeServer(int i) {
        JSONArray list = servers();
        list.remove(i);
        saveServers(list);
        int sel = selected();
        if (sel >= list.length()) setSelected(Math.max(0, list.length() - 1));
        else if (sel > i) setSelected(sel - 1);
    }

    static int selected() {
        return prefs().getInt("selected", 0);
    }

    static void setSelected(int i) {
        prefs().edit().putInt("selected", i).apply();
    }

    static JSONObject current() {
        JSONArray list = servers();
        if (list.length() == 0) return null;
        int i = selected();
        if (i < 0 || i >= list.length()) i = 0;
        return list.optJSONObject(i);
    }

    static boolean isValid(String conf) {
        try {
            Config.parse(new ByteArrayInputStream(conf.getBytes(StandardCharsets.UTF_8)));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static String hostOf(String conf) {
        try {
            Config cfg = Config.parse(new ByteArrayInputStream(conf.getBytes(StandardCharsets.UTF_8)));
            if (!cfg.getPeers().isEmpty()) {
                Optional<InetEndpoint> ep = cfg.getPeers().get(0).getEndpoint();
                if (ep.isPresent()) return ep.get().getHost();
            }
        } catch (Exception ignored) {
        }
        return "Unknown host";
    }

    static String dns() {
        return prefs().getString("dns", "auto");
    }

    static void setDns(String key) {
        prefs().edit().putString("dns", key).apply();
    }

    static Set<String> excluded() {
        return new HashSet<>(prefs().getStringSet("excluded", new HashSet<>()));
    }

    static void setExcluded(Set<String> apps) {
        prefs().edit().putStringSet("excluded", new HashSet<>(apps)).apply();
    }

    static int accent() {
        int i = prefs().getInt("accent", 0);
        if (i < 0 || i >= accents.length) i = 0;
        return accents[i];
    }

    static int accentIndex() {
        return prefs().getInt("accent", 0);
    }

    static void setAccent(int i) {
        prefs().edit().putInt("accent", i).apply();
    }

    static boolean autoConnect() {
        return prefs().getBoolean("auto", false);
    }

    static void setAutoConnect(boolean on) {
        prefs().edit().putBoolean("auto", on).apply();
    }

    static JSONArray history() {
        try {
            return new JSONArray(prefs().getString("history", "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    static void addHistory(JSONObject item) {
        JSONArray old = history();
        JSONArray list = new JSONArray();
        list.put(item);
        for (int i = 0; i < old.length() && list.length() < 40; i++) list.put(old.opt(i));
        prefs().edit().putString("history", list.toString()).apply();
    }

    static void clearHistory() {
        prefs().edit().remove("history").apply();
    }

    static String buildConfig() throws Exception {
        JSONObject server = current();
        if (server == null) throw new Exception("no server");
        String conf = server.getString("conf");

        String dnsVal = null;
        String key = dns();
        for (int i = 0; i < dnsKeys.length; i++) {
            if (dnsKeys[i].equals(key)) dnsVal = dnsValues[i];
        }
        Set<String> skip = excluded();

        StringBuilder out = new StringBuilder();
        boolean inInterface = false;
        for (String line : conf.split("\n")) {
            String t = line.trim();
            if (t.startsWith("[")) {
                inInterface = t.equalsIgnoreCase("[Interface]");
                out.append(t).append('\n');
                if (inInterface) {
                    if (dnsVal != null) out.append("DNS = ").append(dnsVal).append('\n');
                    if (!skip.isEmpty()) out.append("ExcludedApplications = ").append(String.join(", ", skip)).append('\n');
                }
                continue;
            }
            if (inInterface && t.contains("=")) {
                String k = t.substring(0, t.indexOf('=')).trim().toLowerCase();
                if (dnsVal != null && k.equals("dns")) continue;
                if (!skip.isEmpty() && (k.equals("excludedapplications") || k.equals("includedapplications"))) continue;
            }
            out.append(line).append('\n');
        }
        return out.toString();
    }
}
