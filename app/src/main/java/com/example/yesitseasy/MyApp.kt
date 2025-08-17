package com.example.yesitseasy

import android.app.Application
import com.example.common.data.AppCommonDatabase
import com.example.common.data.DataRepository
import com.example.common.data.AppPermissions
import com.example.yesitseasy.sync.CloudSyncManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MyApp : Application() {

    // Keep your existing repository
    val dataRepository: DataRepository by lazy {
        val db = AppCommonDatabase.getDatabase(this)
        DataRepository(
            db.bedroomDao(),
            db.bookingDao(),
            db.foodMenuDao(),
            db.orderDao(),
            db.foodCategoryDao(),
            db.orderItemDao(),
            db.billSettlementDao(),
            userDao = db.userDao(),
            organizationDao = db.organizationDao(),
            hotelDao = db.hotelDao(),
            roleDao = db.roleDao()
        )
    }

    // Global handle to the sync manager (started in ManagerDashboardActivity)
    var cloudSync: CloudSyncManager? = null

    override fun onCreate() {
        super.onCreate()
        ensurePermissionsInDb(this)
        ensureUniqueIndexes(this) // <-- create idempotent unique indexes
    }
}

// Utility to insert missing permissions (unchanged)
fun ensurePermissionsInDb(app: Application) {
    val db = AppCommonDatabase.getDatabase(app)
    val permissionDao = db.permissionDao()
    CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
        val existingCodes = permissionDao.getAllPermissions().map { it.code }.toSet()
        val toInsert = AppPermissions.all().filter { it.code !in existingCodes }
        toInsert.forEach { permissionDao.insertPermission(it) }
    }
}

// Create any idempotent DB indexes we rely on (safe to call every launch)
fun ensureUniqueIndexes(app: Application) {
    CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
        try {
            AppCommonDatabase.getDatabase(app)
                .openHelper
                .writableDatabase
                .execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS idx_roles_org_name " +
                            "ON roles(organizationId, name)"
                )
        } catch (_: Exception) {
            // ignore - index may already exist or DB not ready yet
        }
    }
}
