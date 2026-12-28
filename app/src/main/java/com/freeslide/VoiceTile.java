package com.freeslide;

import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/**
 * The reliable way to start voice without hunting for the app: a Quick Settings tile. Tapping it
 * opens or closes the live session, and the tile shows which state it is in.
 */
public class VoiceTile extends TileService {

    @Override
    public void onStartListening() {
        update();
    }

    @Override
    public void onClick() {
        if (Live.active) {
            Live.stop();
        } else {
            Live.start(this);
        }
        update();
    }

    private void update() {
        try {
            Tile t = getQsTile();
            if (t == null) return;
            t.setState(Live.active ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
            t.setLabel(Live.active ? "Voice on" : "Voice");
            t.setIcon(Icon.createWithResource(this, R.drawable.ic_launcher_foreground));
            t.updateTile();
        } catch (Throwable ignored) {
        }
    }
}
