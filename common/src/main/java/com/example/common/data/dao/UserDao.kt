package com.example.common.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.common.data.entities.User
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("""
        SELECT * FROM users 
        WHERE username = :username 
        AND password = :password 
        AND organizationId = :organizationId 
        LIMIT 1
    """)

    suspend fun login(username: String, password: String, organizationId: Long): User?

    // ✅ Insert new user
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    suspend fun insertUser(user: User)

    @Delete
    suspend fun deleteUser(user: User)

    @Update
    suspend fun updateUser(user: User)


    // ✅ Count users per organization (not filtered by hotelId)
    @Query("SELECT COUNT(*) FROM users WHERE organizationId = :organizationId")
    suspend fun countUsers(organizationId: Long): Int



    // ✅ Stream all users for an organization
    @Query("SELECT * FROM users WHERE organizationId = :organizationId")
    fun getAllUsersFlow(organizationId: Long): Flow<List<User>>




    // ✅ Find user by username (used in signup checks etc.)
    @Query("SELECT * FROM users WHERE username = :username AND organizationId = :organizationId LIMIT 1")
    suspend fun findUserByUsername(username: String, organizationId: Long): User?

    @Query("SELECT * FROM users WHERE email = :email LIMIT 1")
    fun getUserByEmail(email: String): User?

    @Query("UPDATE users SET password = :newPassword WHERE email = :email")
    fun updatePassword(email: String, newPassword: String)

    //Admin Activity
    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    suspend fun getUserById(userId: Long): User?

    @Query("UPDATE users SET name = :name, email = :email, mobileNumber = :mobile WHERE id = :userId")
    suspend fun updateUserInfoOnly(userId: Long, name: String, email: String?, mobile: String?)


    // Login by mobile/email
    @Query("""
        SELECT * FROM users 
        WHERE (mobileNumber = :mobileOrEmail OR email = :mobileOrEmail) 
        AND password = :password 
        AND organizationId = :organizationId 
        LIMIT 1
    """)
    suspend fun loginByMobileOrEmail(
        mobileOrEmail: String, password: String, organizationId: Long
    ): User?

    // Find user by mobile/email (for forgot password)
    @Query("""
        SELECT * FROM users
        WHERE (mobileNumber = :mobileOrEmail OR email = :mobileOrEmail)
        AND organizationId = :organizationId
        LIMIT 1
    """)
    suspend fun findUserByMobileOrEmail(
        mobileOrEmail: String, organizationId: Long
    ): User?
}