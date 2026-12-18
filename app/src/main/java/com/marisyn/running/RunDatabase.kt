package com.marisyn.running

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class SavedRun(
    val id: Long,
    val date: String,
    val distance: Double,
    val duration: Long,
    val pace: Double,
    val cadence: Int,
    val route: String,
    val splits: String
)

data class RunStats(val count: Int, val totalDistance: Double, val totalDuration: Long, val bestPace: Double, val longestRun: Double)

class RunDatabase(context: Context) : SQLiteOpenHelper(context, "marisyn_runs.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE runs (id INTEGER PRIMARY KEY AUTOINCREMENT, date TEXT, distance REAL, duration INTEGER, pace REAL, route TEXT, cadence INTEGER DEFAULT 0, splits TEXT DEFAULT '')")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE runs ADD COLUMN cadence INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE runs ADD COLUMN splits TEXT NOT NULL DEFAULT ''")
        }
    }

    fun save(date: String, distance: Double, duration: Long, pace: Double, route: String, cadence: Int, splits: String) {
        val values = ContentValues().apply {
            put("date", date); put("distance", distance); put("duration", duration)
            put("pace", pace); put("route", route); put("cadence", cadence); put("splits", splits)
        }
        writableDatabase.insert("runs", null, values)
    }

    fun recent(): List<SavedRun> {
        val result = mutableListOf<SavedRun>()
        readableDatabase.rawQuery("SELECT id,date,distance,duration,pace,cadence,route,splits FROM runs ORDER BY id DESC LIMIT 50", null).use { c ->
            while (c.moveToNext()) result.add(SavedRun(c.getLong(0), c.getString(1), c.getDouble(2), c.getLong(3), c.getDouble(4), c.getInt(5), c.getString(6) ?: "", c.getString(7) ?: ""))
        }
        return result
    }

    fun stats(): RunStats {
        readableDatabase.rawQuery("SELECT COUNT(*),COALESCE(SUM(distance),0),COALESCE(SUM(duration),0),COALESCE(MIN(CASE WHEN distance >= 1 THEN pace END),0),COALESCE(MAX(distance),0) FROM runs", null).use { c ->
            c.moveToFirst()
            return RunStats(c.getInt(0), c.getDouble(1), c.getLong(2), c.getDouble(3), c.getDouble(4))
        }
    }
}
