package com.example.yesitseasy.activities

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.common.data.AppCommonDatabase
import com.example.common.data.DataRepository
import com.example.common.data.entities.Role
import com.example.yesitseasy.databinding.ActivityManageRolesBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ManageRolesActivity : AppCompatActivity() {

    private lateinit var binding: ActivityManageRolesBinding
    private lateinit var db: AppCommonDatabase
    private var organizationId: Long = 0L
    private var roleList: List<Role> = emptyList()
    private lateinit var dataRepository: DataRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityManageRolesBinding.inflate(layoutInflater)
        setContentView(binding.root)

        db = AppCommonDatabase.getDatabase(this)

        dataRepository = DataRepository(
            bedroomDao = db.bedroomDao(),
            bookingDao = db.bookingDao(),
            foodMenuDao = db.foodMenuDao(),
            orderDao = db.orderDao(),
            foodCategoryDao = db.foodCategoryDao(),
            orderItemDao = db.orderItemDao(),
            billSettlementDao = db.billSettlementDao(),
            userDao = db.userDao(),
            organizationDao = db.organizationDao(),
            hotelDao = db.hotelDao(),
            roleDao = db.roleDao()
        )

        organizationId = intent.getLongExtra("organizationId", 0L)

        binding.btnAddRole.setOnClickListener { showAddRoleDialog() }

        // Single Flow collector for role list
        loadRoles()
    }

    private fun loadRoles() {
        lifecycleScope.launch {
            db.roleDao().getAllRoles(organizationId).collect { roles ->
                roleList = roles
                showRoleList()
            }
        }
    }

    private fun showRoleList() {
        binding.roleListContainer.removeAllViews()

        if (roleList.isEmpty()) {
            val tv = TextView(this)
            tv.text = "No roles found."
            tv.setTextColor(Color.parseColor("#757575"))
            tv.setPadding(20, 8, 0, 0)
            binding.roleListContainer.addView(tv)
            return
        }

        roleList.forEach { role ->
            val view = LayoutInflater.from(this)
                .inflate(android.R.layout.simple_list_item_2, null)

            val tv1 = view.findViewById<TextView>(android.R.id.text1)
            val tv2 = view.findViewById<TextView>(android.R.id.text2)

            tv1.text = role.name
            tv1.setTextColor(
                if (role.name.equals("MANAGER", ignoreCase = true)) Color.parseColor("#3F51B5")
                else Color.parseColor("#333333")
            )
            tv1.setTypeface(tv1.typeface, Typeface.BOLD)

            tv2.text =
                if (role.name.equals("MANAGER", ignoreCase = true)) "Manager role cannot be edited or deleted."
                else "Tap to edit or delete"
            tv2.setTextColor(Color.parseColor("#757575"))

            view.setOnClickListener {
                if (role.name.equals("MANAGER", ignoreCase = true)) {
                    AlertDialog.Builder(this)
                        .setTitle("Manager Role")
                        .setMessage("The Manager role is protected and cannot be edited or deleted. It has all permissions by default.")
                        .setPositiveButton("OK", null)
                        .show()
                } else {
                    showRoleOptionsDialog(role)
                }
            }

            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 10) }
            view.layoutParams = params

            binding.roleListContainer.addView(view)
        }
    }

    private fun showRoleOptionsDialog(role: Role) {
        val options = arrayOf("Edit Name", "Delete", "Cancel")
        AlertDialog.Builder(this)
            .setTitle("Role: ${role.name}")
            .setItems(options) { dialog, which ->
                when (which) {
                    0 -> showEditRoleDialog(role)
                    1 -> confirmDeleteRole(role)
                    else -> dialog.dismiss()
                }
            }
            .show()
    }

    private fun showAddRoleDialog() {
        val input = EditText(this).apply { hint = "Role Name" }
        AlertDialog.Builder(this)
            .setTitle("Add Role")
            .setView(input)
            .setPositiveButton("Add") { _, _ ->
                val roleName = input.text.toString().trim()

                if (roleName.isEmpty()) {
                    Toast.makeText(this, "Role name is required.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (roleName.equals("MANAGER", ignoreCase = true)) {
                    Toast.makeText(this, "Manager role already exists and is protected.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                // UI guard: prevent duplicate (case-insensitive)
                val exists = roleList.any { it.name.trim().equals(roleName, ignoreCase = true) }
                if (exists) {
                    Toast.makeText(this, "Role '$roleName' already exists.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                lifecycleScope.launch(Dispatchers.IO) {
                    // Local insert
                    db.roleDao().insertRole(
                        Role(
                            organizationId = organizationId,
                            name = roleName
                        )
                    )
                    // Best-effort cloud push (if sync is active)
                    (application as? com.example.yesitseasy.MyApp)?.cloudSync?.pushRole(roleName)

                    // UI auto-updates via Flow; just show a toast
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@ManageRolesActivity, "Role added.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showEditRoleDialog(role: Role) {
        val input = EditText(this).apply {
            setText(role.name)
            hint = "Role Name"
        }
        AlertDialog.Builder(this)
            .setTitle("Edit Role Name")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val newName = input.text.toString().trim()

                if (newName.isEmpty()) {
                    Toast.makeText(this, "Role name is required.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (newName.equals("MANAGER", ignoreCase = true)) {
                    Toast.makeText(this, "Cannot rename another role to Manager.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (newName.equals(role.name, ignoreCase = true)) {
                    return@setPositiveButton // no-op
                }
                // UI duplicate guard (exclude current role)
                val exists = roleList.any { it.id != role.id && it.name.trim().equals(newName, ignoreCase = true) }
                if (exists) {
                    Toast.makeText(this, "Role '$newName' already exists.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                lifecycleScope.launch(Dispatchers.IO) {
                    // Local UPDATE (not insert)
                    db.roleDao().updateRole(role.copy(name = newName))

                    // Cloud: push new name, then tombstone old name
                    val cloud = (application as? com.example.yesitseasy.MyApp)?.cloudSync
                    cloud?.pushRole(newName)
                    cloud?.deleteRoleByName(role.name)

                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@ManageRolesActivity, "Role updated.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmDeleteRole(role: Role) {
        if (role.name.equals("MANAGER", ignoreCase = true)) {
            Toast.makeText(this, "Manager role cannot be deleted.", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Delete Role")
            .setMessage("Are you sure you want to delete role '${role.name}'? All users with this role will lose access.")
            .setPositiveButton("Delete") { _, _ ->
                lifecycleScope.launch(Dispatchers.IO) {
                    val result = dataRepository.safeDeleteRole(role)
                    db.rolePermissionDao().deleteAllForRole(role.id)

                    // Cloud: tombstone role
                    (application as? com.example.yesitseasy.MyApp)?.cloudSync?.deleteRoleByName(role.name)

                    withContext(Dispatchers.Main) {
                        if (result is DataRepository.Result.Error) {
                            Toast.makeText(
                                this@ManageRolesActivity,
                                result.exception.message,
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(this@ManageRolesActivity, "Role deleted.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
