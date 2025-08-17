package com.example.common.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.common.data.dao.*
import com.example.common.data.entities.*

@Database(
    entities = [
        Bedroom::class,
        Booking::class,
        FoodCategory::class,
        FoodItem::class,
        Ingredient::class,
        Order::class,
        OrderItem::class,
        User::class,
        BillSettlement::class,
        Permission::class,
        UserPermission::class,
        Organization::class,
        Hotel::class,
        Role::class,
        UserRole::class,
        RolePermission::class,
        BillNumberCounter::class
    ],
    version = 27, // ⬅️ bump to 27
    exportSchema = false
)
@TypeConverters(CommonConverters::class)
abstract class AppCommonDatabase : RoomDatabase() {

    abstract fun bedroomDao(): BedroomDao
    abstract fun bookingDao(): BookingDao
    abstract fun foodCategoryDao(): FoodCategoryDao
    abstract fun orderDao(): OrderDao
    abstract fun foodMenuDao(): FoodMenuDao
    abstract fun orderItemDao(): OrderItemDao
    abstract fun userDao(): UserDao
    abstract fun billSettlementDao(): BillSettlementDao
    abstract fun permissionDao(): PermissionDao
    abstract fun userPermissionDao(): UserPermissionDao
    abstract fun organizationDao(): OrganizationDao
    abstract fun hotelDao(): HotelDao
    abstract fun roleDao(): RoleDao
    abstract fun userRoleDao(): UserRoleDao
    abstract fun rolePermissionDao(): RolePermissionDao
    abstract fun billNumberCounterDao(): BillNumberCounterDao

    companion object {
        @Volatile private var INSTANCE: AppCommonDatabase? = null

        // Migration: 26 -> 27
        // Fix index name on roles from custom "idx_roles_org_name" to Room-expected
        // "index_roles_organizationId_name" (unique on (organizationId, name)).
        private val MIGRATION_26_27 = object : Migration(26, 27) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Drop any incorrectly-named index if it exists
                database.execSQL("DROP INDEX IF EXISTS idx_roles_org_name")
                // Ensure the expected unique index exists
                database.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                            "index_roles_organizationId_name ON roles(organizationId, name)"
                )
            }
        }

        fun getDatabase(context: Context): AppCommonDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppCommonDatabase::class.java,
                    "common_database"
                )
                    // Use an explicit migration to preserve data and fix the index
                    .addMigrations(MIGRATION_26_27)
                    // (Optional) If you still want to allow destructive migration
                    // for *older* unseen versions, you can keep the next line commented out.
                    // .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
