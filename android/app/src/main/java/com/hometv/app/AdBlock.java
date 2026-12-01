package com.hometv.app;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 광고 서버 차단 목록. 기본 목록(assets/adhosts.txt)에 StevenBlack/hosts(MIT, 광고·악성 도메인)를 일주일마다 내려받아 더한다.
 * 목록에 있는 도메인과 그 하위 도메인으로 가는 요청을 막는다. WebView 요청 스레드에서 읽으므로 집합은 통째로 바꿔 끼운다.
 */
final class AdBlock {
    private static final String LIST_URL = "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts";
    private static final long MAX_AGE_MS = 7L * 24 * 3600 * 1000;
    private static final int MAX_BYTES = 8 * 1024 * 1024;

    private final Context ctx;
    private volatile Set<String> hosts = Collections.emptySet();

    AdBlock(Context context) {
        ctx = context.getApplicationContext();
    }

    int size() {
        return hosts.size();
    }

    /** 앱 시작 때 한 번: 기본 목록 + 저장된 큰 목록을 읽고, 오래됐으면 새로 받는다(백그라운드). */
    void load() {
        new Thread(() -> {
            Set<String> set = new HashSet<>();
            try (InputStream in = ctx.getAssets().open("adhosts.txt")) {
                read(in, set);
            } catch (Exception ignored) {
            }
            File cache = new File(ctx.getFilesDir(), "adhosts-cache.txt");
            if (cache.exists()) {
                try (InputStream in = new java.io.FileInputStream(cache)) {
                    read(in, set);
                } catch (Exception ignored) {
                }
            }
            hosts = set;
            if (!cache.exists() || System.currentTimeMillis() - cache.lastModified() > MAX_AGE_MS) {
                if (download(cache)) {
                    Set<String> fresh = new HashSet<>(set);
                    try (InputStream in = new java.io.FileInputStream(cache)) {
                        read(in, fresh);
                        hosts = fresh;
                    } catch (Exception ignored) {
                    }
                }
            }
        }, "adblock-list").start();
    }

    boolean blocked(String host) {
        if (host == null || host.isEmpty()) return false;
        Set<String> set = hosts;
        if (set.isEmpty()) return false;
        String h = host.toLowerCase(Locale.ROOT);
        while (true) {
            if (set.contains(h)) return true;
            int dot = h.indexOf('.');
            if (dot < 0) return false;
            h = h.substring(dot + 1);
            if (h.indexOf('.') < 0) return false; // "com" 같은 최상위 도메인만 남으면 끝
        }
    }

    /** "도메인" 또는 hosts 형식("0.0.0.0 도메인") 줄을 읽는다. */
    private static void read(InputStream in, Set<String> out) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while ((line = r.readLine()) != null) {
            int hash = line.indexOf('#');
            if (hash >= 0) line = line.substring(0, hash);
            line = line.trim();
            if (line.isEmpty()) continue;
            String[] parts = line.split("\\s+");
            String d = parts.length >= 2 ? parts[1] : parts[0];
            d = d.toLowerCase(Locale.ROOT);
            if (d.indexOf('.') < 0 || d.equals("0.0.0.0") || d.startsWith("localhost") || d.endsWith(".localdomain")) continue;
            out.add(d);
        }
    }

    private static boolean download(File dest) {
        File tmp = new File(dest.getPath() + ".part");
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(LIST_URL).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setRequestProperty("User-Agent", "HomeTV-Android");
            if (c.getResponseCode() != 200) return false;
            int total = 0;
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > MAX_BYTES) return false;
                    out.write(buf, 0, n);
                }
            }
            return total > 10000 && tmp.renameTo(dest);
        } catch (Exception e) {
            return false;
        } finally {
            if (c != null) c.disconnect();
            if (tmp.exists()) //noinspection ResultOfMethodCallIgnored
                tmp.delete();
        }
    }
}
