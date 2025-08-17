package com.example.yesitseasy.activities

import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.widget.EditText
import android.widget.PopupMenu
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.bedexpert.ui.views.bedexpert_MainActivity
import com.example.common.data.AppCommonDatabase
import com.example.common.data.BedroomManagementActivity
import com.example.common.data.entities.Bedroom
import com.example.common.data.entities.Booking
import com.example.common.data.entities.FoodCategory
import com.example.common.data.entities.FoodItem
import com.example.common.data.entities.Hotel
import com.example.common.data.entities.Ingredient
import com.example.common.data.entities.Order
import com.example.common.data.entities.OrderItem
import com.example.common.data.entities.Organization
import com.example.kitchenexpert.MainActivity
import com.example.yesitseasy.MyApp
import com.example.yesitseasy.R
import com.example.yesitseasy.databinding.ActivityManagerDashboardBinding
import com.example.yesitseasy.fragments.ManagePermissionsFragment
import com.example.common.sync.CloudSyncPort
import com.example.common.sync.SyncBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class ManagerDashboardActivity : AppCompatActivity() {
    private lateinit var binding: ActivityManagerDashboardBinding
    private var currentHotelId: Long = -1L
    private var addHotelDialogShown = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityManagerDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // fit under status bar
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val statusBarHeight = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            binding.layoutWelcomeBar.setPadding(
                binding.layoutWelcomeBar.paddingLeft,
                statusBarHeight,
                binding.layoutWelcomeBar.paddingRight,
                binding.layoutWelcomeBar.paddingBottom
            )
            insets
        }

        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val rawOrgId = intent.getLongExtra("organizationId", 0L).takeIf { it != 0L }
            ?: prefs.getLong("organizationId", 1L)
        val orgRemoteId = prefs.getString("orgRemoteId", null)

        lifecycleScope.launch {
            val organizationId = ensureLocalOrganization(rawOrgId)

            // Start Cloud sync AFTER org row exists locally
            if (orgRemoteId != null) {
                val app = application as MyApp
                app.cloudSync?.stop()
                app.cloudSync = com.example.yesitseasy.sync.CloudSyncManager(
                    context = this@ManagerDashboardActivity,
                    orgRemoteId = orgRemoteId,
                    hotelRemoteId = prefs.getString("hotelRemoteId", null),
                    localOrgId = organizationId,
                    scope = lifecycleScope // ✅ long-lived scope (fix)
                ).also { it.start() }

                val manager = app.cloudSync!!
                SyncBridge.port = object : CloudSyncPort {
                    // hotels / bedrooms
                    override fun pushHotel(hotel: Hotel) = manager.pushHotel(hotel)
                    override fun deleteHotel(remoteId: String) = manager.deleteHotel(remoteId)
                    override fun updateHotelRemoteContext(hotelRemoteId: String) =
                        manager.updateHotelRemoteContext(hotelRemoteId)

                    override fun pushBedroom(bedroom: Bedroom) = manager.pushBedroom(bedroom)
                    override fun deleteBedroom(remoteId: String) = manager.deleteBedroom(remoteId)

                    // food
                    override fun pushCategory(category: FoodCategory) = manager.pushCategory(category)
                    override fun deleteCategoryByName(categoryName: String) = manager.deleteCategoryByName(categoryName)
                    override fun pushFoodItem(item: FoodItem, categoryName: String) = manager.pushFoodItem(item, categoryName)
                    override fun deleteFoodItem(remoteId: String) = manager.deleteFoodItem(remoteId)
                    override fun pushIngredient(ingredient: Ingredient, foodItemName: String, categoryName: String) =
                        manager.pushIngredient(ingredient, foodItemName, categoryName)
                    override fun deleteIngredient(remoteId: String) = manager.deleteIngredient(remoteId)

                    // bookings
                    override fun pushBooking(booking: Booking) = manager.pushBooking(booking)
                    override fun deleteBooking(remoteId: String) = manager.deleteBooking(remoteId)

                    // orders
                    override fun pushOrder(order: Order, items: List<OrderItem>) = manager.pushOrder(order, items)
                    override fun pushOrder(order: Order) = manager.pushOrder(order) // <-- required overload
                    override fun deleteOrder(remoteId: String) = manager.deleteOrder(remoteId)
                }


            } else {
                SyncBridge.port = null
                (application as MyApp).cloudSync?.stop()
                (application as MyApp).cloudSync = null
            }

            // Show org name
            val db = AppCommonDatabase.getDatabase(this@ManagerDashboardActivity)
            val orgDao = db.organizationDao()
            val org = withContext(Dispatchers.IO) { orgDao.getOrganizationById(organizationId) }
            binding.tvOrganizationName.text = org?.name ?: "Organization"

            // Observe hotels so UI updates when Firestore → Room inserts happen
            val hotelDao = db.hotelDao()
            lifecycleScope.launch {
                hotelDao.getHotelsForOrganization(organizationId).collectLatest { hotels ->
                    if (hotels.isEmpty()) {
                        if (!addHotelDialogShown && !isFinishing && !isDestroyed) {
                            addHotelDialogShown = true
                            showAddHotelDialog(organizationId)
                        }
                    } else {
                        val savedHotelId = prefs.getLong("currentHotelId", -1L)
                        val currentHotel = hotels.find { it.hotelId == savedHotelId } ?: hotels.first()
                        saveCurrentHotelId(currentHotel.hotelId)
                        updateHotelNameOnDashboard(currentHotel)
                        setupHotelSwitcher(hotels, currentHotel)
                        // only bind remote context; DO NOT push here
                        setSyncHotelContext(currentHotel)
                    }
                }
            }
        }

        // Cards
        binding.cardBookingChart.setOnClickListener {
            val hotelId = getHotelId()
            if (hotelId <= 0L) {
                Toast.makeText(this, "Please add or select a hotel first.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            startActivity(Intent(this, bedexpert_MainActivity::class.java).apply {
                putExtra("organizationId", getOrgId())
                putExtra("hotelId", hotelId)
            })
        }
        binding.cardManageOrders.setOnClickListener {
            val hotelId = getHotelId()
            if (hotelId <= 0L) {
                Toast.makeText(this, "Please add or select a hotel first.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            startActivity(Intent(this, MainActivity::class.java).apply {
                putExtra("SHOW_MANAGE_ORDERS", true)
                putExtra("organizationId", getOrgId())
                putExtra("hotelId", hotelId)
            })
        }
        binding.cardKds.setOnClickListener {
            val hotelId = getHotelId()
            if (hotelId <= 0L) {
                Toast.makeText(this, "Please add or select a hotel first.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            startActivity(Intent(this, MainActivity::class.java).apply {
                putExtra("SHOW_KDS", true)
                putExtra("organizationId", getOrgId())
                putExtra("hotelId", hotelId)
            })
        }
        binding.cardBilling.setOnClickListener {
            val hotelId = getHotelId()
            if (hotelId <= 0L) {
                Toast.makeText(this, "Please add or select a hotel first.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            startActivity(Intent(this, BillingActivity::class.java).apply {
                putExtra("organizationId", getOrgId())
                putExtra("hotelId", hotelId)
            })
        }

        binding.cardHouse.setOnClickListener {
            Toast.makeText(this, "Housekeeping coming soon", Toast.LENGTH_SHORT).show()
        }
        binding.cardStaff.setOnClickListener {
            Toast.makeText(this, "Staff management coming soon", Toast.LENGTH_SHORT).show()
        }

        // Bottom nav
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_take_order -> {
                    val hotelId = getHotelId()
                    if (hotelId <= 0L) {
                        Toast.makeText(this, "Please add or select a hotel first.", Toast.LENGTH_SHORT).show()
                        true
                    } else {
                        startActivity(Intent(this, MainActivity::class.java).apply {
                            putExtra("organizationId", getOrgId())
                            putExtra("hotelId", hotelId)
                        }); true
                    }
                }
                R.id.nav_food_menu -> {
                    val hotelId = getHotelId()
                    if (hotelId <= 0L) {
                        Toast.makeText(this, "Please add or select a hotel first.", Toast.LENGTH_SHORT).show()
                        true
                    } else {
                        startActivity(Intent(this, MainActivity::class.java).apply {
                            putExtra("SHOW_FOOD_MENU", true)
                            putExtra("organizationId", getOrgId())
                            putExtra("hotelId", hotelId)
                        }); true
                    }
                }
                R.id.nav_bedroom_management -> {
                    val hotelId = getHotelId()
                    if (hotelId <= 0L) {
                        Toast.makeText(this, "Please add or select a hotel first.", Toast.LENGTH_SHORT).show()
                        true
                    } else {
                        startActivity(Intent(this, BedroomManagementActivity::class.java).apply {
                            putExtra("organizationId", getOrgId())
                            putExtra("hotelId", hotelId)
                        }); true
                    }
                }
                R.id.nav_logout -> { showLogoutConfirmation(); true }
                R.id.nav_more -> { showBottomMenuPopup(); true }
                else -> false
            }
        }
    }

    // Ensure a local org row exists to satisfy FK
    private suspend fun ensureLocalOrganization(orgIdFromPrefsOrIntent: Long): Long {
        val db = AppCommonDatabase.getDatabase(this@ManagerDashboardActivity)
        val orgDao = db.organizationDao()
        val existing = withContext(Dispatchers.IO) { orgDao.getOrganizationById(orgIdFromPrefsOrIntent) }
        if (existing != null) return orgIdFromPrefsOrIntent

        val newId = withContext(Dispatchers.IO) {
            orgDao.insert(Organization(name = "Organization", createdBy = "system"))
        }
        getSharedPreferences("app_prefs", MODE_PRIVATE).edit().putLong("organizationId", newId).apply()
        return newId
    }

    // Only update remote context; NO extra push here
    private fun setSyncHotelContext(hotel: Hotel) {
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        val app = application as MyApp
        val sync = app.cloudSync ?: return

        lifecycleScope.launch {
            val db = AppCommonDatabase.getDatabase(this@ManagerDashboardActivity)
            val dao = db.hotelDao()
            // Wait a bit for remoteId to be filled by push or listener
            var remoteId = withContext(Dispatchers.IO) { dao.getHotelById(hotel.hotelId)?.remoteId }
            var tries = 0
            while (remoteId.isNullOrBlank() && tries < 20) {
                delay(150)
                remoteId = withContext(Dispatchers.IO) { dao.getHotelById(hotel.hotelId)?.remoteId }
                tries++
            }
            if (!remoteId.isNullOrBlank()) {
                prefs.edit().putString("hotelRemoteId", remoteId).apply()
                sync.updateHotelRemoteContext(remoteId!!)
            }
        }
    }

    private fun showBottomMenuPopup() {
        val popup = PopupMenu(this, binding.bottomNavigation)
        popup.menuInflater.inflate(R.menu.overflow_menu, popup.menu)
        popup.setOnMenuItemClickListener { item: MenuItem ->
            when (item.itemId) {
                R.id.menu_manage_permissions -> {
                    binding.fragmentContainer.visibility = View.VISIBLE
                    binding.bottomNavigation.visibility = View.GONE
                    supportFragmentManager.beginTransaction()
                        .replace(R.id.fragment_container, ManagePermissionsFragment())
                        .addToBackStack(null)
                        .commit()
                    true
                }
                R.id.menu_manage_roles -> {
                    startActivity(Intent(this, ManageRolesActivity::class.java).apply {
                        putExtra("organizationId", getOrgId())
                    }); true
                }
                R.id.menu_add_hotel -> { showAddHotelDialog(getOrgId()); true }
                R.id.menu_create_user -> {
                    startActivity(Intent(this, CreateUserActivity::class.java).apply {
                        putExtra("organizationId", getOrgId())
                    }); true
                }
                R.id.menu_hotel_settings -> { showEditHotelDialog(); true }
                R.id.menu_org_settings -> { showEditOrgDialog(); true }
                R.id.menu_admin -> { startActivity(Intent(this, AdminProfileActivity::class.java)); true }
                else -> false
            }
        }
        popup.show()
    }

    private fun setupHotelSwitcher(hotels: List<Hotel>, currentHotel: Hotel) {
        binding.btnSwitchHotel.text = "${currentHotel.name} (${currentHotel.code})"
        binding.btnSwitchHotel.setOnClickListener {
            val hotelNames = hotels.map { "${it.name} (${it.code})" }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("Select Hotel")
                .setItems(hotelNames) { _, which ->
                    val selectedHotel = hotels[which]
                    saveCurrentHotelId(selectedHotel.hotelId)
                    updateHotelNameOnDashboard(selectedHotel)
                    setSyncHotelContext(selectedHotel)
                }
                .show()
        }
    }

    private fun updateHotelNameOnDashboard(hotel: Hotel) {
        binding.btnSwitchHotel.text = "${hotel.name} (${hotel.code})"
    }

    private fun getOrgId(): Long =
        getSharedPreferences("app_prefs", MODE_PRIVATE).getLong("organizationId", 1L)

    private fun getHotelId(): Long =
        getSharedPreferences("app_prefs", MODE_PRIVATE).getLong("currentHotelId", -1L)

    private fun saveCurrentHotelId(hotelId: Long) {
        currentHotelId = hotelId
        getSharedPreferences("app_prefs", MODE_PRIVATE).edit()
            .putLong("currentHotelId", hotelId)
            .apply()
    }

    private fun showAddHotelDialog(organizationId: Long) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_add_hotel, null)
        val editName = dialogView.findViewById<EditText>(R.id.editHotelName)
        val editGst = dialogView.findViewById<EditText>(R.id.editGst)
        val editAddress = dialogView.findViewById<EditText>(R.id.editAddress)

        AlertDialog.Builder(this)
            .setTitle("Add New Hotel")
            .setView(dialogView)
            .setCancelable(false)
            .setPositiveButton("Add") { _, _ ->
                val name = editName.text.toString().trim()
                val gst = editGst.text.toString().trim()
                val address = editAddress.text.toString().trim()
                if (name.isNotBlank() && address.isNotBlank()) {
                    lifecycleScope.launch {
                        val db = AppCommonDatabase.getDatabase(this@ManagerDashboardActivity)
                        val hotelDao = db.hotelDao()
                        val orgDao = db.organizationDao()

                        val existingOrg = withContext(Dispatchers.IO) { orgDao.getOrganizationById(organizationId) }
                        val effectiveOrgId = if (existingOrg != null) organizationId else {
                            val newId = withContext(Dispatchers.IO) {
                                orgDao.insert(Organization(name = "Organization", createdBy = "system"))
                            }
                            getSharedPreferences("app_prefs", MODE_PRIVATE).edit().putLong("organizationId", newId).apply()
                            newId
                        }

                        // generate unique code inside this org
                        val prefix = name.filter { it.isLetterOrDigit() }.take(2).uppercase(Locale.ROOT).ifEmpty { "HT" }
                        var n = 1
                        var code: String
                        do {
                            code = "$prefix$n"
                            val clash = withContext(Dispatchers.IO) { hotelDao.getHotelByCode(code, effectiveOrgId) }
                            if (clash == null) break
                            n++
                        } while (true)

                        val hotel = Hotel(
                            organizationId = effectiveOrgId,
                            name = name,
                            gstNumber = gst,
                            address = address,
                            code = code
                        )

                        try {
                            val hotelId = withContext(Dispatchers.IO) { hotelDao.insert(hotel) }
                            val inserted = hotel.copy(hotelId = hotelId)
                            saveCurrentHotelId(hotelId)
                            updateHotelNameOnDashboard(inserted)

                            // single, idempotent push
                            (application as MyApp).cloudSync?.pushHotel(inserted)
                            setSyncHotelContext(inserted)
                        } catch (e: Exception) {
                            Toast.makeText(this@ManagerDashboardActivity, "Failed to add hotel: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                } else {
                    Toast.makeText(this, "Name and address required", Toast.LENGTH_SHORT).show()
                    showAddHotelDialog(organizationId)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showEditHotelDialog() {
        lifecycleScope.launch {
            val db = AppCommonDatabase.getDatabase(this@ManagerDashboardActivity)
            val hotelDao = db.hotelDao()
            val hotel = withContext(Dispatchers.IO) { hotelDao.getHotelById(getHotelId()) }
            if (hotel == null) {
                Toast.makeText(this@ManagerDashboardActivity, "Hotel not found.", Toast.LENGTH_SHORT).show()
                return@launch
            }

            val dialogView = layoutInflater.inflate(R.layout.dialog_add_hotel, null)
            val nameField = dialogView.findViewById<EditText>(R.id.editHotelName)
            val gstField = dialogView.findViewById<EditText>(R.id.editGst)
            val addressField = dialogView.findViewById<EditText>(R.id.editAddress)
            nameField.setText(hotel.name)
            gstField.setText(hotel.gstNumber ?: "")
            addressField.setText(hotel.address)

            val alertDialog = AlertDialog.Builder(this@ManagerDashboardActivity)
                .setTitle("Hotel Settings")
                .setView(dialogView)
                .setCancelable(true)
                .create()

            dialogView.findViewById<View>(R.id.btnSaveHotel)?.setOnClickListener {
                AlertDialog.Builder(this@ManagerDashboardActivity)
                    .setTitle("Confirm Update")
                    .setMessage("Are you sure you want to save these changes?")
                    .setPositiveButton("Yes") { _, _ ->
                        val updatedHotel = hotel.copy(
                            name = nameField.text.toString(),
                            gstNumber = gstField.text.toString(),
                            address = addressField.text.toString()
                        )
                        lifecycleScope.launch {
                            hotelDao.update(updatedHotel)
                            (application as MyApp).cloudSync?.pushHotel(updatedHotel) // single push
                            updateHotelNameOnDashboard(updatedHotel)
                            Toast.makeText(this@ManagerDashboardActivity, "Hotel updated", Toast.LENGTH_SHORT).show()
                            alertDialog.dismiss()
                        }
                    }
                    .setNegativeButton("No", null)
                    .show()
            }
            dialogView.findViewById<View>(R.id.btnDeleteHotel)?.setOnClickListener {
                AlertDialog.Builder(this@ManagerDashboardActivity)
                    .setTitle("Confirm Delete")
                    .setMessage("Are you sure you want to delete this hotel?")
                    .setPositiveButton("Delete") { _, _ ->
                        lifecycleScope.launch {
                            hotelDao.delete(hotel)
                            hotel.remoteId?.let { rid -> (application as MyApp).cloudSync?.deleteHotel(rid) }
                            Toast.makeText(this@ManagerDashboardActivity, "Hotel deleted", Toast.LENGTH_SHORT).show()
                            alertDialog.dismiss()
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
            alertDialog.show()
        }
    }

    private fun showLogoutConfirmation() {
        AlertDialog.Builder(this)
            .setTitle("Log Out")
            .setMessage("Are you sure you want to log out?")
            .setPositiveButton("Yes") { _, _ ->
                SyncBridge.port = null
                (application as MyApp).cloudSync?.stop()
                (application as MyApp).cloudSync = null
                getSharedPreferences("app_prefs", MODE_PRIVATE).edit().clear().apply()
                val intent = Intent(this, LandingActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
                finish()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showEditOrgDialog() {
        val orgId = getSharedPreferences("app_prefs", MODE_PRIVATE).getLong("organizationId", 0L)
        if (orgId == 0L) {
            Toast.makeText(this, "Organization not found.", Toast.LENGTH_SHORT).show()
            return
        }
        lifecycleScope.launch {
            val orgDao = AppCommonDatabase.getDatabase(this@ManagerDashboardActivity).organizationDao()
            val org = withContext(Dispatchers.IO) { orgDao.getOrganizationById(orgId) }
            if (org == null) {
                Toast.makeText(this@ManagerDashboardActivity, "Organization not found.", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val dialogView = layoutInflater.inflate(R.layout.dialog_edit_org, null)
            val etOrgName = dialogView.findViewById<EditText>(R.id.etOrgName)
            etOrgName.setText(org.name)
            val alert = AlertDialog.Builder(this@ManagerDashboardActivity)
                .setTitle("Edit Organization")
                .setView(dialogView)
                .setPositiveButton("Save", null)
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Delete", null)
                .create()

            alert.setOnShowListener {
                alert.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                    val newName = etOrgName.text.toString().trim()
                    if (newName.isEmpty()) { etOrgName.error = "Required"; return@setOnClickListener }
                    lifecycleScope.launch(Dispatchers.IO) {
                        orgDao.update(org.copy(name = newName))
                        withContext(Dispatchers.Main) {
                            Toast.makeText(this@ManagerDashboardActivity, "Organization updated", Toast.LENGTH_SHORT).show()
                            alert.dismiss()
                        }
                    }
                }
                alert.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                    showDeleteOrgConfirmation(org, alert)
                }
            }
            alert.show()
        }
    }

    private fun showDeleteOrgConfirmation(org: Organization, parentDialog: AlertDialog? = null) {
        AlertDialog.Builder(this)
            .setTitle("Delete Organization")
            .setMessage("Are you sure? This will delete all data for this organization! This action cannot be undone.")
            .setPositiveButton("Delete") { _, _ ->
                lifecycleScope.launch(Dispatchers.IO) {
                    val db = AppCommonDatabase.getDatabase(this@ManagerDashboardActivity)
                    db.organizationDao().delete(org)
                    withContext(Dispatchers.Main) {
                        parentDialog?.dismiss()
                        getSharedPreferences("app_prefs", MODE_PRIVATE).edit().clear().apply()
                        Toast.makeText(this@ManagerDashboardActivity, "Organization deleted", Toast.LENGTH_SHORT).show()
                        startActivity(Intent(this@ManagerDashboardActivity, ManagerSignupActivity::class.java))
                        finish()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            SyncBridge.port = null
            (application as MyApp).cloudSync?.stop()
            (application as MyApp).cloudSync = null
        }
    }
}
