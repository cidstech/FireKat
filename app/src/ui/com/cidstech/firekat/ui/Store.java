package com.cidstech.firekat.ui;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;

/** History, bookmarks and downloads. */
final class Store extends SQLiteOpenHelper {
    static final class Row {
        final long id, time; final String url, title;
        Row(long id, String url, String title, long time) {
            this.id = id; this.url = url; this.title = title == null || title.length() == 0 ? url : title; this.time = time;
        }
    }
    private static Store sInstance;
    static synchronized Store get(Context c) {
        if (sInstance == null) sInstance = new Store(c.getApplicationContext());
        return sInstance;
    }
    private Store(Context c) { super(c, "firekat.db", null, 1); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE history(_id INTEGER PRIMARY KEY, url TEXT UNIQUE, title TEXT, time INTEGER, visits INTEGER DEFAULT 1)");
        db.execSQL("CREATE TABLE bookmarks(_id INTEGER PRIMARY KEY, url TEXT UNIQUE, title TEXT, time INTEGER)");
        db.execSQL("CREATE TABLE downloads(_id INTEGER PRIMARY KEY, url TEXT, title TEXT, time INTEGER)");
        db.execSQL("CREATE INDEX history_time ON history(time)");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int from, int to) { }

    void visit(String url) {
        SQLiteDatabase db = getWritableDatabase();
        Object[] a = {System.currentTimeMillis(), url};
        db.beginTransaction();
        try {
            db.execSQL("INSERT OR IGNORE INTO history(time,url,visits) VALUES(?,?,0)", a);
            db.execSQL("UPDATE history SET time=?, visits=visits+1 WHERE url=?", a);
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
    void title(String url, String title) {
        ContentValues v = new ContentValues();
        v.put("title", title);
        getWritableDatabase().update("history", v, "url=?", new String[] {url});
    }
    void add(String table, String url, String title) {
        ContentValues v = new ContentValues();
        v.put("url", url); v.put("title", title); v.put("time", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict(table, null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }
    void remove(String table, String url) { getWritableDatabase().delete(table, "url=?", new String[] {url}); }
    void removeId(String table, long id) { getWritableDatabase().delete(table, "_id=?", new String[] {"" + id}); }
    void clear(String table) { getWritableDatabase().delete(table, null, null); }
    boolean bookmarked(String url) {
        Cursor c = getReadableDatabase().rawQuery("SELECT 1 FROM bookmarks WHERE url=?", new String[] {url});
        try { return c.moveToFirst(); } finally { c.close(); }
    }
    ArrayList<Row> list(String table, String filter, int limit) {
        String like = "%" + filter.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        return query("SELECT _id,url,title,time FROM " + table + " WHERE url LIKE ? ESCAPE '!' OR title LIKE ? ESCAPE '!' ORDER BY time DESC LIMIT " + limit, like, like);
    }
    ArrayList<Row> top(int limit) {
        return query("SELECT _id,url,title,time FROM history ORDER BY visits DESC, time DESC LIMIT " + limit);
    }
    private ArrayList<Row> query(String sql, String... args) {
        ArrayList<Row> out = new ArrayList<Row>();
        Cursor c = getReadableDatabase().rawQuery(sql, args);
        try { while (c.moveToNext()) out.add(new Row(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3))); } finally { c.close(); }
        return out;
    }
}
