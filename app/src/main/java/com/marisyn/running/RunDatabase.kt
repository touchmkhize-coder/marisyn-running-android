package com.marisyn.running

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class SavedRun(val date: String, val distance: Double, val duration: Long, val pace: Double)

class RunDatabase(context: Context) : SQLiteOpenHelper(context, "marisyn_runs.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE runs (id INTEGER PRIMARY KEY AUTOINCREMENT, date TEXT, distance REAL, duration INTEGER, pace REAL, route TEXT)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
    fun save(date: String, distance: Double, duration: Long, pace: Double, route: String) {
        val values = ContentValues().apply {
            put("date", date); put("distance", distance); put("duration", duration); put("pace", pace); put("route", route)
        }
        writableDatabase.insert("runs", null, values)
    }
    fun recent(): List<SavedRun> {
        val result = mutableListOf<SavedRun>()
        readableDatabase.rawQuery("SELECT date,distance,duration,pace FROM runs ORDER BY id DESC LIMIT 20", null).use { c ->
            while (c.moveToNext()) result.add(SavedRun(c.getString(0), c.getDouble(1), c.getLong(2), c.getDouble(3)))
        }
        return result
    }
}
