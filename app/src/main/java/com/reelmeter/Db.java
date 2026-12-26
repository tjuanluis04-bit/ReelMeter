package com.reelmeter;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.time.LocalDate;
import java.time.ZoneId;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class Db extends SQLiteOpenHelper {
    private static Db instance;
    static synchronized Db get(Context c) {
        if (instance == null) instance = new Db(c.getApplicationContext());
        return instance;
    }
    private Db(Context c) { super(c, "reels.db", null, 1); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE reels(id INTEGER PRIMARY KEY, app INTEGER, ts INTEGER, ms INTEGER DEFAULT 0)");
        db.execSQL("CREATE INDEX reels_ts ON reels(ts)");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int from, int to) { }

    private static long start(LocalDate d) {
        return d.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
    long add(int app) {
        ContentValues v = new ContentValues();
        v.put("app", app);
        v.put("ts", System.currentTimeMillis());
        return getWritableDatabase().insert("reels", null, v);
    }
    void addTime(long id, long ms) {
        getWritableDatabase().execSQL("UPDATE reels SET ms=ms+? WHERE id=?", new Object[]{ms, id});
    }
    long today() {
        return DatabaseUtils.queryNumEntries(getReadableDatabase(), "reels", "ts>=" + start(LocalDate.now()));
    }
    JSONArray week() throws JSONException {
        JSONArray days = new JSONArray();
        for (int ago = 6; ago >= 0; ago--) {
            LocalDate d = LocalDate.now().minusDays(ago);
            int[] counts = new int[4];
            long[] ms = new long[4];
            String[] range = {String.valueOf(start(d)), String.valueOf(start(d.plusDays(1)))};
            try (Cursor c = getReadableDatabase().rawQuery(
                    "SELECT app, COUNT(*), SUM(ms) FROM reels WHERE ts>=? AND ts<? GROUP BY app", range)) {
                while (c.moveToNext()) {
                    counts[c.getInt(0)] = c.getInt(1);
                    ms[c.getInt(0)] = c.getLong(2);
                }
            }
            days.put(new JSONObject().put("day", d.getDayOfWeek().getValue())
                    .put("counts", new JSONArray(counts)).put("ms", new JSONArray(ms)));
        }
        return days;
    }
}
