package com.example.yesitseasy.activities

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.common.data.AppCommonDatabase
import com.example.common.data.entities.Hotel
import com.example.common.data.entities.User
import com.example.yesitseasy.R
import com.example.yesitseasy.databinding.ActivityCreateUserBinding
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class CreateUserActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCreateUserBinding

    private val organizationId: Long by lazy {
        intent.getLongExtra("organizationId", 0L)
    }
    private val currentHotelId: Long by lazy {
        intent.getLongExtra("hotelId", 0L).takeIf { it != 0L }
            ?: getSharedPreferences("app_prefs", MODE_PRIVATE).getLong("currentHotelId", -1L)
    }

    private lateinit var hotelList: List<Hotel>
    private var selectedHotelId: Long = -1L
    private lateinit var availableRoles: List<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCreateUserBinding.inflate(layoutInflater)
        setContentView(binding.root)

        loadHotelsAndPopulateSpinner()
        loadRolesAndPopulateSpinner()

        binding.btnCreateUser.setOnClickListener {
            val name     = binding.editName.text.toString().trim()
            val emailRaw = binding.editEmail.text.toString().trim()
            val email    = emailRaw.lowercase() // ✅ normalize
            val password = binding.editPassword.text.toString()
            val role     = binding.spinnerRole.selectedItem?.toString().orEmpty()

            if (name.isBlank() || email.isBlank() || password.isBlank() || role.isBlank()) {
                Toast.makeText(this, "All fields are required", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (password.length < 6) {
                Toast.makeText(this, "Password must be at least 6 characters", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (selectedHotelId == -1L) {
                Toast.makeText(this, "Please select a hotel", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val userDao = AppCommonDatabase.getDatabase(this).userDao()
            lifecycleScope.launch(Dispatchers.IO) {
                // ✅ check by normalized email
                val existing = userDao.findUserByUsername(email, organizationId)
                if (existing == null) {
                    val orgRemoteId = getSharedPreferences("app_prefs", MODE_PRIVATE)
                        .getString("orgRemoteId", null)

                    var cloudOk = false
                    if (!orgRemoteId.isNullOrBlank()) {
                        // Try to provision Auth + write profile in the org
                        cloudOk = try {
                            val uid = createCloudUserIfPossible(
                                email = email,
                                password = password,
                                name = name,
                                role = role,
                                hotelId = selectedHotelId,
                                orgRemoteId = orgRemoteId
                            )
                            uid != null
                        } catch (e: Exception) {
                            Log.w("CreateUser", "Cloud user creation failed: ${e.message}")
                            false
                        }
                    }

                    // Local upsert (keep your existing fallback flow intact)
                    userDao.insertUser(
                        User(
                            username       = email,      // ✅ normalized
                            password       = password,
                            name           = name,
                            role           = role,
                            organizationId = organizationId,
                            hotelId        = selectedHotelId,
                            mobileNumber   = null,
                            email          = email       // ✅ normalized
                        )
                    )

                    // Only create Auth user via helper & push profile if we actually have an orgRemoteId
                    if (!orgRemoteId.isNullOrBlank()) {
                        try {
                            // (Optional/redundant) ensure Auth user exists; safe if already created above
                            com.example.yesitseasy.users.AuthProvisioner
                                .ensureAuthUser(this@CreateUserActivity, email, password)

                            // Best-effort profile push (merges)
                            (application as? com.example.yesitseasy.MyApp)?.cloudSync
                                ?.pushUserProfile(
                                    com.example.common.data.entities.User(
                                        username = email,
                                        password = password,
                                        name = name,
                                        role = role,
                                        organizationId = organizationId,
                                        hotelId = selectedHotelId,
                                        email = email,
                                        mobileNumber = null
                                    ),
                                    permissions = emptyList()
                                )
                        } catch (_: Exception) { /* ignore to keep UX smooth */ }
                    }

                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            this@CreateUserActivity,
                            if (cloudOk) "User created (cloud + local)." else "User created locally. (Cloud sync unavailable)",
                            Toast.LENGTH_SHORT
                        ).show()
                        finish()
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@CreateUserActivity, "User already exists!", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        binding.btnViewUsers.setOnClickListener {
            showAllUsersDialog()
        }
    }

    private fun loadHotelsAndPopulateSpinner() {
        lifecycleScope.launch {
            val db = AppCommonDatabase.getDatabase(this@CreateUserActivity)
            hotelList = withContext(Dispatchers.IO) {
                db.hotelDao().getHotelsForOrganization(organizationId).firstOrNull() ?: emptyList()
            }

            val hotelNames = hotelList.map { it.name }
            val hotelAdapter = ArrayAdapter(
                this@CreateUserActivity,
                android.R.layout.simple_spinner_dropdown_item,
                hotelNames
            )
            binding.spinnerHotel.adapter = hotelAdapter

            val idx = hotelList.indexOfFirst { it.hotelId == currentHotelId }
            if (idx != -1) binding.spinnerHotel.setSelection(idx)

            binding.spinnerHotel.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    selectedHotelId = hotelList[position].hotelId
                }
                override fun onNothingSelected(parent: AdapterView<*>?) { selectedHotelId = -1L }
            }
            if (hotelList.isNotEmpty()) {
                selectedHotelId = hotelList[binding.spinnerHotel.selectedItemPosition].hotelId
            }
        }
    }

    private fun loadRolesAndPopulateSpinner() {
        lifecycleScope.launch {
            val roleDao = AppCommonDatabase.getDatabase(this@CreateUserActivity).roleDao()
            val dbRoles = withContext(Dispatchers.IO) {
                roleDao.getAllRoles(organizationId).firstOrNull()?.map { it.name } ?: emptyList()
            }
            availableRoles = dbRoles.filter { it.uppercase() != "ADMIN" && it.uppercase() != "MANAGER" }

            val adapter = ArrayAdapter(
                this@CreateUserActivity,
                android.R.layout.simple_spinner_dropdown_item,
                availableRoles
            )
            binding.spinnerRole.adapter = adapter
            binding.btnCreateUser.isEnabled = availableRoles.isNotEmpty()
        }
    }

    private fun showAllUsersDialog() {
        val userDao = AppCommonDatabase.getDatabase(this).userDao()
        lifecycleScope.launch {
            val users = withContext(Dispatchers.IO) {
                userDao.getAllUsersFlow(organizationId)
                    .firstOrNull()
                    ?.filter { it.role.uppercase() != "ADMIN" }
                    ?: emptyList()
            }

            if (users.isEmpty()) {
                withContext(Dispatchers.Main) {
                    AlertDialog.Builder(this@CreateUserActivity)
                        .setTitle("All Users")
                        .setMessage("No users found.")
                        .setPositiveButton("OK", null)
                        .show()
                }
                return@launch
            }

            val displayList = users.map { u ->
                "Name: ${u.name}\n" +
                        "Username: ${u.username}\n" +
                        "Role: ${u.role}\n" +
                        "Hotel: ${hotelList.find { it.hotelId == u.hotelId }?.name.orEmpty()}\n" +
                        "Email: ${u.email.orEmpty()}\n" +
                        "Password: ${u.password}"
            }.toTypedArray()

            withContext(Dispatchers.Main) {
                AlertDialog.Builder(this@CreateUserActivity)
                    .setTitle("All Users")
                    .setItems(displayList) { _, which ->
                        showUserOptionsDialog(users[which])
                    }
                    .setNegativeButton("Close", null)
                    .show()
            }
        }
    }

    private fun showUserOptionsDialog(user: User) {
        val options = arrayOf("Edit", "Delete", "Fix login (provision Auth)", "Cancel")
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("User: ${user.username}")
            .setItems(options) { dialog, which ->
                when (which) {
                    0 -> showEditUserDialog(user)
                    1 -> confirmDeleteUser(user)
                    2 -> {
                        // Try to create the Firebase Auth account for this user.
                        lifecycleScope.launch(Dispatchers.IO) {
                            val email = (user.email ?: user.username).trim()
                            val pwd = user.password // your app already stores this for local fallback
                            val ok = try {
                                com.example.yesitseasy.users.AuthProvisioner
                                    .ensureAuthUser(this@CreateUserActivity, email, pwd)
                            } catch (_: Exception) {
                                false
                            }
                            withContext(Dispatchers.Main) {
                                Toast.makeText(
                                    this@CreateUserActivity,
                                    if (ok) "Auth user is provisioned. They can log in on any device now."
                                    else "Couldn’t provision Auth user. Check email format / internet / Firebase config.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                    else -> dialog.dismiss()
                }
            }
            .show()
    }


    private fun showEditUserDialog(user: User) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_edit_user, null)
        val editName     = view.findViewById<EditText>(R.id.editUserName)
        val editUsername = view.findViewById<EditText>(R.id.editUserUsername)
        val editPassword = view.findViewById<EditText>(R.id.editUserPassword)
        val editMobile   = view.findViewById<EditText>(R.id.editUserMobile)
        val editEmail    = view.findViewById<EditText>(R.id.editUserEmail)
        val spinnerRole  = view.findViewById<Spinner>(R.id.spinnerUserRole)
        val spinnerHotel = view.findViewById<Spinner>(R.id.spinnerUserHotel)

        editName.setText(user.name)
        editUsername.setText(user.username)
        editPassword.setText(user.password)
        editMobile.setText(user.mobileNumber.orEmpty())
        editEmail.setText(user.email.orEmpty())

        lifecycleScope.launch {
            val roleAdapter = ArrayAdapter(
                this@CreateUserActivity,
                android.R.layout.simple_spinner_dropdown_item,
                availableRoles
            )
            spinnerRole.adapter = roleAdapter
            spinnerRole.setSelection(availableRoles.indexOf(user.role))

            val hotelNames = hotelList.map { it.name }
            val hotelAdapter = ArrayAdapter(
                this@CreateUserActivity,
                android.R.layout.simple_spinner_dropdown_item,
                hotelNames
            )
            spinnerHotel.adapter = hotelAdapter
            val idx = hotelList.indexOfFirst { it.hotelId == user.hotelId }
            if (idx != -1) spinnerHotel.setSelection(idx)
        }

        AlertDialog.Builder(this)
            .setTitle("Edit User")
            .setView(view)
            .setPositiveButton("Save") { _, _ ->
                val newName     = editName.text.toString().trim()
                val newUsername = editUsername.text.toString().trim().lowercase() // ✅ normalize
                val newPassword = editPassword.text.toString().trim()
                val newMobile   = editMobile.text.toString().trim()
                val newEmail    = editEmail.text.toString().trim().lowercase()    // ✅ normalize
                val newRole     = spinnerRole.selectedItem.toString()
                val newHotelId  = hotelList[spinnerHotel.selectedItemPosition].hotelId

                if (newName.isBlank() || newUsername.isBlank() || newPassword.isBlank() || newRole.isBlank()) {
                    Toast.makeText(this, "All fields are required", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                val updated = user.copy(
                    name         = newName,
                    username     = newUsername,
                    password     = newPassword,
                    role         = newRole,
                    hotelId      = newHotelId,
                    mobileNumber = newMobile.ifBlank { null },
                    email        = newEmail.ifBlank { null }
                )

                lifecycleScope.launch(Dispatchers.IO) {
                    AppCommonDatabase.getDatabase(this@CreateUserActivity)
                        .userDao().insertUser(updated)

                    val orgRemoteId = getSharedPreferences("app_prefs", MODE_PRIVATE)
                        .getString("orgRemoteId", null)
                    if (!orgRemoteId.isNullOrBlank()) {
                        try {
                            updateCloudUserProfileByEmail(
                                orgRemoteId = orgRemoteId,
                                email = updated.email ?: updated.username,
                                name = updated.name ?: "",
                                role = updated.role ?: "Staff",
                                hotelId = updated.hotelId
                            )
                        } catch (e: Exception) {
                            Log.w("CreateUser", "Cloud edit failed: ${e.message}")
                        }
                    }

                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@CreateUserActivity, "User updated.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmDeleteUser(user: User) {
        AlertDialog.Builder(this)
            .setTitle("Delete User")
            .setMessage("Are you sure you want to delete user ${user.username}?")
            .setPositiveButton("Delete") { _, _ ->
                lifecycleScope.launch(Dispatchers.IO) {
                    AppCommonDatabase.getDatabase(this@CreateUserActivity)
                        .userDao().deleteUser(user)

                    val orgRemoteId = getSharedPreferences("app_prefs", MODE_PRIVATE)
                        .getString("orgRemoteId", null)
                    if (!orgRemoteId.isNullOrBlank()) {
                        try {
                            deactivateCloudUserByEmail(
                                orgRemoteId = orgRemoteId,
                                email = (user.email ?: user.username).lowercase() // ✅ normalize
                            )
                        } catch (e: Exception) {
                            Log.w("CreateUser", "Cloud deactivate failed: ${e.message}")
                        }
                    }

                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@CreateUserActivity, "User deleted.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------------------------
    // Cloud helpers (self-contained)
    // ---------------------------

    private suspend fun createCloudUserIfPossible(
        email: String,
        password: String,
        name: String,
        role: String,
        hotelId: Long,
        orgRemoteId: String
    ): String? {
        return try {
            val adminAuth = getSecondaryAuth()
            val cred = adminAuth.createUserWithEmailAndPassword(email, password).await()
            val uid = cred.user?.uid ?: return null

            val profile = mapOf(
                "email" to email,
                "name" to name,
                "roles" to listOf(role),
                "permissions" to emptyList<String>(),
                "hotelId" to hotelId,
                "organizationId" to orgRemoteId,
                "active" to true,
                "requiresPasswordReset" to false,
                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            )

            FirebaseFirestore.getInstance()
                .collection("organizations").document(orgRemoteId)
                .collection("users").document(uid)
                .set(profile)
                .await()

            adminAuth.signOut()
            uid
        } catch (e: Exception) {
            Log.w("CreateUser", "createCloudUserIfPossible error: ${e.message}")
            null
        }
    }

    private suspend fun updateCloudUserProfileByEmail(
        orgRemoteId: String,
        email: String,
        name: String,
        role: String,
        hotelId: Long?
    ) {
        val fs = FirebaseFirestore.getInstance()
        val q = fs.collection("organizations").document(orgRemoteId)
            .collection("users")
            .whereEqualTo("email", email)
            .limit(1)
            .get()
            .await()

        val doc = q.documents.firstOrNull() ?: return
        val updates = hashMapOf<String, Any>(
            "name" to name,
            "roles" to listOf(role),
            "hotelId" to (hotelId ?: -1L),
            "active" to true
        )
        doc.reference.update(updates as Map<String, Any>).await()
    }

    private suspend fun deactivateCloudUserByEmail(
        orgRemoteId: String,
        email: String
    ) {
        val fs = FirebaseFirestore.getInstance()
        val q = fs.collection("organizations").document(orgRemoteId)
            .collection("users")
            .whereEqualTo("email", email)
            .limit(1)
            .get()
            .await()

        val doc = q.documents.firstOrNull() ?: return
        doc.reference.update(mapOf("active" to false)).await()
    }

    private fun getSecondaryAuth(): FirebaseAuth {
        FirebaseApp.getApps(this).firstOrNull { it.name == "admin-app" }?.let {
            return FirebaseAuth.getInstance(it)
        }
        val defaultApp = FirebaseApp.getInstance()
        val opts: FirebaseOptions = defaultApp.options
        val adminApp = FirebaseApp.initializeApp(applicationContext, opts, "admin-app")
            ?: throw IllegalStateException("Unable to init secondary FirebaseApp")
        return FirebaseAuth.getInstance(adminApp)
    }
}
