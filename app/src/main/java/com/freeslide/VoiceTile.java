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
        // A tile can be the first thing that runs after the process starts, with no screen and no
        // service before it. Everything else that touches settings does this at its own entry point;
        // without it the tile's own update and the session behind it read settings that were never
        // loaded, which is a null pointer rather than a session.
        Prefs.init(this);
        update();
    }

    @Override
    public void onClick() {
        Prefs.init(this);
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
            t.setLabel(Live.active ? "Freeslide voice on" : "Freeslide voice");
            t.setIcon(Icon.createWithResource(this, R.drawable.ic_launcher_foreground));
            t.updateTile();
        } catch (Throwable ignored) {
        }
    }
}
