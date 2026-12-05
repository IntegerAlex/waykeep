package com.waykeep.app.ui.trackmap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase;

/**
 * The HOT basemap must stay a distinct cache key (tile caches are keyed by source name,
 * so two styles sharing a name would mix tiles) and must point at the verified OSM France
 * /hot/ endpoints with OSM attribution.
 */
public class HotTileSourceTest {

    @Test
    public void hotSourceHasItsOwnCacheKey() {
        OnlineTileSourceBase hot = TrackMapFragment.hotTileSource();
        assertEquals("HOT", hot.name());
        assertNotEquals(TrackMapFragment.cyclosmTileSource().name(), hot.name());
        assertNotEquals(TrackMapFragment.esriTileSource(false).name(), hot.name());
    }

    @Test
    public void hotSourcePointsAtOsmFranceHotEndpoints() {
        OnlineTileSourceBase hot = TrackMapFragment.hotTileSource();
        // getTileIndex takes (z, x, y): z=12, x=3277, y=2130.
        String url = hot.getTileURLString(org.osmdroid.util.MapTileIndex.getTileIndex(12, 3277, 2130));
        assertTrue(url, url.matches("https://[abc]\\.tile\\.openstreetmap\\.fr/hot/12/3277/2130\\.png"));
        assertTrue(hot.getCopyrightNotice(), hot.getCopyrightNotice().contains("OpenStreetMap"));
    }
}
