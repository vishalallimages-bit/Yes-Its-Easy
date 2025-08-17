package com.example.yesitseasy.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.common.data.AppCommonDatabase
import com.example.common.data.entities.UserPermission
import com.example.yesitseasy.R
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class EditUserPermissionsFragment : Fragment() {

    private var userId: Long = 0
    private var userName: String? = null
    private var organizationId: Long = 0L
    private var hotelId: Long = 0L

    private lateinit var tvEditUser: TextView
    private lateinit var permissionsContainer: LinearLayout

    private val permissionDao by lazy { AppCommonDatabase.Companion.getDatabase(requireContext()).permissionDao() }
    private val userPermissionDao by lazy { AppCommonDatabase.Companion.getDatabase(requireContext()).userPermissionDao() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            userId = it.getLong("user_id", 0)
            userName = it.getString("user_name")
            organizationId = it.getLong("organizationId", 0L)
            hotelId = it.getLong("hotelId", 0L)
        }
        if (userId == 0L || organizationId == 0L) {
            throw IllegalArgumentException("EditUserPermissionsFragment: userId and organizationId are required.")
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_edit_user_permissions, container, false)
        tvEditUser = view.findViewById(R.id.tvEditUser)
        permissionsContainer = view.findViewById(R.id.permissionsContainer)
        tvEditUser.text = "Edit Permissions for: $userName"

        viewLifecycleOwner.lifecycleScope.launch {
            combine(
                permissionDao.getAllPermissionsFlow(),
                userPermissionDao.getPermissionsForUserFlow(userId)
            ) { allPermissions, userPerms ->
                val userPermissions = userPerms.map { it.permissionCode }
                Pair(allPermissions, userPermissions)
            }.collect { (allPermissions, userPermissions) ->
                permissionsContainer.removeAllViews()
                for (permission in allPermissions) {
                    val cb = CheckBox(requireContext())
                    cb.text = permission.name
                    cb.isChecked = userPermissions.contains(permission.code)
                    cb.setOnCheckedChangeListener { _, isChecked ->
                        viewLifecycleOwner.lifecycleScope.launch {
                            if (isChecked) {
                                userPermissionDao.insertUserPermission(
                                    UserPermission(
                                        userId = userId,
                                        permissionCode = permission.code
                                    )
                                )
                            } else {
                                userPermissionDao.removeUserPermission(userId, permission.code)
                            }
                        }
                    }
                    permissionsContainer.addView(cb)
                }
            }
        }
        return view
    }

    companion object {
        fun newInstance(userId: Long, userName: String, organizationId: Long, hotelId: Long) =
            EditUserPermissionsFragment().apply {
                arguments = Bundle().apply {
                    putLong("user_id", userId)
                    putString("user_name", userName)
                    putLong("organizationId", organizationId)
                    putLong("hotelId", hotelId)
                }
            }
    }
}