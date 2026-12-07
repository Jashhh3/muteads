package com.muteads.local;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.VpnService;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile for instant 1-tap Pause/Resume before opening Banking or Gov apps. */
public class MuteAdsTileService extends TileService {
    public static void refreshTile(Context ctx) {
        try {
            requestListeningState(ctx, new ComponentName(ctx, MuteAdsTileService.class));
        } catch (Throwable ignored) {}
    }

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        if (MuteAdsVpnService.isRunning.get()) {
            Intent stop = new Intent(this, MuteAdsVpnService.class);
            stop.setAction(MuteAdsVpnService.ACTION_STOP);
            startService(stop);
        } else {
            if (VpnService.prepare(this) != null) {
                Intent ui = new Intent(this, MainActivity.class);
                ui.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivityAndCollapse(ui);
                return;
            }
            if (BlockRules.getProtectedApps(this).isEmpty() && !BlockRules.isAllAppsMode(this)) {
                Intent ui = new Intent(this, MainActivity.class);
                ui.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivityAndCollapse(ui);
                return;
            }
            Intent start = new Intent(this, MuteAdsVpnService.class);
            start.setAction(MuteAdsVpnService.ACTION_START);
            startForegroundService(start);
        }
        updateTile();
    }

    private void updateTile() {
        Tile tile = getQsTile();
        if (tile == null) return;
        boolean running = MuteAdsVpnService.isRunning.get();
        boolean paused = MuteAdsVpnService.isPausedForSensitive.get();
        if (running) {
            tile.setState(Tile.STATE_ACTIVE);
            tile.setLabel("MuteAds On");
            tile.setSubtitle(BlockRules.getProtectedApps(this).size() + " protected");
        } else if (paused) {
            tile.setState(Tile.STATE_INACTIVE);
            tile.setLabel("MuteAds Paused");
            tile.setSubtitle("Bank/Gov safe");
        } else {
            tile.setState(Tile.STATE_INACTIVE);
            tile.setLabel("MuteAds Off");
            tile.setSubtitle("Tap to enable");
        }
        tile.updateTile();
    }
}
