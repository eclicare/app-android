package com.mik.eclicare2.model

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log

class DatabaseHelper(context: Context) : SQLiteOpenHelper(
    context,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {
    companion object {
        private const val DATABASE_NAME = "eclicare.db"
        private const val DATABASE_VERSION = 1

        // Tabla para resultados de videos (actualizada según tu estructura)
        private const val CREATE_VIDEO_RESULTS_TABLE = """
            CREATE TABLE IF NOT EXISTS video_results (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                video VARCHAR(255) NOT NULL,
                analysis_mode VARCHAR(50) NOT NULL,
                total_frames INTEGER NOT NULL,
                llab_avg REAL,
                llab_min REAL,
                llab_max REAL,
                xyz_avg REAL,
                xyz_max REAL,
                vhsv_avg REAL,
                vhsv_min REAL,
                vhsv_max REAL,
                red_avg REAL,
                red_min REAL,
                red_max REAL,
                date TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
        """

        // Si tienes otras tablas, puedes agregarlas aquí
        private const val CREATE_RESULTS_TABLE = """
            CREATE TABLE IF NOT EXISTS results (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                image_path TEXT,
                llab REAL,
                xyz REAL,
                vhsv REAL,
                red REAL,
                porcentaje REAL,
                saturacion REAL,
                contraste REAL,
                rms REAL,
                kmeans REAL,
                timestamp TEXT
            )
        """
    }

    override fun onCreate(db: SQLiteDatabase) {
        Log.d("DatabaseHelper", "Creating database tables...")

        try {
            db.execSQL(CREATE_VIDEO_RESULTS_TABLE)
            db.execSQL(CREATE_RESULTS_TABLE)
            Log.d("DatabaseHelper", "Database tables created successfully")
        } catch (e: Exception) {
            Log.e("DatabaseHelper", "Error creating database tables: ${e.message}")
            e.printStackTrace()
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        Log.d("DatabaseHelper", "Upgrading database from version $oldVersion to $newVersion")

        try {
            if (oldVersion < 1) {
                db.execSQL(CREATE_VIDEO_RESULTS_TABLE)
                db.execSQL(CREATE_RESULTS_TABLE)
            }
            // Aquí puedes agregar más lógica de upgrade si es necesario
        } catch (e: Exception) {
            Log.e("DatabaseHelper", "Error upgrading database: ${e.message}")
            e.printStackTrace()
        }
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        Log.d("DatabaseHelper", "Database opened successfully")
    }
}