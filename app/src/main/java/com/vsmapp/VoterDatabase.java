package com.vsmapp;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

final class VoterDatabase extends SQLiteOpenHelper {
    private static final String DATABASE_NAME = "voters.db";
    private static final int DATABASE_VERSION = 1;
    private static final String TABLE = "voters";

    VoterDatabase(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE + " ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "name TEXT NOT NULL, "
                + "voter_id TEXT NOT NULL COLLATE NOCASE UNIQUE, "
                + "guardian TEXT NOT NULL DEFAULT '', "
                + "serial TEXT NOT NULL DEFAULT '', "
                + "area TEXT NOT NULL DEFAULT '')");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Add explicit migrations here when the schema changes.
    }

    List<Voter> find(String search) {
        List<Voter> voters = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        String selection = null;
        String[] selectionArgs = null;
        if (search != null && !search.trim().isEmpty()) {
            selection = "name LIKE ? OR voter_id LIKE ? OR serial LIKE ? OR area LIKE ?";
            String pattern = "%" + search.trim() + "%";
            selectionArgs = new String[]{pattern, pattern, pattern, pattern};
        }

        try (Cursor cursor = db.query(TABLE,
                new String[]{"_id", "name", "voter_id", "guardian", "serial", "area"},
                selection, selectionArgs, null, null, "name COLLATE NOCASE ASC")) {
            while (cursor.moveToNext()) {
                voters.add(new Voter(
                        cursor.getLong(0),
                        cursor.getString(1),
                        cursor.getString(2),
                        cursor.getString(3),
                        cursor.getString(4),
                        cursor.getString(5)));
            }
        }
        return voters;
    }

    int count() {
        try (Cursor cursor = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM " + TABLE, null)) {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        }
    }

    boolean save(Voter voter) {
        ContentValues values = new ContentValues();
        values.put("name", voter.name);
        values.put("voter_id", voter.voterId);
        values.put("guardian", voter.guardian);
        values.put("serial", voter.serial);
        values.put("area", voter.area);

        SQLiteDatabase db = getWritableDatabase();
        try {
            if (voter.id == 0) {
                db.insertOrThrow(TABLE, null, values);
            } else {
                db.updateWithOnConflict(TABLE, values, "_id = ?",
                        new String[]{String.valueOf(voter.id)}, SQLiteDatabase.CONFLICT_ABORT);
            }
            return true;
        } catch (SQLiteConstraintException exception) {
            return false;
        }
    }

    void delete(long id) {
        getWritableDatabase().delete(TABLE, "_id = ?", new String[]{String.valueOf(id)});
    }
}
