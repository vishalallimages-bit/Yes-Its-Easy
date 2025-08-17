package com.example.yesitseasy.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.common.data.AppCommonDatabase
import com.example.common.data.entities.Permission
import com.example.common.data.entities.User
import com.example.common.data.entities.UserPermission
import com.example.yesitseasy.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ManagePermissionsFragment : Fragment() {

    private lateinit var spinnerUsers: Spinner
    private lateinit var permissionsContainer: LinearLayout

    private lateinit var userList: List<User>
    private lateinit var permissionList: List<Permission>
    private var selectedUser: User? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_manage_permissions, container, false)
        spinnerUsers = view.findViewById(R.id.spinnerUsers)
        permissionsContainer = view.findViewById(R.id.permissionsContainer)
        loadData()
        return view
    }

    private fun loadData() {
        lifecycleScope.launch {
            val db = AppCommonDatabase.getDatabase(requireContext())
            val orgId = requireActivity()
                .getSharedPreferences("app_prefs", 0)
                .getLong("organizationId", 0L)

            // Load all users except admin
            userList = withContext(Dispatchers.IO) {
                db.userDao().getAllUsersFlow(orgId)
                    .firstOrNull()
                    ?.filter { it.role.uppercase() != "ADMIN" }
                    ?: emptyList()
            }

            permissionList = withContext(Dispatchers.IO) {
                db.permissionDao().getAllPermissions()
            }

            if (userList.isEmpty()) {
                spinnerUsers.visibility = View.GONE
                permissionsContainer.removeAllViews()
                val emptyMessage = TextView(requireContext()).apply {
                    text = "No users available to manage permissions."
                    textSize = 16f
                    setPadding(16, 16, 16, 16)
                }
                permissionsContainer.addView(emptyMessage)
                return@launch
            }

            setupUserSpinner()
        }
    }

    private fun setupUserSpinner() {
        val names = userList.map { "${it.name} (${it.role})" }
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, names)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerUsers.adapter = adapter

        spinnerUsers.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?, view: View?, position: Int, id: Long
            ) {
                selectedUser = userList.getOrNull(position)
                showPermissionsForSelectedUser()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun showPermissionsForSelectedUser() {
        permissionsContainer.removeAllViews()
        val user = selectedUser ?: return
        if (permissionList.isEmpty()) return

        lifecycleScope.launch {
            val db = AppCommonDatabase.getDatabase(requireContext())
            val userPerms = withContext(Dispatchers.IO) {
                db.userPermissionDao().getPermissionsForUser(user.id)
            }.map { it.permissionCode }.toSet()

            permissionList.forEach { perm ->
                val checkBox = CheckBox(requireContext()).apply {
                    text = perm.name
                    isChecked = userPerms.contains(perm.code)
                    setOnCheckedChangeListener { _, isChecked ->
                        lifecycleScope.launch {
                            val userPermDao = db.userPermissionDao()
                            if (isChecked) {
                                userPermDao.insertUserPermission(UserPermission(user.id, perm.code))
                            } else {
                                userPermDao.removeUserPermission(user.id, perm.code)
                            }
                        }
                    }
                }
                permissionsContainer.addView(checkBox)
            }
        }
    }
}
