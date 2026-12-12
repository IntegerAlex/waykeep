package com.waykeep.app.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.database.sqlite.SQLiteQueryBuilder;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.waykeep.app.data.models.AltitudeGainLoss;
import com.waykeep.app.data.models.Track;
import com.waykeep.app.data.models.TrackPoint;
import com.waykeep.app.data.tables.MarkerColumns;
import com.waykeep.app.data.tables.RunMemoryColumns;
import com.waykeep.app.data.tables.TrackPointsColumns;
import com.waykeep.app.data.tables.TracksColumns;

@RunWith(AndroidJUnit4.class)
public class CustomSQLiteOpenHelperTest {

    private static final String TRACKS_CREATE_TABLE_V23 = "CREATE TABLE tracks (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, description TEXT, category TEXT, starttime INTEGER, stoptime INTEGER, numpoints INTEGER, totaldistance FLOAT, totaltime INTEGER, movingtime INTEGER, avgspeed FLOAT, avgmovingspeed FLOAT, maxspeed FLOAT, minelevation FLOAT, maxelevation FLOAT, elevationgain FLOAT, mingrade FLOAT, maxgrade FLOAT, icon TEXT)";
    private static final String TRACKPOINTS_CREATE_TABLE_V23 = "CREATE TABLE trackpoints (_id INTEGER PRIMARY KEY AUTOINCREMENT, trackid INTEGER, longitude INTEGER, latitude INTEGER, time INTEGER, elevation FLOAT, accuracy FLOAT, speed FLOAT, bearing FLOAT, sensor_heartrate FLOAT, sensor_cadence FLOAT, sensor_power FLOAT)";
    private static final String WAYPOINTS_CREATE_TABLE_V23 = "CREATE TABLE waypoints (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, description TEXT, category TEXT, icon TEXT, trackid INTEGER, type INTEGER, length FLOAT, duration INTEGER, starttime INTEGER, startid INTEGER, stopid INTEGER, longitude INTEGER, latitude INTEGER, time INTEGER, elevation FLOAT, accuracy FLOAT, speed FLOAT, bearing FLOAT, totaldistance FLOAT, totaltime INTEGER, movingtime INTEGER, avgspeed FLOAT, avgmovingspeed FLOAT, maxspeed FLOAT, minelevation FLOAT, maxelevation FLOAT, elevationgain FLOAT, mingrade FLOAT, maxgrade FLOAT, photoUrl TEXT)";

    private static final String DATABASE_NAME = "test.db";

    private final Context context = ApplicationProvider.getApplicationContext();

    /**
     * Get the SQL create statements for all SQLite elements of type (ordered by name).
     *
     * @param type index, table
     * @return Map(name, SQL)
     */
    public static Map<String, String> getSQL(SQLiteDatabase db, String type) {
        HashMap<String, String> sqlMap = new HashMap<>();
        try (Cursor cursor = db.query("sqlite_master", new String[]{"name", "SQL"}, "type=?", new String[]{type}, null, null, "name")) {
            while (cursor.moveToNext()) {
                sqlMap.put(cursor.getString(0), cursor.getString(1));
            }
        }
        return sqlMap;
    }

