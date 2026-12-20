package com.bipin.phantomtor;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.io.*;
import java.net.*;

public class MainActivity extends Activity {
    private static final String[][] COUNTRIES = {
        {"AUTO", "Fastest Auto", "🌐"},
        {"US", "United States", "🇺🇸"},
        {"JP", "Japan", "🇯🇵"},
        {"DE", "Germany", "🇩🇪"},
        {"GB", "United Kingdom", "🇬🇧"},
        {"CA", "Canada", "🇨🇦"},
        {"SG", "Singapore", "🇸🇬"},
        {"NL", "Netherlands", "🇳🇱"},
        {"FR", "France", "🇫🇷"}
    };

    private String selectedCode = "AUTO";
    private TextView stTxt, ipTxt, locTxt, btnTxt, logTxt;
    private LinearLayout countryBox;
    private Handler ui = new Handler(Looper.getMainLooper());
    private boolean lastBoot = false;
    private Runnable tick = new Runnable() {
        public void run() {
            refreshUi();
            if (TorVpnService.isBootstrapped && !lastBoot) {
                lastBoot = true;
                checkIp(true);
            } else if (!TorVpnService.isBootstrapped) {
                lastBoot = false;
            }
            ui.postDelayed(this, 1000);
        }
    };

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private GradientDrawable card(int bg, int stroke, int rad) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg); d.setCornerRadius(dp(rad));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(Color.BLACK);
            getWindow().setNavigationBarColor(Color.BLACK);
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        root.setPadding(dp(16), dp(20), dp(16), dp(12));

        // Header
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("◈ PHANTOM TOR VPN");
        title.setTextColor(Color.WHITE); title.setTextSize(19); title.setTypeface(null, Typeface.BOLD);
        hdr.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView ipBtn = new TextView(this);
        ipBtn.setText("↻ CHECK IP");
        ipBtn.setTextColor(0xFF00E5FF); ipBtn.setTextSize(11); ipBtn.setTypeface(null, Typeface.BOLD);
        ipBtn.setBackground(card(0xFF0E0E14, 0xFF00E5FF, 16));
        ipBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
        ipBtn.setOnClickListener(v -> checkIp(TorVpnService.isBootstrapped));
        hdr.addView(ipBtn);
        root.addView(hdr);

        // Status & IP Card
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(card(0xFF0E0E14, 0xFF222230, 16));
        hero.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(12);
        root.addView(hero, hlp);

        stTxt = new TextView(this);
        stTxt.setTextSize(13); stTxt.setTypeface(null, Typeface.BOLD);
        hero.addView(stTxt);

        ipTxt = new TextView(this);
        ipTxt.setText("IP: Checking...");
        ipTxt.setTextColor(0xFF00FFA5); ipTxt.setTextSize(18); ipTxt.setTypeface(null, Typeface.BOLD);
        hero.addView(ipTxt);

        locTxt = new TextView(this);
        locTxt.setText("Location: ..."); locTxt.setTextColor(0xFFCCCCCC); locTxt.setTextSize(12);
        hero.addView(locTxt);

        btnTxt = new TextView(this);
        btnTxt.setTextColor(Color.BLACK); btnTxt.setTextSize(14); btnTxt.setTypeface(null, Typeface.BOLD);
        btnTxt.setGravity(Gravity.CENTER);
        btnTxt.setPadding(dp(18), dp(13), dp(18), dp(13));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.topMargin = dp(12);
        hero.addView(btnTxt, blp);
        btnTxt.setOnClickListener(v -> toggleVpn());

        // Country Selector
        TextView ch = new TextView(this);
        ch.setText("SELECT EXIT COUNTRY");
        ch.setTextColor(0xFF8E8E9A); ch.setTextSize(11); ch.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(14); clp.bottomMargin = dp(6);
        root.addView(ch, clp);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        countryBox = new LinearLayout(this);
        countryBox.setOrientation(LinearLayout.HORIZONTAL);
        hsv.addView(countryBox);
        root.addView(hsv);
        renderCountries();

        // Live Tor Logs
        TextView lh = new TextView(this);
        lh.setText("LIVE TOR ENGINE LOGS");
        lh.setTextColor(0xFF8E8E9A); lh.setTextSize(11); lh.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams lhlp = new LinearLayout.LayoutParams(-1, -2);
        lhlp.topMargin = dp(14); lhlp.bottomMargin = dp(6);
        root.addView(lh, lhlp);

        ScrollView sv = new ScrollView(this);
        sv.setBackground(card(0xFF0E0E14, 0xFF222230, 14));
        sv.setPadding(dp(12), dp(10), dp(12), dp(10));
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        logTxt = new TextView(this);
        logTxt.setTextColor(0xFFCCCCCC); logTxt.setTextSize(11); logTxt.setTypeface(Typeface.MONOSPACE);
        sv.addView(logTxt);

        // Developer Badge
        TextView dev = new TextView(this);
        dev.setText("◈  Crafted by Bipin Kumar");
        dev.setTextColor(0xFF9AA0B4); dev.setTextSize(11); dev.setTypeface(null, Typeface.BOLD);
        dev.setGravity(Gravity.CENTER);
        dev.setBackground(card(0xFF0E0E14, 0xFF1E293B, 20));
        dev.setPadding(dp(14), dp(6), dp(14), dp(6));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-2, -2);
        dlp.gravity = Gravity.CENTER_HORIZONTAL; dlp.topMargin = dp(8);
        root.addView(dev, dlp);

        setContentView(root);
        refreshUi();
        checkIp(false);
    }

    private void renderCountries() {
        countryBox.removeAllViews();
        for (final String[] c : COUNTRIES) {
            boolean sel = c[0].equals(selectedCode);
            TextView tv = new TextView(this);
            tv.setText(c[2] + " " + c[1]);
            tv.setTextColor(sel ? Color.BLACK : Color.WHITE);
            tv.setTextSize(12); tv.setTypeface(null, Typeface.BOLD);
            tv.setBackground(card(sel ? 0xFF00E5FF : 0xFF0E0E14, sel ? 0 : 0xFF222230, 16));
            tv.setPadding(dp(12), dp(8), dp(12), dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(8);
            tv.setOnClickListener(v -> {
                selectedCode = c[0];
                renderCountries();
            });
            countryBox.addView(tv, lp);
        }
    }

    private void toggleVpn() {
        if (TorVpnService.isRunning) {
            Intent i = new Intent(this, TorVpnService.class);
            i.setAction("STOP");
            startService(i);
            ui.postDelayed(() -> checkIp(false), 1200);
        } else {
            Intent i = VpnService.prepare(this);
            if (i != null) startActivityForResult(i, 99);
            else onActivityResult(99, RESULT_OK, null);
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 99 && res == RESULT_OK) {
            Intent i = new Intent(this, TorVpnService.class);
            i.putExtra("country", selectedCode);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
        }
    }

    private void checkIp(final boolean viaTor) {
        ipTxt.setText("IP: Checking...");
        new Thread(() -> {
            try {
                URL u = new URL("http://ip-api.com/json/?fields=query,country,city");
                HttpURLConnection c;
                if (viaTor) {
                    Proxy p = new Proxy(Proxy.Type.SOCKS, new InetSocketAddress("127.0.0.1", 9050));
                    c = (HttpURLConnection) u.openConnection(p);
                } else {
                    c = (HttpURLConnection) u.openConnection();
                }
                c.setConnectTimeout(10000); c.setReadTimeout(10000);
                BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream()));
                StringBuilder sb = new StringBuilder(); String ln;
                while ((ln = br.readLine()) != null) sb.append(ln);
                br.close();
                JSONObject j = new JSONObject(sb.toString());
                final String ip = j.optString("query", "Unknown");
                final String loc = j.optString("country", "Unknown") + ", " + j.optString("city", "");
                ui.post(() -> {
                    ipTxt.setText("IP: " + ip + (viaTor ? " (TOR)" : ""));
                    locTxt.setText("Location: " + loc);
                });
            } catch (Throwable e) {
                ui.post(() -> ipTxt.setText("IP: Retry needed"));
            }
        }).start();
    }

    private void refreshUi() {
        boolean on = TorVpnService.isRunning;
        stTxt.setText("● " + TorVpnService.statusText);
        stTxt.setTextColor(TorVpnService.isBootstrapped ? 0xFF00FFA5 : (on ? 0xFFA855F7 : 0xFFFF4D6D));
        btnTxt.setText(on ? "DISCONNECT TOR VPN" : "CONNECT TOR VPN");
        btnTxt.setBackground(card(on ? 0xFFFF4D6D : 0xFFA855F7, 0, 22));
        StringBuilder sb = new StringBuilder();
        synchronized (TorVpnService.logs) {
            for (String s : TorVpnService.logs) sb.append(s).append("\n");
        }
        logTxt.setText(sb.length() > 0 ? sb.toString() : "Select any country above & tap CONNECT TOR VPN...");
    }

    @Override protected void onResume() { super.onResume(); ui.post(tick); }
    @Override protected void onPause() { super.onPause(); ui.removeCallbacks(tick); }
}
