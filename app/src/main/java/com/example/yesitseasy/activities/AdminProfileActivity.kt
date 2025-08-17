package com.example.yesitseasy.activities

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.common.data.AppCommonDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.yesitseasy.R


class AdminProfileActivity : AppCompatActivity() {

    private lateinit var editName: EditText
    private lateinit var editEmail: EditText
    private lateinit var editMobile: EditText
    private lateinit var tvRole: TextView
    private lateinit var btnSave: Button

    private var userId: Long = 0L
    private lateinit var database: AppCommonDatabase

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_admin_profile)

        editName = findViewById(R.id.editName)
        editEmail = findViewById(R.id.editEmail)
        editMobile = findViewById(R.id.editMobile)
        tvRole = findViewById(R.id.tvRole)
        btnSave = findViewById(R.id.btnSave)

        // Load userId from prefs
        val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
        userId = prefs.getLong("userId", 0L)

        if (userId == 0L) {
            Toast.makeText(this, "Admin not found", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        database = AppCommonDatabase.getDatabase(this)

        // Load admin info
        lifecycleScope.launch {
            val user = withContext(Dispatchers.IO) {
                database.userDao().getUserById(userId)
            }

            user?.let {
                editName.setText(it.name)
                editEmail.setText(it.email ?: "")
                editMobile.setText(it.mobileNumber ?: "")
                tvRole.text = "Role: ADMIN"
            }
        }

        // Save updates
        btnSave.setOnClickListener {
            val name = editName.text.toString().trim()
            val email = editEmail.text.toString().trim()
            val mobile = editMobile.text.toString().trim()

            if (name.isBlank()) {
                Toast.makeText(this, "Name cannot be empty", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            lifecycleScope.launch {
                withContext(Dispatchers.IO) {
                    database.userDao().updateUserInfoOnly(userId, name, email, mobile)
                }
                Toast.makeText(this@AdminProfileActivity, "Profile updated", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
