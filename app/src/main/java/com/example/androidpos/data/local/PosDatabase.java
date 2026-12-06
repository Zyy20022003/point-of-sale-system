package com.example.androidpos.data.local;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

@Database(entities = {Category.class, Product.class, Sale.class, SaleItem.class, WebOrder.class}, version = 3)
public abstract class PosDatabase extends RoomDatabase {
    private static PosDatabase instance;

    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE orders ADD COLUMN table_name TEXT");
        }
    };

    public static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS web_orders (id TEXT NOT NULL PRIMARY KEY, "
                    + "tableName TEXT NOT NULL, items TEXT NOT NULL, note TEXT NOT NULL, "
                    + "createdAt INTEGER NOT NULL, status TEXT NOT NULL, saleId INTEGER)");
        }
    };

    public abstract PosDao posDao();

    public static synchronized PosDatabase get(Context context) {
        if (instance == null) {
            instance = Room.databaseBuilder(context.getApplicationContext(), PosDatabase.class, "pos.db")
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build();
        }
        return instance;
    }
}
