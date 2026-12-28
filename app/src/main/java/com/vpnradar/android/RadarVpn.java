package com.vpnradar.android;

import android.content.Context;
import com.wireguard.android.backend.GoBackend;
import com.wireguard.android.backend.Tunnel;
import com.wireguard.config.Config;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class RadarVpn {
    private static RadarVpn instance;
    final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final GoBackend backend;
    final ProfileStore store;
    final Tunnel tunnel = new Tunnel() {
        public String getName() { return "VPNRadar"; }
        public void onStateChange(State state) {}
    };
    private RadarVpn(Context context) {
        backend = new GoBackend(context.getApplicationContext());
        store = new ProfileStore(context.getApplicationContext());
    }
    static synchronized RadarVpn get(Context context) {
        if (instance == null) instance = new RadarVpn(context);
        return instance;
    }
    boolean isUp() throws Exception {
        return backend.getState(tunnel) == Tunnel.State.UP;
    }
    void connect() throws Exception {
        Config config = Profiles.parse(store.load());
        if (backend.setState(tunnel, Tunnel.State.UP, config) != Tunnel.State.UP)
            throw new IllegalStateException("Tunnel did not start");
    }
    void disconnect() throws Exception {
        backend.setState(tunnel, Tunnel.State.DOWN, null);
    }
}
