package com.bipin.phantomtor;
import android.app.*;
import android.content.*;
import android.net.VpnService;
import android.os.*;
import java.io.*;
import java.util.*;

public class TorVpnService extends VpnService {
    public static volatile boolean isRunning = false;
    public static volatile boolean isBootstrapped = false;
    public static volatile String currentCountry = "AUTO";
    public static volatile String statusText = "DISCONNECTED";
    public static final List<String> logs = Collections.synchronizedList(new ArrayList<String>());

    private ParcelFileDescriptor vpnIface;
    private java.lang.Process torProc, t2sProc;

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "STOP".equals(intent.getAction())) {
            stopAll();
            stopSelf();
            return START_NOT_STICKY;
        }
        String cc = intent != null ? intent.getStringExtra("country") : "AUTO";
        if (cc == null) cc = "AUTO";
        currentCountry = cc;
        startFore();
        if (isRunning) stopAll();
        isRunning = true;
        isBootstrapped = false;
        statusText = "CONNECTING TOR...";
        new Thread(this::startEngine).start();
        return START_STICKY;
    }

    private void startFore() {
        try {
            String chId = "phantom_tor";
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26 && nm != null) {
                nm.createNotificationChannel(new NotificationChannel(chId, "PhantomTor VPN", NotificationManager.IMPORTANCE_LOW));
            }
            Intent i = new Intent(this, MainActivity.class);
            int pf = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
            PendingIntent pi = PendingIntent.getActivity(this, 0, i, pf);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, chId) : new Notification.Builder(this);
            b.setContentTitle("PhantomTor VPN Active")
             .setContentText("Exit Node: " + currentCountry)
             .setSmallIcon(R.drawable.ic_launcher)
             .setContentIntent(pi)
             .setOngoing(true);
            startForeground(202, b.build());
        } catch (Throwable ignored) {}
    }

    private void startEngine() {
        try {
            String libDir = getApplicationInfo().nativeLibraryDir;
            File torBin = new File(libDir, "libtor.so");
            File t2sBin = new File(libDir, "libtun2socks.so");
            File dataDir = new File(getFilesDir(), "tordata");
            if (!dataDir.exists()) dataDir.mkdirs();

            File torrc = new File(getFilesDir(), "torrc");
            StringBuilder cfg = new StringBuilder();
            cfg.append("DataDirectory ").append(dataDir.getAbsolutePath()).append("\n");
            cfg.append("SocksPort 127.0.0.1:9050\n");
            cfg.append("DNSPort 127.0.0.1:5400\n");
            cfg.append("AutomapHostsOnResolve 1\n");
            if (!"AUTO".equals(currentCountry)) {
                cfg.append("ExitNodes {").append(currentCountry.toLowerCase(Locale.US)).append("}\n");
                cfg.append("StrictNodes 1\n");
            }
            try (FileWriter fw = new FileWriter(torrc)) { fw.write(cfg.toString()); }

            addLog("Starting Tor Core (" + currentCountry + ")...");
            ProcessBuilder pb = new ProcessBuilder(torBin.getAbsolutePath(), "-f", torrc.getAbsolutePath());
            pb.redirectErrorStream(true);
            torProc = pb.start();

            BufferedReader br = new BufferedReader(new InputStreamReader(torProc.getInputStream()));
            String line;
            while (isRunning && (line = br.readLine()) != null) {
                if (line.contains("Bootstrapped")) {
                    int idx = line.indexOf("Bootstrapped");
                    String shortMsg = line.substring(idx);
                    addLog(shortMsg);
                    statusText = shortMsg.length() > 28 ? shortMsg.substring(0, 28) : shortMsg;
                    if (line.contains("Bootstrapped 100%")) {
                        isBootstrapped = true;
                        statusText = "CONNECTED (" + currentCountry + ")";
                        startVpnTunnel(t2sBin);
                    }
                }
            }
        } catch (Throwable e) {
            addLog("ERR: " + e.getMessage());
            statusText = "ERROR";
            isRunning = false;
        }
    }

    private void startVpnTunnel(File t2sBin) {
        try {
            Builder b = new Builder();
            b.setSession("PhantomTor VPN");
            b.addAddress("10.10.0.2", 24);
            b.addRoute("0.0.0.0", 0);
            b.addDnsServer("1.1.1.1");
            b.setMtu(1500);
            try { b.addDisallowedApplication(getPackageName()); } catch (Throwable ignored) {}
            vpnIface = b.establish();
            if (vpnIface == null) { addLog("VPN permission failed"); return; }
            int fd = vpnIface.getFd();
            addLog("VPN Tunnel ON (fd=" + fd + ")");
            if (t2sBin.exists()) {
                ProcessBuilder pb = new ProcessBuilder(
                    t2sBin.getAbsolutePath(),
                    "-device", "fd://" + fd,
                    "-proxy", "socks5://127.0.0.1:9050"
                );
                pb.redirectErrorStream(true);
                t2sProc = pb.start();
                addLog("System-wide Tor routing active!");
            }
        } catch (Throwable e) {
            addLog("TUN ERR: " + e.getMessage());
        }
    }

    private void addLog(String m) {
        logs.add(0, m);
        if (logs.size() > 50) logs.remove(logs.size() - 1);
    }

    private void stopAll() {
        isRunning = false;
        isBootstrapped = false;
        statusText = "DISCONNECTED";
        try { if (t2sProc != null) { t2sProc.destroy(); t2sProc = null; } } catch (Throwable ignored) {}
        try { if (torProc != null) { torProc.destroy(); torProc = null; } } catch (Throwable ignored) {}
        try { if (vpnIface != null) { vpnIface.close(); vpnIface = null; } } catch (Throwable ignored) {}
        addLog("VPN Stopped.");
    }

    @Override public void onDestroy() { stopAll(); super.onDestroy(); }
}
