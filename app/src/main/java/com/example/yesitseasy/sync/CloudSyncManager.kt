package com.example.yesitseasy.sync

import android.content.Context
import android.util.Log
import com.example.common.data.AppCommonDatabase
import com.example.common.data.PaymentStatus
import com.example.common.data.entities.Bedroom
import com.example.common.data.entities.Hotel
import com.example.common.data.entities.FoodCategory
import com.example.common.data.entities.FoodItem
import com.example.common.data.entities.Ingredient
import com.example.common.data.entities.Booking
import com.example.common.data.entities.BookingStatus
import com.example.common.data.entities.Order
import com.example.common.data.entities.OrderItem
import com.example.common.data.entities.User
import com.google.firebase.firestore.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class CloudSyncManager(
    context: Context,
    private val orgRemoteId: String,
    private var hotelRemoteId: String?,   // selected hotel doc id (optional)
    private val localOrgId: Long,         // local FK org row id (must be valid)
    private val scope: CoroutineScope
) {
    private val room = AppCommonDatabase.getDatabase(context)
    private val fs = FirebaseFirestore.getInstance()

    private var hotelsListener: ListenerRegistration? = null
    private var bedroomsListener: ListenerRegistration? = null
    private var categoriesListener: ListenerRegistration? = null
    private var itemsListener: ListenerRegistration? = null
    private var ingredientsListener: ListenerRegistration? = null
    private var bookingsListener: ListenerRegistration? = null
    private var ordersListener: ListenerRegistration? = null
    private var usersListener: ListenerRegistration? = null

    private var categoriesBootstrapped = false

    // Flicker fix state (bookings)
    private val recentBookingPushes = ConcurrentHashMap<String, Long>()
    private val BOOKING_SNAPSHOT_SUPPRESSION_MS = 3000L

    // Light de-dup guard for users (seed + initial listener)
    private val recentUserAppliedAt = ConcurrentHashMap<String, Long>()

    private var rolesListener: ListenerRegistration? = null

    fun start() {
        // Hotels
        seedHotelsFromCloud()
        startHotelsListener()

        // Users (org-level)
        seedUsersFromCloud()
        startUsersListener()

        // Roles (org-level)
        seedRolesFromCloud()
        startRolesListener()


        // Bedrooms
        startBedroomsListenerIfReady()
        seedBedroomsFromCloudIfReady()

        // Categories: listener only → prevents duplicate inserts
        categoriesBootstrapped = false
        startCategoriesListenerIfReady()

        // Bookings
        startBookingsListenerIfReady()
        seedBookingsFromCloudIfReady()

        // Orders
        startOrdersListenerIfReady()
        seedOrdersFromCloudIfReady()
    }

    fun stop() {
        hotelsListener?.remove(); hotelsListener = null
        bedroomsListener?.remove(); bedroomsListener = null
        categoriesListener?.remove(); categoriesListener = null
        itemsListener?.remove(); itemsListener = null
        ingredientsListener?.remove(); ingredientsListener = null
        bookingsListener?.remove(); bookingsListener = null
        ordersListener?.remove(); ordersListener = null
        usersListener?.remove(); usersListener = null
        rolesListener?.remove(); rolesListener = null

    }

    fun updateHotelRemoteContext(newHotelRemoteId: String) {
        hotelRemoteId = newHotelRemoteId

        bedroomsListener?.remove(); bedroomsListener = null
        categoriesListener?.remove(); categoriesListener = null
        itemsListener?.remove(); itemsListener = null
        ingredientsListener?.remove(); ingredientsListener = null
        bookingsListener?.remove(); bookingsListener = null
        ordersListener?.remove(); ordersListener = null
        categoriesBootstrapped = false

        // Bookings
        seedBookingsFromCloudIfReady()
        startBookingsListenerIfReady()

        // Bedrooms
        seedBedroomsFromCloudIfReady()
        startBedroomsListenerIfReady()

        // Categories first (no seed)
        startCategoriesListenerIfReady()

        // Orders
        seedOrdersFromCloudIfReady()
        startOrdersListenerIfReady()
    }

    // ---- Firestore refs ----
    private fun orgDoc(): DocumentReference =
        fs.collection("organizations").document(orgRemoteId)

    private fun hotelsCol(): CollectionReference =
        orgDoc().collection("hotels")

    private fun usersCol(): CollectionReference =
        orgDoc().collection("users")

    private fun hotelDoc(): DocumentReference? =
        hotelRemoteId?.let { hotelsCol().document(it) }

    private fun rolesCol(): com.google.firebase.firestore.CollectionReference =
        orgDoc().collection("roles")

    private fun bedroomsCol(): CollectionReference? =
        hotelDoc()?.collection("bedrooms")

    private fun categoriesCol(): CollectionReference? =
        hotelDoc()?.collection("categories")

    private fun itemsCol(): CollectionReference? =
        hotelDoc()?.collection("food_items")

    private fun ingredientsCol(): CollectionReference? =
        hotelDoc()?.collection("ingredients")

    private fun bookingsCol(): CollectionReference? =
        hotelDoc()?.collection("bookings")

    private fun ordersCol(): CollectionReference? =
        hotelDoc()?.collection("orders")




    // =========================================================================
    // PULL: Firestore -> Room  (Hotels)
    // =========================================================================

    private fun seedHotelsFromCloud() {
        hotelsCol().get()
            .addOnSuccessListener { snap -> applyHotelsSnapshot(snap) }
            .addOnFailureListener { e -> Log.e("Sync", "seedHotelsFromCloud failed", e) }
    }

    private fun startHotelsListener() {
        hotelsListener = hotelsCol().addSnapshotListener { snap, e ->
            if (e != null || snap == null) { Log.e("Sync", "Hotels listen error", e); return@addSnapshotListener }
            applyHotelsSnapshot(snap)
        }
    }

    private fun applyHotelsSnapshot(snap: QuerySnapshot) {
        scope.launch(Dispatchers.IO) {
            if (localOrgId <= 0L) {
                Log.w("Sync", "localOrgId invalid; skipping hotel upserts.")
                return@launch
            }
            val hotelDao = room.hotelDao()
            for (doc in snap.documents) {
                if (doc.metadata.hasPendingWrites()) continue

                val remoteId = doc.id
                val isDeleted = doc.getBoolean("isDeleted") == true
                val updatedAt = readUpdatedAt(doc.get("updatedAt"))
                val name = doc.getString("name") ?: ""
                val gst = doc.getString("gstNumber")
                val addr = doc.getString("address") ?: ""
                val code = doc.getString("code") ?: continue

                if (isDeleted) {
                    hotelDao.deleteByRemoteId(remoteId)
                } else {
                    hotelDao.upsertFromRemote(
                        remoteId = remoteId,
                        orgRemoteId = orgRemoteId,
                        organizationIdLocal = localOrgId,
                        name = name,
                        gstNumber = gst,
                        address = addr,
                        code = code,
                        updatedAt = updatedAt
                    )
                }
            }
        }
    }

    // =========================================================================
    // PULL: Firestore -> Room  (USERS)
    // =========================================================================

    private fun seedUsersFromCloud() {
        usersCol().get()
            .addOnSuccessListener { snap -> applyUsersSnapshot(snap) }
            .addOnFailureListener { e -> Log.e("Sync", "seedUsersFromCloud failed", e) }
    }

    private fun startUsersListener() {
        usersListener = usersCol().addSnapshotListener { snap, e ->
            if (e != null || snap == null) { Log.e("Sync", "Users listen error", e); return@addSnapshotListener }
            applyUsersSnapshot(snap)
        }
    }

    private fun applyUsersSnapshot(snap: QuerySnapshot) {
        scope.launch(Dispatchers.IO) {
            val userDao = room.userDao()
            for (doc in snap.documents) {
                if (doc.metadata.hasPendingWrites()) continue

                // De-dup guard based on cloud updatedAt
                val updatedAt = readUpdatedAt(doc.get("updatedAt"))
                val last = recentUserAppliedAt[doc.id]
                if (last != null && updatedAt > 0L && updatedAt <= last) {
                    continue
                }

                val isDeleted = doc.getBoolean("isDeleted") == true
                val active = doc.getBoolean("active") ?: true
                val emailRaw = doc.getString("email") ?: continue
                val email = emailRaw.trim().lowercase(Locale.ROOT)  // normalize
                val name = doc.getString("name") ?: ""
                val roles = (doc.get("roles") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()
                val role = roles.firstOrNull() ?: "Staff"
                val hotelId = (doc.getLong("hotelId") ?: -1L).let { if (it <= 0) null else it }

                val existing = userDao.findUserByUsername(email, localOrgId)

                if (isDeleted || !active) {
                    existing?.let { userDao.deleteUser(it) }
                    recentUserAppliedAt[doc.id] = updatedAt
                    continue
                }

                if (existing == null) {
                    val local = User(
                        username = email,           // normalized
                        password = "",              // unknown; Firebase Auth handles login
                        name = name,
                        role = role,
                        organizationId = localOrgId,
                        hotelId = hotelId,
                        email = email,              // normalized
                        mobileNumber = null
                    )
                    userDao.insertUser(local)
                } else {
                    // upsert path; keep using insertUser as in your codebase (likely REPLACE)
                    userDao.insertUser(
                        existing.copy(
                            name = name,
                            role = role,
                            hotelId = hotelId,
                            email = email            // normalized
                        )
                    )
                }

                if (updatedAt > 0L) {
                    recentUserAppliedAt[doc.id] = updatedAt
                }
            }
        }
    }

    //Roles

    private fun seedRolesFromCloud() {
        rolesCol().get()
            .addOnSuccessListener { snap -> applyRolesSnapshot(snap) }
            .addOnFailureListener { e -> Log.e("Sync", "seedRolesFromCloud failed", e) }
    }

    private fun startRolesListener() {
        rolesListener = rolesCol().addSnapshotListener { snap, e ->
            if (e != null || snap == null) { Log.e("Sync", "Roles listen error", e); return@addSnapshotListener }
            applyRolesSnapshot(snap)
        }
    }

    private fun applyRolesSnapshot(snap: QuerySnapshot) {
        scope.launch(Dispatchers.IO) {
            val roleDao = room.roleDao()
            for (doc in snap.documents) {
                if (doc.metadata.hasPendingWrites()) continue

                val isDeleted = doc.getBoolean("isDeleted") == true
                val name = doc.getString("name") ?: continue
                // optional: permissions array if you already have a place to store them locally
                // val permissions = (doc.get("permissions") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()

                if (isDeleted) {
                    // delete by name inside this org
                    roleDao.deleteByName(localOrgId, name)
                } else {
                    // upsert-by-name (expect DAO insert IGNORE + update-on-conflict)
                    // Minimal: just ensure role exists locally
                    roleDao.upsertByName(localOrgId, name)
                }
            }
        }
    }

    // =========================================================================
    // PULL: Firestore -> Room  (Bedrooms)
    // =========================================================================

    private fun seedBedroomsFromCloudIfReady() {
        val col = bedroomsCol() ?: return
        col.get()
            .addOnSuccessListener { snap -> applyBedroomsSnapshot(snap) }
            .addOnFailureListener { e -> Log.e("Sync", "seedBedroomsFromCloud failed", e) }
    }

    private fun startBedroomsListenerIfReady() {
        val col = bedroomsCol() ?: return
        bedroomsListener = col.addSnapshotListener { snap, e ->
            if (e != null || snap == null) { Log.e("Sync", "Bedrooms listen error", e); return@addSnapshotListener }
            applyBedroomsSnapshot(snap)
        }
    }

    private fun applyBedroomsSnapshot(snap: QuerySnapshot) {
        scope.launch(Dispatchers.IO) {
            val bedroomDao = room.bedroomDao()
            val hotelDao = room.hotelDao()

            // We must have a selected hotel remote id
            val currentHotelRemoteId = hotelRemoteId ?: run {
                Log.w("Sync", "Bedrooms: hotelRemoteId is null; skipping snapshot.")
                return@launch
            }

            // Resolve the local hotel row; if not present yet, skip for now (listener will fire again later)
            val localHotelId = hotelDao.getByRemoteId(currentHotelRemoteId)?.hotelId ?: run {
                Log.w(
                    "Sync",
                    "Bedrooms: local Hotel not ready for remoteId=$currentHotelRemoteId; skipping. " +
                            "Will apply on next snapshot once hotels are seeded."
                )
                return@launch
            }

            for (doc in snap.documents) {
                if (doc.metadata.hasPendingWrites()) continue

                val remoteId = doc.id
                val isDeleted = doc.getBoolean("isDeleted") == true
                val updatedAt = readUpdatedAt(doc.get("updatedAt"))
                val roomName = doc.getString("roomName") ?: ""

                try {
                    if (isDeleted) {
                        bedroomDao.deleteByRemoteId(remoteId)
                    } else {
                        bedroomDao.upsertFromRemote(
                            remoteId = remoteId,
                            orgRemoteId = orgRemoteId,
                            hotelRemoteId = currentHotelRemoteId,
                            localHotelId = localHotelId,   // ✅ valid FK now
                            localOrgId = localOrgId,
                            roomName = roomName,
                            updatedAt = updatedAt
                        )
                    }
                } catch (e: Exception) {
                    // Defensive: never crash the app because a single row violates constraints
                    Log.e(
                        "Sync",
                        "Bedrooms: upsert failed for remoteId=$remoteId (likely FK). " +
                                "hotelRemoteId=$currentHotelRemoteId, localHotelId=$localHotelId",
                        e
                    )
                }
            }
        }
    }


    // =========================================================================
    // PULL: Firestore -> Room  (Food Categories) — listener ONLY
    // =========================================================================

    private fun startCategoriesListenerIfReady() {
        val col = categoriesCol() ?: return
        categoriesListener = col.addSnapshotListener { snap, e ->
            if (e != null || snap == null) { Log.e("Sync", "Categories listen error", e); return@addSnapshotListener }
            applyCategoriesSnapshot(snap)
        }
    }

    private fun applyCategoriesSnapshot(snap: QuerySnapshot) {
        scope.launch(Dispatchers.IO) {
            val catDao = room.foodCategoryDao()
            val menuDao = room.foodMenuDao()
            val hotelDao = room.hotelDao()
            val localHotelId = hotelRemoteId?.let { rid -> hotelDao.getByRemoteId(rid)?.hotelId } ?: 0L

            for (doc in snap.documents) {
                if (doc.metadata.hasPendingWrites()) continue
                val isDeleted = doc.getBoolean("isDeleted") == true
                val name = doc.getString("name") ?: continue

                val existing = catDao.getCategoryByName(localOrgId, localHotelId, name)
                if (isDeleted) {
                    existing?.let { catDao.deleteFoodCategory(it) }
                } else if (existing == null) {
                    menuDao.insertCategory(
                        FoodCategory(
                            organizationId = localOrgId,
                            hotelId = localHotelId,
                            name = name
                        )
                    )
                }
            }

            if (!categoriesBootstrapped) {
                categoriesBootstrapped = true
                startFoodItemsListenerIfReady()
                startIngredientsListenerIfReady()
                seedFoodItemsFromCloudIfReady()
                seedIngredientsFromCloudIfReady()
            }
        }
    }

    // =========================================================================
    // PULL: Firestore -> Room  (Food Items)
    // =========================================================================

    private fun seedFoodItemsFromCloudIfReady() {
        val col = itemsCol() ?: return
        col.get()
            .addOnSuccessListener { snap -> applyItemsSnapshot(snap) }
            .addOnFailureListener { e -> Log.e("Sync", "seedFoodItemsFromCloud failed", e) }
    }

    private fun startFoodItemsListenerIfReady() {
        val col = itemsCol() ?: return
        itemsListener = col.addSnapshotListener { snap, e ->
            if (e != null || snap == null) { Log.e("Sync", "Food items listen error", e); return@addSnapshotListener }
            applyItemsSnapshot(snap)
        }
    }

    private fun applyItemsSnapshot(snap: QuerySnapshot) {
        scope.launch(Dispatchers.IO) {
            val hotelDao = room.hotelDao()
            val catDao = room.foodCategoryDao()
            val menuDao = room.foodMenuDao()
            val localHotelId = hotelRemoteId?.let { rid -> hotelDao.getByRemoteId(rid)?.hotelId } ?: 0L
            val currentHotelRemoteId = hotelRemoteId ?: return@launch

            for (doc in snap.documents) {
                if (doc.metadata.hasPendingWrites()) continue
                val remoteId = doc.id
                val isDeleted = doc.getBoolean("isDeleted") == true
                val updatedAt = readUpdatedAt(doc.get("updatedAt"))
                val name = doc.getString("name") ?: continue
                val categoryName = doc.getString("categoryName") ?: continue
                val cost = asDouble(doc.get("cost"))
                val gst = asDouble(doc.get("gst"))
                val hsnCode = doc.getString("hsnCode") ?: ""

                val categoryId = catDao.getCategoryByName(localOrgId, localHotelId, categoryName)?.id
                    ?: continue

                if (isDeleted) {
                    menuDao.getFoodItemByRemoteId(remoteId)?.let { menuDao.deleteFoodItem(it) }
                } else {
                    menuDao.upsertFoodItemFromRemote(
                        remoteId = remoteId,
                        orgRemoteId = orgRemoteId,
                        hotelRemoteId = currentHotelRemoteId,
                        localOrgId = localOrgId,
                        localHotelId = localHotelId,
                        localCategoryId = categoryId,
                        name = name,
                        cost = cost,
                        gst = gst,
                        hsnCode = hsnCode,
                        updatedAt = updatedAt
                    )
                }
            }
        }
    }

    // =========================================================================
    // PULL: Firestore -> Room  (Ingredients)
    // =========================================================================

    private fun seedIngredientsFromCloudIfReady() {
        val col = ingredientsCol() ?: return
        col.get()
            .addOnSuccessListener { snap -> applyIngredientsSnapshot(snap) }
            .addOnFailureListener { e -> Log.e("Sync", "seedIngredientsFromCloud failed", e) }
    }

    private fun startIngredientsListenerIfReady() {
        val col = ingredientsCol() ?: return
        ingredientsListener = col.addSnapshotListener { snap, e ->
            if (e != null || snap == null) { Log.e("Sync", "Ingredients listen error", e); return@addSnapshotListener }
            applyIngredientsSnapshot(snap)
        }
    }

    private fun applyIngredientsSnapshot(snap: QuerySnapshot) {
        scope.launch(Dispatchers.IO) {
            val hotelDao = room.hotelDao()
            val catDao = room.foodCategoryDao()
            val menuDao = room.foodMenuDao()
            val localHotelId = hotelRemoteId?.let { rid -> hotelDao.getByRemoteId(rid)?.hotelId } ?: 0L
            val currentHotelRemoteId = hotelRemoteId ?: return@launch

            for (doc in snap.documents) {
                if (doc.metadata.hasPendingWrites()) continue
                val remoteId = doc.id
                val isDeleted = doc.getBoolean("isDeleted") == true
                val updatedAt = readUpdatedAt(doc.get("updatedAt"))
                val name = doc.getString("name") ?: continue
                val unit = doc.getString("unit") ?: ""
                val quantity = asDouble(doc.get("quantity"))

                val categoryName = doc.getString("categoryName") ?: continue
                val foodItemName = doc.getString("foodItemName") ?: continue

                val categoryId = catDao.getCategoryByName(localOrgId, localHotelId, categoryName)?.id ?: continue
                val foodItem = menuDao.findFoodItemByNaturalKey(localOrgId, localHotelId, categoryId, foodItemName)
                    ?: continue
                val localFoodItemId = foodItem.id

                if (isDeleted) {
                    menuDao.getIngredientByRemoteId(remoteId)?.let { menuDao.deleteIngredient(it) }
                } else {
                    menuDao.upsertIngredientFromRemote(
                        remoteId = remoteId,
                        orgRemoteId = orgRemoteId,
                        hotelRemoteId = currentHotelRemoteId,
                        localOrgId = localOrgId,
                        localHotelId = localHotelId,
                        localFoodItemId = localFoodItemId,
                        name = name,
                        unit = unit,
                        quantity = quantity,
                        updatedAt = updatedAt
                    )
                }
            }
        }
    }

    // =========================================================================
    // PULL: Firestore -> Room  (Bookings)
    // =========================================================================

    private fun seedBookingsFromCloudIfReady() {
        val col = bookingsCol() ?: return
        col.get()
            .addOnSuccessListener { snap -> applyBookingsSnapshot(snap) }
            .addOnFailureListener { e -> Log.e("Sync", "seedBookingsFromCloud failed", e) }
    }

    private fun startBookingsListenerIfReady() {
        val col = bookingsCol() ?: return
        bookingsListener = col.addSnapshotListener { snap, e ->
            if (e != null || snap == null) { Log.e("Sync", "Bookings listen error", e); return@addSnapshotListener }
            applyBookingsSnapshot(snap)
        }
    }

    private fun applyBookingsSnapshot(snap: QuerySnapshot) {
        scope.launch(Dispatchers.IO) {
            val bookingDao = room.bookingDao()
            val hotelDao = room.hotelDao()
            val localHotelId = hotelRemoteId?.let { rid -> hotelDao.getByRemoteId(rid)?.hotelId } ?: 0L
            val currentHotelRemoteId = hotelRemoteId ?: return@launch

            val localList = bookingDao.getAllBookingsForHotel(localOrgId, localHotelId).first()

            for (doc in snap.documents) {
                if (doc.metadata.hasPendingWrites()) continue

                val pushedAt = recentBookingPushes[doc.id]
                if (pushedAt != null) {
                    val now = System.currentTimeMillis()
                    if (now - pushedAt < BOOKING_SNAPSHOT_SUPPRESSION_MS) {
                        continue
                    } else {
                        recentBookingPushes.remove(doc.id)
                    }
                }

                val remoteId = doc.id
                val isDeleted = doc.getBoolean("isDeleted") == true
                val updatedAt = readUpdatedAt(doc.get("updatedAt"))

                val roomIdForMatch = (doc.get("roomId") as? Number)?.toLong()
                val guestNameForMatch = doc.getString("guestName")
                val checkInForMatch = (doc.get("checkInDate") as? com.google.firebase.Timestamp)?.toDate()
                    ?: Date((doc.get("checkInDate") as? Number)?.toLong() ?: 0L)

                val match = localList.firstOrNull { it.remoteId == remoteId }
                    ?: localList.firstOrNull {
                        roomIdForMatch != null &&
                                guestNameForMatch != null &&
                                it.roomid == roomIdForMatch &&
                                it.guestName.equals(guestNameForMatch, ignoreCase = true) &&
                                it.checkInDate.time == checkInForMatch.time
                    }

                if (isDeleted) {
                    match?.let { bookingDao.deleteBooking(it) }
                    continue
                }

                if (match != null && updatedAt > 0L && match.updatedAt > 0L && updatedAt < match.updatedAt) {
                    continue
                }

                val guestName = guestNameForMatch ?: ""
                val guestMobile = doc.getString("guestMobile")?.ifBlank { null }
                val checkInDate = checkInForMatch
                val checkOutDate = (doc.get("checkOutDate") as? com.google.firebase.Timestamp)?.toDate()
                    ?: Date((doc.get("checkOutDate") as? Number)?.toLong() ?: 0L)
                val numAdults = (doc.get("numAdults") as? Number)?.toInt() ?: 0
                val numKids = (doc.get("numKids") as? Number)?.toInt() ?: 0
                val roomId = roomIdForMatch ?: 0L
                val roomIds = (doc.get("roomIds") as? List<*>)?.mapNotNull { (it as? Number)?.toLong() }

                val finalPrice = asDouble(doc.get("finalPrice"))
                val advancePaid = asDouble(doc.get("advancePaid"))
                val balance = asDouble(doc.get("balance"))

                val paymentStatus = when ((doc.getString("paymentStatus") ?: "NOT_PAID").uppercase(Locale.ROOT)) {
                    "FULLY_PAID" -> PaymentStatus.FULLY_PAID
                    "PARTIALLY_PAID" -> PaymentStatus.PARTIALLY_PAID
                    else -> PaymentStatus.NOT_PAID
                }

                val statusFromCloudRaw = doc.getString("status")?.uppercase(Locale.ROOT)
                var status = when (statusFromCloudRaw) {
                    "CHECKED_IN" -> BookingStatus.CHECKED_IN
                    "CHECKED_OUT" -> BookingStatus.CHECKED_OUT
                    null, "" -> match?.status ?: BookingStatus.CHECKED_OUT
                    else -> BookingStatus.CHECKED_OUT
                }

                var shouldPushBack = false
                if (match?.status == BookingStatus.CHECKED_OUT && status == BookingStatus.CHECKED_IN) {
                    status = BookingStatus.CHECKED_OUT
                    shouldPushBack = true
                }

                val notes = doc.getString("notes")?.ifBlank { null }

                val model = Booking(
                    id = match?.id ?: 0,
                    organizationId = localOrgId,
                    hotelId = localHotelId,
                    guestName = guestName,
                    guestMobile = guestMobile,
                    checkInDate = checkInDate,
                    checkOutDate = checkOutDate,
                    numAdults = numAdults,
                    numKids = numKids,
                    roomid = roomId,
                    roomids = roomIds,
                    finalPrice = finalPrice,
                    advancePaid = advancePaid,
                    balance = balance,
                    paymentStatus = paymentStatus,
                    notes = notes,
                    status = status,
                    remoteId = remoteId,
                    orgRemoteId = orgRemoteId,
                    hotelRemoteId = currentHotelRemoteId,
                    updatedAt = updatedAt,
                    isDeleted = false
                )

                if (match == null) {
                    bookingDao.insertBooking(model)
                } else {
                    bookingDao.updateBooking(model)
                }

                if (shouldPushBack) {
                    val corrected = model.copy(updatedAt = System.currentTimeMillis(), status = BookingStatus.CHECKED_OUT)
                    bookingDao.updateBooking(corrected)
                    pushBooking(corrected)
                }
            }
        }
    }

    // =========================================================================
    // PULL: Firestore -> Room  (Orders)
    // =========================================================================

    private fun seedOrdersFromCloudIfReady() {
        val col = ordersCol() ?: return
        col.get()
            .addOnSuccessListener { snap -> applyOrdersSnapshot(snap) }
            .addOnFailureListener { e -> Log.e("Sync", "seedOrdersFromCloud failed", e) }
    }

    private fun startOrdersListenerIfReady() {
        val col = ordersCol() ?: return
        ordersListener = col.addSnapshotListener { snap, e ->
            if (e != null || snap == null) { Log.e("Sync", "Orders listen error", e); return@addSnapshotListener }
            applyOrdersSnapshot(snap)
        }
    }

    private fun applyOrdersSnapshot(snap: QuerySnapshot) {
        scope.launch(Dispatchers.IO) {
            val orderDao = room.orderDao()
            val hotelDao = room.hotelDao()
            val localHotelId = hotelRemoteId?.let { rid -> hotelDao.getByRemoteId(rid)?.hotelId } ?: 0L
            val currentHotelRemoteId = hotelRemoteId ?: return@launch

            for (doc in snap.documents) {
                if (doc.metadata.hasPendingWrites()) continue

                val remoteId = doc.id
                val isDeleted = doc.getBoolean("isDeleted") == true
                val updatedAt = readUpdatedAt(doc.get("updatedAt"))

                if (isDeleted) {
                    orderDao.deleteByRemoteId(remoteId)
                    continue
                }

                val bedroomId = (doc.get("bedroomId") as? Number)?.toLong() ?: 0L
                val bookingId = (doc.get("bookingId") as? Number)?.toInt() ?: 0
                val totalAmount = (doc.get("totalAmount") as? Number)?.toDouble() ?: 0.0
                val note = doc.getString("note")
                val timestamp = readMillis(doc.get("timestamp"))
                val orderNumber = doc.getString("orderNumber") ?: continue
                val status = doc.getString("status") ?: "PLACED"
                val deliveredTimestamp = readMillisOrNull(doc.get("deliveredTimestamp"))
                val guestName = doc.getString("guestName") ?: ""
                val roomName = doc.getString("roomName") ?: ""

                orderDao.upsertFromRemote(
                    remoteId = remoteId,
                    orgRemoteId = orgRemoteId,
                    hotelRemoteId = currentHotelRemoteId,
                    localOrgId = localOrgId,
                    localHotelId = localHotelId,
                    bedroomId = bedroomId,
                    bookingId = bookingId,
                    totalAmount = totalAmount,
                    note = note,
                    timestamp = timestamp,
                    orderNumber = orderNumber,
                    status = status,
                    deliveredTimestamp = deliveredTimestamp,
                    guestName = guestName,
                    roomName = roomName,
                    updatedAt = updatedAt
                )
            }
        }
    }

    // =========================================================================
    // PUSH
    // =========================================================================

    //Hotel
    fun pushHotel(local: Hotel) {
        scope.launch(Dispatchers.IO) {
            val docId = local.remoteId ?: "${orgRemoteId}_${local.code}"
            val data = mapOf(
                "orgRemoteId" to orgRemoteId,
                "name" to local.name,
                "gstNumber" to (local.gstNumber ?: ""),
                "address" to local.address,
                "code" to local.code,
                "updatedAt" to FieldValue.serverTimestamp(),
                "isDeleted" to false
            )
            hotelsCol().document(docId)
                .set(data, SetOptions.merge())
                .addOnSuccessListener {
                    scope.launch(Dispatchers.IO) {
                        room.hotelDao().update(
                            local.copy(
                                remoteId = docId,
                                orgRemoteId = orgRemoteId,
                                updatedAt = System.currentTimeMillis(),
                                isDeleted = false
                            )
                        )
                    }
                }
                .addOnFailureListener { e -> Log.e("Sync", "pushHotel failed", e) }
        }
    }

    fun deleteHotel(remoteId: String) {
        hotelsCol().document(remoteId)
            .set(mapOf("isDeleted" to true, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
    }

    //Role

    fun pushRole(roleName: String) {
        scope.launch(Dispatchers.IO) {
            try {
                val docId = "${orgRemoteId}_${slug(roleName)}"
                val data = hashMapOf(
                    "name" to roleName,
                    // IMPORTANT: flip/tie the flag explicitly so tombstones get revived
                    "isDeleted" to false,
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                )
                rolesCol().document(docId).set(data, com.google.firebase.firestore.SetOptions.merge())
            } catch (e: Exception) {
                android.util.Log.e("Sync", "pushRole failed", e)
            }
        }
    }

    fun deleteRoleByName(roleName: String) {
        scope.launch(Dispatchers.IO) {
            try {
                val docId = "${orgRemoteId}_${slug(roleName)}"
                rolesCol().document(docId).set(
                    mapOf(
                        "isDeleted" to true,
                        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                    ),
                    com.google.firebase.firestore.SetOptions.merge()
                )
            } catch (e: Exception) {
                android.util.Log.e("Sync", "deleteRoleByName failed", e)
            }
        }
    }

    /** Optional helper to undelete a role if it got tombstoned. */
    fun undeleteRoleByName(roleName: String) {
        scope.launch(Dispatchers.IO) {
            try {
                val docId = "${orgRemoteId}_${slug(roleName)}"
                rolesCol().document(docId).set(
                    mapOf(
                        "isDeleted" to false,
                        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                    ),
                    com.google.firebase.firestore.SetOptions.merge()
                )
            } catch (e: Exception) {
                android.util.Log.e("Sync", "undeleteRoleByName failed", e)
            }
        }
    }


    //Bedroom
    fun pushBedroom(local: Bedroom) {
        val col = bedroomsCol() ?: return
        scope.launch(Dispatchers.IO) {
            val hotelRid = hotelRemoteId ?: return@launch
            val docId = local.remoteId ?: "${orgRemoteId}_${hotelRid}_${slug(local.roomName)}"
            val data = mapOf(
                "orgRemoteId" to orgRemoteId,
                "hotelRemoteId" to hotelRid,
                "roomName" to local.roomName,
                "updatedAt" to FieldValue.serverTimestamp(),
                "isDeleted" to false
            )
            col.document(docId)
                .set(data, SetOptions.merge())
                .addOnSuccessListener {
                    scope.launch(Dispatchers.IO) {
                        val match = room.bedroomDao().findByNaturalKey(
                            orgId = local.organizationId,
                            hotelId = local.hotelId,
                            roomName = local.roomName
                        )
                        match?.let {
                            room.bedroomDao().updateBedroom(
                                it.copy(
                                    remoteId = docId,
                                    orgRemoteId = orgRemoteId,
                                    hotelRemoteId = hotelRid,
                                    updatedAt = System.currentTimeMillis(),
                                    isDeleted = false
                                )
                            )
                        }
                    }
                }
                .addOnFailureListener { e -> Log.e("Sync", "pushBedroom failed", e) }
        }
    }

    fun deleteBedroom(remoteId: String) {
        bedroomsCol()?.document(remoteId)
            ?.set(mapOf("isDeleted" to true, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
    }

    //FoodCategory
    fun pushCategory(local: FoodCategory) {
        val col = categoriesCol() ?: return
        scope.launch(Dispatchers.IO) {
            val hotelRid = hotelRemoteId ?: return@launch
            val docId = "${orgRemoteId}_${hotelRid}_${slug(local.name)}"
            val data = mapOf(
                "orgRemoteId" to orgRemoteId,
                "hotelRemoteId" to hotelRid,
                "name" to local.name,
                "updatedAt" to FieldValue.serverTimestamp(),
                "isDeleted" to false
            )
            col.document(docId).set(data, SetOptions.merge())
                .addOnFailureListener { e -> Log.e("Sync", "pushCategory failed", e) }
        }
    }

    fun deleteCategoryByName(categoryName: String) {
        val col = categoriesCol() ?: return
        val hotelRid = hotelRemoteId ?: return
        val docId = "${orgRemoteId}_${hotelRid}_${slug(categoryName)}"
        col.document(docId)
            .set(mapOf("isDeleted" to true, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
    }


    //FoodItem
    fun pushFoodItem(local: FoodItem, categoryName: String) {
        val col = itemsCol() ?: return
        scope.launch(Dispatchers.IO) {
            val hotelRid = hotelRemoteId ?: return@launch
            val docId = local.remoteId ?: "${orgRemoteId}_${hotelRid}_${slug(categoryName)}_${slug(local.name)}"
            val data = mapOf(
                "orgRemoteId" to orgRemoteId,
                "hotelRemoteId" to hotelRid,
                "categoryName" to categoryName,
                "name" to local.name,
                "cost" to local.cost,
                "gst" to local.gst,
                "hsnCode" to local.hsnCode,
                "updatedAt" to FieldValue.serverTimestamp(),
                "isDeleted" to false
            )
            col.document(docId).set(data, SetOptions.merge())
                .addOnSuccessListener {
                    scope.launch(Dispatchers.IO) {
                        room.foodMenuDao()
                            .getFoodItemById(local.id, local.organizationId, local.hotelId)
                            ?.let { current ->
                                room.foodMenuDao().updateFoodItem(
                                    current.copy(
                                        remoteId = docId,
                                        orgRemoteId = orgRemoteId,
                                        hotelRemoteId = hotelRid,
                                        updatedAt = System.currentTimeMillis(),
                                        isDeleted = false
                                    )
                                )
                            }
                    }
                }
                .addOnFailureListener { e -> Log.e("Sync", "pushFoodItem failed", e) }
        }
    }

    fun deleteFoodItem(remoteId: String) {
        itemsCol()?.document(remoteId)
            ?.set(mapOf("isDeleted" to true, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
    }

    //Ingredient
    fun pushIngredient(local: Ingredient, foodItemName: String, categoryName: String) {
        val col = ingredientsCol() ?: return
        scope.launch(Dispatchers.IO) {
            val hotelRid = hotelRemoteId ?: return@launch
            val docId = local.remoteId
                ?: "${orgRemoteId}_${hotelRid}_${slug(categoryName)}_${slug(foodItemName)}_${slug(local.name)}"
            val data = mapOf(
                "orgRemoteId" to orgRemoteId,
                "hotelRemoteId" to hotelRid,
                "categoryName" to categoryName,
                "foodItemName" to foodItemName,
                "name" to local.name,
                "unit" to local.unit,
                "quantity" to local.quantity,
                "updatedAt" to FieldValue.serverTimestamp(),
                "isDeleted" to false
            )
            col.document(docId).set(data, SetOptions.merge())
                .addOnFailureListener { e -> Log.e("Sync", "pushIngredient failed", e) }
        }
    }

    fun deleteIngredient(remoteId: String) {
        ingredientsCol()?.document(remoteId)
            ?.set(mapOf("isDeleted" to true, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
    }

    //Push Booking
    fun pushBooking(local: Booking) {
        val col = bookingsCol() ?: return
        scope.launch(Dispatchers.IO) {
            val hotelRid = hotelRemoteId ?: return@launch
            val docId = local.remoteId
                ?: "${orgRemoteId}_${hotelRid}_${local.roomid}_${local.checkInDate.time}"
            val data = mapOf(
                "orgRemoteId" to orgRemoteId,
                "hotelRemoteId" to hotelRid,
                "guestName" to local.guestName,
                "guestMobile" to (local.guestMobile ?: ""),
                "checkInDate" to com.google.firebase.Timestamp(Date(local.checkInDate.time)),
                "checkOutDate" to com.google.firebase.Timestamp(Date(local.checkOutDate.time)),
                "numAdults" to local.numAdults,
                "numKids" to local.numKids,
                "roomId" to local.roomid,
                "roomIds" to (local.roomids ?: emptyList<Long>()),
                "finalPrice" to local.finalPrice,
                "advancePaid" to local.advancePaid,
                "balance" to local.balance,
                "paymentStatus" to local.paymentStatus.name,
                "notes" to (local.notes ?: ""),
                "status" to local.status.name,
                "updatedAt" to FieldValue.serverTimestamp(),
                "isDeleted" to false
            )
            col.document(docId).set(data, SetOptions.merge())
                .addOnSuccessListener {
                    recentBookingPushes[docId] = System.currentTimeMillis()
                    scope.launch(Dispatchers.IO) {
                        room.bookingDao().updateBooking(
                            local.copy(
                                remoteId = docId,
                                orgRemoteId = orgRemoteId,
                                hotelRemoteId = hotelRid,
                                updatedAt = System.currentTimeMillis(),
                                isDeleted = false
                            )
                        )
                    }
                }
                .addOnFailureListener { e -> Log.e("Sync", "pushBooking failed", e) }
        }
    }

    fun deleteBooking(remoteId: String) {
        bookingsCol()?.document(remoteId)
            ?.set(mapOf("isDeleted" to true, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
    }

    //Push Order
    fun pushOrder(order: Order) = pushOrder(order, emptyList())
    fun pushOrder(order: Order, items: List<OrderItem>) {
        val col = ordersCol() ?: return
        scope.launch(Dispatchers.IO) {
            val hotelRid = hotelRemoteId ?: return@launch
            val docId = order.remoteId ?: "${orgRemoteId}_${hotelRid}_${slug(order.orderNumber)}"
            val data = mapOf(
                "orgRemoteId" to orgRemoteId,
                "hotelRemoteId" to hotelRid,
                "bedroomId" to order.bedroomId,
                "bookingId" to order.bookingId,
                "totalAmount" to order.totalAmount,
                "note" to (order.note ?: ""),
                "timestamp" to order.timestamp,
                "orderNumber" to order.orderNumber,
                "status" to order.status,
                "deliveredTimestamp" to (order.deliveredTimestamp ?: FieldValue.delete()),
                "guestName" to order.guestName,
                "roomName" to order.roomName,
                "updatedAt" to FieldValue.serverTimestamp(),
                "isDeleted" to false
            )
            col.document(docId).set(data, SetOptions.merge())
                .addOnSuccessListener {
                    scope.launch(Dispatchers.IO) {
                        room.orderDao().updateOrder(
                            order.copy(
                                remoteId = docId,
                                orgRemoteId = orgRemoteId,
                                hotelRemoteId = hotelRid,
                                updatedAt = System.currentTimeMillis(),
                                isDeleted = false
                            )
                        )
                    }
                    val itemsCol = col.document(docId).collection("items")
                    items.forEach { it ->
                        val itemDocId = "${docId}_${slug(it.name)}"
                        val itemData = mapOf(
                            "orgRemoteId" to orgRemoteId,
                            "hotelRemoteId" to hotelRid,
                            "orderRemoteId" to docId,
                            "orderNumber" to order.orderNumber,
                            "name" to it.name,
                            "quantity" to it.quantity,
                            "cost" to it.cost,
                            "gst" to it.gst,
                            "hsnCode" to it.hsnCode,
                            "updatedAt" to FieldValue.serverTimestamp(),
                            "isDeleted" to false
                        )
                        itemsCol.document(itemDocId).set(itemData, SetOptions.merge())
                    }
                }
                .addOnFailureListener { e -> Log.e("Sync", "pushOrder failed", e) }
        }
    }

    fun deleteOrder(remoteId: String) {
        ordersCol()?.document(remoteId)
            ?.set(
                mapOf(
                    "isDeleted" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
    }


    // USERS — PUSH (Manager edits/deletes → Firestore)
    fun pushUserProfile(local: User, permissions: List<String> = emptyList()) {
        scope.launch(Dispatchers.IO) {
            try {
                val email0 = (local.email ?: local.username)?.trim() ?: return@launch
                val email = email0.lowercase(Locale.ROOT) // normalize

                val q = usersCol().whereEqualTo("email", email).limit(1).get().await()
                val updates = hashMapOf<String, Any>(
                    "email" to email,
                    "name" to (local.name ?: ""),
                    "roles" to listOf(local.role ?: "Staff"),
                    "hotelId" to (local.hotelId ?: -1L),
                    "permissions" to permissions,
                    "organizationId" to orgRemoteId,
                    "active" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )

                if (!q.isEmpty) {
                    q.documents.first().reference.set(updates, SetOptions.merge())
                } else {
                    val docId = "profile-${slug(email)}"
                    usersCol().document(docId).set(updates, SetOptions.merge())
                }
            } catch (e: Exception) {
                Log.e("Sync", "pushUserProfile failed", e)
            }
        }
    }

    fun deactivateUserByEmail(email: String) {
        scope.launch(Dispatchers.IO) {
            try {
                val normalized = email.trim().lowercase(Locale.ROOT)
                if (normalized.isEmpty()) return@launch
                val q = usersCol().whereEqualTo("email", normalized).limit(1).get().await()
                if (!q.isEmpty) {
                    q.documents.first().reference.update(
                        mapOf(
                            "active" to false,
                            "isDeleted" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    val docId = "profile-${slug(normalized)}"
                    usersCol().document(docId).set(
                        mapOf(
                            "email" to normalized,
                            "active" to false,
                            "isDeleted" to true,
                            "organizationId" to orgRemoteId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).await()
                }
            } catch (e: Exception) {
                Log.e("Sync", "deactivateUserByEmail failed", e)
            }
        }
    }

    fun hardDeleteUserProfileByEmail(email: String) {
        scope.launch(Dispatchers.IO) {
            try {
                val normalized = email.trim().lowercase(Locale.ROOT)
                if (normalized.isEmpty()) return@launch
                val q = usersCol().whereEqualTo("email", normalized).limit(1).get().await()
                if (!q.isEmpty) {
                    q.documents.first().reference.delete().await()
                }
            } catch (e: Exception) {
                Log.e("Sync", "hardDeleteUserProfileByEmail failed", e)
            }
        }
    }

    // =========================================================================
    // Helpers
    // =========================================================================
    private fun slug(s: String): String =
        s.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

    private fun readUpdatedAt(raw: Any?): Long = when (raw) {
        is com.google.firebase.Timestamp -> raw.toDate().time
        is Long -> raw
        is Double -> raw.toLong()
        else -> 0L
    }

    private fun readMillis(raw: Any?): Long = when (raw) {
        is com.google.firebase.Timestamp -> raw.toDate().time
        is Number -> raw.toLong()
        else -> 0L
    }

    private fun readMillisOrNull(raw: Any?): Long? = when (raw) {
        is com.google.firebase.Timestamp -> raw.toDate().time
        is Number -> raw.toLong()
        else -> null
    }

    private fun asDouble(raw: Any?): Double = when (raw) {
        is Number -> raw.toDouble()
        is String -> raw.toDoubleOrNull() ?: 0.0
        else -> 0.0
    }
}