    /**
     * Returns true if a SQL create statement is in the schema.
     *
     * @param sqlCreate the table name
     */
    private static boolean hasSqlCreate(SQLiteDatabase db, String sqlCreate) {
        try (Cursor cursor = db.rawQuery("SELECT SQL FROM sqlite_master", null)) {
            while (cursor.moveToNext()) {
                String sql = cursor.getString(0);
                if (sqlCreate.equals(sql)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Before
    @After
    public void setUp() {
        context.deleteDatabase(DATABASE_NAME);
    }

    @Test
    public void onCreate() {
        try (SQLiteDatabase db = new CustomSQLiteOpenHelper(context, DATABASE_NAME).getWritableDatabase()) {
            assertTrue(hasSqlCreate(db, TracksColumns.CREATE_TABLE));

            assertTrue(hasSqlCreate(db, TrackPointsColumns.CREATE_TABLE));
            assertTrue(hasSqlCreate(db, TrackPointsColumns.CREATE_TABLE_INDEX));

            assertTrue(hasSqlCreate(db, MarkerColumns.CREATE_TABLE));
            assertTrue(hasSqlCreate(db, MarkerColumns.CREATE_TABLE_INDEX));
        } catch (Exception e) {
            fail("Database could not be created: " + e);
        }
    }

    @Test
    public void onUpgrade_FromVersion23() {
        createVersion23();

        // Open database with SQL upgrade
        Map<String, String> tableByUpgrade;
        Map<String, String> indicesByUpgrade;
        try (CustomSQLiteOpenHelper dbUpgraded = new CustomSQLiteOpenHelper(context, DATABASE_NAME)) {
            tableByUpgrade = getSQL(dbUpgraded.getReadableDatabase(), "table");
            indicesByUpgrade = getSQL(dbUpgraded.getReadableDatabase(), "index");
        }
        context.deleteDatabase(DATABASE_NAME);

        // Open database via creation script
        Map<String, String> tablesByCreate;
        Map<String, String> indicesByCreate;
        try (CustomSQLiteOpenHelper dbCreated = new CustomSQLiteOpenHelper(context, DATABASE_NAME)) {
            tablesByCreate = getSQL(dbCreated.getReadableDatabase(), "table");
            indicesByCreate = getSQL(dbCreated.getReadableDatabase(), "index");
        }


        // then - verify table structure
        int tableCount = 4 + 2; //Four with data tables + two SQLite
        assertEquals(tableCount, tableByUpgrade.size());
        assertEquals(tableByUpgrade.size(), tablesByCreate.size());

        assertEquals(tablesByCreate.get(TracksColumns.TABLE_NAME), tableByUpgrade.get(TracksColumns.TABLE_NAME));
        assertEquals(tablesByCreate.get(TrackPointsColumns.TABLE_NAME), tableByUpgrade.get(TrackPointsColumns.TABLE_NAME));
        assertEquals(tablesByCreate.get(MarkerColumns.TABLE_NAME), tableByUpgrade.get(MarkerColumns.TABLE_NAME));
        assertEquals(tablesByCreate.get(RunMemoryColumns.TABLE_NAME), tableByUpgrade.get(RunMemoryColumns.TABLE_NAME));

        // then - verify custom indices (compare by index name: the map key is the index name)
        assertEquals(4, indicesByCreate.size());
        assertEquals(indicesByCreate, indicesByUpgrade);
    }

    @Test
    public void onDowngrade_ToVersion23() {
        // Create most recent database schema
        try(CustomSQLiteOpenHelper db = new  CustomSQLiteOpenHelper(context, DATABASE_NAME)) {
            db.getReadableDatabase();
        }

        // Downgrade schema to version 23 (base version)
        Map<String, String> tablesByDowngrade;
        Map<String, String> indicesByDowngrade;
        try (CustomSQLiteOpenHelper db = new CustomSQLiteOpenHelper(context, DATABASE_NAME, 23)) {
            tablesByDowngrade = getSQL(db.getReadableDatabase(), "table");
            indicesByDowngrade = getSQL(db.getReadableDatabase(), "index");
        }

        // then - verify table structure
        assertEquals(TRACKS_CREATE_TABLE_V23, tablesByDowngrade.get("tracks"));
        assertEquals(TRACKPOINTS_CREATE_TABLE_V23, tablesByDowngrade.get("trackpoints"));
        assertEquals(WAYPOINTS_CREATE_TABLE_V23, tablesByDowngrade.get("waypoints"));

        // then - verify custom indices
        assertEquals(0, indicesByDowngrade.size());
    }

    @Test
    public void onUpgradeFrom42PreservesElevationAndLeavesSourceUnknown() {
        String databaseName = "task4-altitude-migration-" + UUID.randomUUID() + ".db";
        try {
            createVersion42(databaseName);

            try (CustomSQLiteOpenHelper helper = new CustomSQLiteOpenHelper(context, databaseName)) {
                SQLiteDatabase db = helper.getWritableDatabase();
                try (Cursor cursor = db.query(TracksColumns.TABLE_NAME, null, TracksColumns._ID + "=1", null, null, null, null)) {
                    assertTrue(cursor.moveToFirst());
                    Track track = ContentProviderUtils.createTrack(cursor);
                    assertEquals(42f, track.statistics().altitudeGainLoss().gain_m(), 0.01f);
                    assertEquals(17f, track.statistics().altitudeGainLoss().loss_m(), 0.01f);
                    assertEquals(AltitudeGainLoss.Source.UNKNOWN, track.statistics().altitudeGainLoss().source());
                    assertEquals("UNKNOWN", cursor.getString(cursor.getColumnIndexOrThrow(TracksColumns.ALTITUDE_GAIN_LOSS_SOURCE)));
                }
                try (Cursor cursor = db.query(TrackPointsColumns.TABLE_NAME, null, TrackPointsColumns._ID + "=7", null, null, null, null)) {
                    assertTrue(cursor.moveToFirst());
                    TrackPoint point = ContentProviderUtils.fillTrackPoint(cursor);
                    assertEquals(8f, point.altitudeGainLoss().gain_m(), 0.01f);
                    assertEquals(4f, point.altitudeGainLoss().loss_m(), 0.01f);
                    assertEquals(AltitudeGainLoss.Source.UNKNOWN, point.altitudeGainLoss().source());
                    assertEquals("UNKNOWN", cursor.getString(cursor.getColumnIndexOrThrow(TrackPointsColumns.ALTITUDE_GAIN_LOSS_SOURCE)));
                }
            }
        } finally {
            context.deleteDatabase(databaseName);
        }
    }

    @Test
    public void onUpgrade_PreservesTrackPointElevationGainAndLoss() {
        createVersion23();
        try (CustomSQLiteOpenHelper db = new CustomSQLiteOpenHelper(context, DATABASE_NAME, 29)) {
            SQLiteDatabase db29 = db.getWritableDatabase();
            db29.execSQL("INSERT INTO tracks (_id) VALUES (1)");
            db29.execSQL("INSERT INTO trackpoints (trackid, elevation_gain, elevation_loss) VALUES (1, 12.5, 3.25)");
        }

        try (CustomSQLiteOpenHelper db = new CustomSQLiteOpenHelper(context, DATABASE_NAME)) {
            assertTrackPointElevation(db.getReadableDatabase());
        }
    }

    @Test
    public void onDowngrade_PreservesTrackPointElevationGainAndLoss() {
        try (CustomSQLiteOpenHelper db = new CustomSQLiteOpenHelper(context, DATABASE_NAME)) {
            SQLiteDatabase currentDb = db.getWritableDatabase();
            currentDb.execSQL("INSERT INTO tracks (_id) VALUES (1)");
            currentDb.execSQL("INSERT INTO trackpoints (trackid, elevation_gain, elevation_loss) VALUES (1, 12.5, 3.25)");
        }

        try (CustomSQLiteOpenHelper db = new CustomSQLiteOpenHelper(context, DATABASE_NAME, 29)) {
            assertTrackPointElevation(db.getReadableDatabase());
        }
    }

    private static void assertTrackPointElevation(SQLiteDatabase db) {
        try (Cursor cursor = db.rawQuery("SELECT elevation_gain, elevation_loss FROM trackpoints WHERE trackid = 1", null)) {
            assertEquals(1, cursor.getCount());
            assertTrue(cursor.moveToFirst());
            assertEquals(12.5, cursor.getDouble(0), 0.0);
            assertEquals(3.25, cursor.getDouble(1), 0.0);
        }
    }

    @Test
    public void track_uuid_unique() {
        try (CustomSQLiteOpenHelper db = new CustomSQLiteOpenHelper(context, DATABASE_NAME)) {
            db.getWritableDatabase().execSQL("INSERT INTO tracks (uuid) VALUES (0x00)");
            db.getWritableDatabase().execSQL("INSERT INTO tracks (uuid) VALUES (0x00)");
            fail("unique constraint not enforced");
        } catch (SQLiteConstraintException e) {
            assertTrue(e.getMessage().contains("UNIQUE constraint failed: tracks.uuid"));
        }
    }

    @Test
    public void upgrade_data_to_30() {
        // given: a track in version 29
        createVersion23();
        try (CustomSQLiteOpenHelper db = new CustomSQLiteOpenHelper(context, DATABASE_NAME, 29)) {
            SQLiteDatabase db29 = db.getWritableDatabase();
            db29.beginTransaction();
            db29.execSQL("INSERT INTO tracks (_id) VALUES (1)");

            // Record -> stop
            db29.execSQL("INSERT INTO tracks (_id) VALUES (2)");
            db29.execSQL("INSERT INTO trackpoints (trackId, longitude, latitude) VALUES (2, 2.1, 2.1)");
            db29.execSQL("INSERT INTO trackpoints (trackId, longitude, latitude) VALUES (2, 2.2, 2.2)");
            db29.execSQL("INSERT INTO trackpoints (trackId, longitude, latitude) VALUES (2, 2.3, 2.3)");

            // Record -> pause -> stop
            db29.execSQL("INSERT INTO tracks (_id) VALUES (3)");
            db29.execSQL("INSERT INTO trackpoints (trackId, longitude, latitude) VALUES (3, 3.1, 3.1)");
            db29.execSQL("INSERT INTO trackpoints (trackId, longitude, latitude) VALUES (3, 3.2, 3.2)");
            db29.execSQL("INSERT INTO trackpoints (trackId, longitude, latitude) VALUES (3, 0.0, 100)"); //manual PAUSE

            // Record -> segment marker (distance to previous) -> pause -> resume -> stop
            db29.execSQL("INSERT INTO tracks (_id) VALUES (4)");
            db29.execSQL("INSERT INTO trackpoints (trackId, longitude, latitude) VALUES (4, 4.1, 4.1)");
            db29.execSQL("INSERT INTO trackpoints (trackId, longitude, latitude) VALUES (4, 4.2, 4.2)");
            db29.execSQL("INSERT INTO trackpoints (trackId, longitude, latitude) VALUES (4, 0.0, 100 * 1E6)"); //SegmentEndMarker; will be deleted
            db29.execSQL("INSERT INTO trackpoints (trackId, longitude, latitude) VALUES (4, 4.3, 4.3)");
            db29.execSQL("INSERT INTO trackpoints (trackId, longitude, latitude) VALUES (4, 4.4, 4.4)");
            db29.execSQL("INSERT INTO trackpoints (trackId, longitude, latitude) VALUES (4, 0.0, 100 * 1E6)"); //manual PAUSE
            db29.execSQL("INSERT INTO trackpoints (trackId, longitude, latitude) VALUES (4, 0.0, 200 * 1E6)"); //manual RESUME
            db29.execSQL("INSERT INTO trackpoints (trackId, longitude, latitude) VALUES (4, 4.5, 4.5)");
            db29.execSQL("INSERT INTO trackpoints (trackId, longitude, latitude) VALUES (4, 4.6, 4.6)");

            db29.setTransactionSuccessful();
            db29.endTransaction();
        }

        // when / then
        try (CustomSQLiteOpenHelper db = new CustomSQLiteOpenHelper(context, DATABASE_NAME, 30)) {
            SQLiteDatabase db30 = db.getWritableDatabase();
            {
                // Track 1
                SQLiteQueryBuilder queryBuilder = new SQLiteQueryBuilder();
                queryBuilder.setTables("trackpoints");
                queryBuilder.appendWhere("trackid = 1");
                try (Cursor cursor = queryBuilder.query(db30, null, null, null, null, null, "_id")) {
                    assertEquals(0, cursor.getCount());
                }
            }

            {
                // Track 2
                SQLiteQueryBuilder queryBuilder = new SQLiteQueryBuilder();
                queryBuilder.setTables("trackpoints");
                queryBuilder.appendWhere("trackid = 2");
                try (Cursor cursor = queryBuilder.query(db30, null, null, null, null, null, "_id")) {
                    assertEquals(3, cursor.getCount());
                }
            }

            {
                // Track 3
                SQLiteQueryBuilder queryBuilder = new SQLiteQueryBuilder();
                queryBuilder.setTables("trackpoints");
                queryBuilder.appendWhere("trackid = 3");
                try (Cursor cursor = queryBuilder.query(db30, null, null, null, null, null, "_id")) {
                    assertEquals(3, cursor.getCount());
                }
            }

            {
                // Track 4
                SQLiteQueryBuilder queryBuilder = new SQLiteQueryBuilder();
                queryBuilder.setTables("trackpoints");
                queryBuilder.appendWhere("trackid = 4");
                try (Cursor cursor = queryBuilder.query(db30, null, null, null, null, null, "_id")) {
                    assertEquals(8, cursor.getCount());

                    List<Integer> types = new ArrayList<>();
                    List<Double> latitude = new ArrayList<>();
                    cursor.moveToFirst();
                    do {
                        types.add(cursor.getInt(cursor.getColumnIndexOrThrow("type")));
                        if (!cursor.isNull(cursor.getColumnIndexOrThrow("latitude"))) {
                            latitude.add(cursor.getDouble(cursor.getColumnIndexOrThrow("latitude")));
                        } else {
                            latitude.add(-1.0);
                        }
                    } while (cursor.moveToNext());

                    assertEquals(List.of(0, 0, -1, 0, 1, -2, 0, 0), types);
                    assertEquals(List.of(4.1, 4.2, 4.3, 4.4, -1.0, -1.0, 4.5, 4.6), latitude);
                }
            }
        }
    }

    private void createVersion23() {
        // Manually create database schema with version 23 (base version)
        try(SQLiteOpenHelper dbBase = new SQLiteOpenHelper(context, DATABASE_NAME, null, 23) {
            @Override
            public void onCreate(SQLiteDatabase db) {
            }

            @Override
            public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            }
        }) {
            dbBase.getWritableDatabase().execSQL(TRACKS_CREATE_TABLE_V23);
            dbBase.getWritableDatabase().execSQL(TRACKPOINTS_CREATE_TABLE_V23);
            dbBase.getWritableDatabase().execSQL(WAYPOINTS_CREATE_TABLE_V23);
        }
    }

    private void createVersion42(String databaseName) {
        try (SQLiteOpenHelper helper = new SQLiteOpenHelper(context, databaseName, null, 42) {
            @Override
            public void onCreate(SQLiteDatabase db) {
                db.execSQL("CREATE TABLE tracks (_id INTEGER PRIMARY KEY, uuid BLOB, name TEXT, description TEXT, activity_type TEXT, activity_type_localized TEXT, time_offset INTEGER, time_start INTEGER, time_stop INTEGER, duration_total INTEGER, duration_moving INTEGER, distance FLOAT, speed_max FLOAT, altitude_min FLOAT, altitude_max FLOAT, altitude_gain FLOAT, altitude_loss FLOAT)");
                db.execSQL("CREATE TABLE trackpoints (_id INTEGER PRIMARY KEY, trackid INTEGER, type INTEGER, latitude INTEGER, longitude INTEGER, time INTEGER, elevation FLOAT, accuracy FLOAT, accuracy_vertical FLOAT, speed FLOAT, bearing FLOAT, sensor_heartrate FLOAT, sensor_temperature FLOAT, sensor_cadence FLOAT, sensor_distance FLOAT, sensor_power FLOAT, elevation_gain FLOAT, elevation_loss FLOAT)");
            }

            @Override
            public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            }
        }) {
            SQLiteDatabase db = helper.getWritableDatabase();
            db.execSQL("INSERT INTO tracks VALUES (1, ?, 'legacy', '', 'unknown', 'Unknown', 0, 1000, 2000, 1000, 800, 12.5, 3.0, 90.0, 100.0, 42.0, 17.0)", new Object[]{new byte[16]});
            db.execSQL("INSERT INTO trackpoints VALUES (7, 1, 0, 50000000, 80000000, 1500, 95.0, 4.0, 9.0, 2.0, 15.0, 120.0, 20.0, 80.0, 700.0, 1.0, 8.0, 4.0)");
        }
    }
}
