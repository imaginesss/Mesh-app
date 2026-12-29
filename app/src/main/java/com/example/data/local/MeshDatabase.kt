package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        BusinessEntity::class,
        MemberEntity::class,
        ProductEntity::class,
        CustomerEntity::class,
        SaleEntity::class,
        CustomerPaymentEntity::class,
        ExpenseEntity::class,
        CashSessionEntity::class,
        CashMovementEntity::class,
        AppNotificationEntity::class,
        AuditLogEntity::class,
        InvitationEntity::class,
        PendingSyncOpEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class MeshDatabase : RoomDatabase() {
    abstract fun meshDao(): MeshDao

    companion object {
        @Volatile
        private var INSTANCE: MeshDatabase? = null

        fun getInstance(context: Context): MeshDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MeshDatabase::class.java,
                    "mesh_offline.db",
                ).fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
