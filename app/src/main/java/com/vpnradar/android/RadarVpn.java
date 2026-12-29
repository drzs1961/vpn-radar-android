package com.vpnradar.android;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.VpnService;
import android.os.SystemClock;
import com.wireguard.android.backend.GoBackend;
import com.wireguard.android.backend.Statistics;
import com.wireguard.android.backend.Tunnel;
import com.wireguard.config.Config;
import com.wireguard.crypto.Key;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

final class RadarVpn {
    private static RadarVpn instance;
    final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private final GoBackend backend;
    final ProfileStore store;
    private final Context context;
    private boolean wanted, verified;
    private int failures;
    private long started, retryAt, lastRx, lastRxAt;
    volatile ConnectionHealth.State health = ConnectionHealth.State.OFF;
    volatile long rxRate, txRate;
    private long lastTx, sampled;
    private volatile boolean foreground;
    final Tunnel tunnel = new Tunnel() {
        public String getName() { return "VPNRadar"; }
        public void onStateChange(State state) {}
    };
    private RadarVpn(Context context) {
        this.context = context.getApplicationContext();
        backend = new GoBackend(this.context);
        store = new ProfileStore(this.context);
        worker.scheduleWithFixedDelay(this::monitor, 0, 3, TimeUnit.SECONDS);
    }
    static synchronized RadarVpn get(Context context) {
        if (instance == null) instance = new RadarVpn(context);
        return instance;
    }
    void foreground(boolean visible) { foreground = visible; }
    boolean isUp() throws Exception { return backend.getState(tunnel) == Tunnel.State.UP; }
    private void startTunnel() throws Exception {
        Config config = Profiles.parse(store.load());
        if (backend.setState(tunnel, Tunnel.State.UP, config) != Tunnel.State.UP)
            throw new IllegalStateException("Tunnel did not start");
        started = SystemClock.elapsedRealtime();
        lastRxAt = 0; lastRx = 0; lastTx = 0; sampled = 0;
    }
    void connect() throws Exception {
        wanted = true; verified = false; failures = 0;
        health = ConnectionHealth.State.CONNECTING;
        try { startTunnel(); }
        catch (Exception e) {
            health = ConnectionHealth.State.LOST;
            retryAt = SystemClock.elapsedRealtime() + ConnectionHealth.retryDelay(failures++);
            throw e;
        }
    }
    void disconnect() throws Exception {
        wanted = false;
        backend.setState(tunnel, Tunnel.State.DOWN, null);
        health = ConnectionHealth.State.OFF;
        rxRate = txRate = 0; failures = 0; verified = false;
    }
    private boolean underlyingNetwork() {
        ConnectivityManager manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        for (Network n : manager.getAllNetworks()) {
            NetworkCapabilities c = manager.getNetworkCapabilities(n);
            if (c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) return true;
        }
        return false;
    }
    private void monitor() {
        try {
            long now = SystemClock.elapsedRealtime();
            boolean up = isUp();
            if (!wanted && !up) { health = ConnectionHealth.State.OFF; return; }
            // Never reopen a tunnel after consent has been revoked, or start a new VPN from background.
            if (!up) {
                rxRate = txRate = 0;
                health = ConnectionHealth.State.LOST;
                if (VpnService.prepare(context) != null) return;
                if (wanted && foreground && now >= retryAt && underlyingNetwork()) {
                    health = ConnectionHealth.State.CONNECTING;
                    try { startTunnel(); failures = 0; verified = false; }
                    catch (Exception e) { health = ConnectionHealth.State.LOST; }
                    retryAt = now + ConnectionHealth.retryDelay(failures++);
                }
                return;
            }
            Statistics stats = backend.getStatistics(tunnel);
            long rx = stats.totalRx(), tx = stats.totalTx();
            if (sampled > 0 && now > sampled) {
                rxRate = Math.max(0, rx - lastRx) * 1000 / (now - sampled);
                txRate = Math.max(0, tx - lastTx) * 1000 / (now - sampled);
            }
            if (rx > lastRx) lastRxAt = now;
            lastRx = rx; lastTx = tx; sampled = now;
            boolean peer = lastRxAt > 0 && now - lastRxAt < 40000;
            for (Key key : stats.peers()) {
                Statistics.PeerStats s = stats.peer(key);
                if (s != null) {
                    long age = System.currentTimeMillis() - s.latestHandshakeEpochMillis();
                    peer |= s.latestHandshakeEpochMillis() > 0 && age >= 0 && age < 180000;
                }
            }
            boolean network = underlyingNetwork();
            health = ConnectionHealth.assess(wanted, up, peer && network, now - started, verified);
            if (health == ConnectionHealth.State.CONNECTED) { verified = true; failures = 0; }
            // WireGuard handles roaming/re-handshakes itself. Do not drop a live TUN on a stale handshake:
            // doing so could expose traffic on the underlying connection.
        } catch (Exception ignored) {
            if (wanted) health = ConnectionHealth.State.LOST;
            rxRate = txRate = 0;
        }
    }
}
