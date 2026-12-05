package com.example.fitspot.data

import android.util.Log
import com.example.fitspot.models.WardrobeItem
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class WardrobeRepository {
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val collection by lazy { db.collection("wardrobe") }
    private val auth by lazy { FirebaseAuth.getInstance() }

    fun getWardrobeItems(): Flow<List<WardrobeItem>> = callbackFlow {
        var registration: ListenerRegistration? = null

        val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            val uid = firebaseAuth.currentUser?.uid
            Log.d("FitSpotSave", "AuthStateListener triggered. UID = $uid")

            registration?.remove()

            if (uid.isNullOrEmpty()) {
                Log.d("FitSpotSave", "currentUser UID is null or empty, emitting empty list")
                trySend(emptyList())
            } else {
                registration = collection.whereEqualTo("userId", uid)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            Log.e("FitSpotSave", "Error fetching wardrobe: ${error.message}", error)
                            return@addSnapshotListener
                        }
                        if (snapshot != null) {
                            val items = snapshot.toObjects(WardrobeItem::class.java)
                            Log.d("FitSpotSave", "Fetched ${items.size} wardrobe items for UID: $uid")
                            trySend(items)
                        }
                    }
            }
        }

        auth.addAuthStateListener(authListener)

        awaitClose {
            auth.removeAuthStateListener(authListener)
            registration?.remove()
        }
    }

    fun updateWardrobeItemPrice(itemId: String, newPrice: String) {
        val uid = auth.currentUser?.uid
        if (itemId.isBlank() || uid.isNullOrEmpty()) {
            Log.e("FitSpotSave", "Cannot update price: itemId is blank or currentUser UID is null/empty!")
            return
        }
        collection.document(itemId)
            .update("price", newPrice)
            .addOnSuccessListener {
                Log.d("FitSpotSave", "Successfully updated price for item $itemId")
            }
            .addOnFailureListener { e ->
                Log.e("FitSpotSave", "Failed to update price for item $itemId: ${e.message}", e)
            }
    }

    fun addItem(item: WardrobeItem) {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrEmpty()) {
            Log.e("FitSpotSave", "Cannot add item to Wardrobe: currentUser UID is null or empty!")
            return
        }

        val itemWithUser = item.copy(userId = uid)
        Log.d("FitSpotSave", "Attempting to add item to Firestore: $itemWithUser")

        collection.add(itemWithUser)
            .addOnSuccessListener { docRef ->
                Log.d("FitSpotSave", "Successfully added item to Wardrobe with doc ID: ${docRef.id}")
            }
            .addOnFailureListener { e ->
                Log.e("FitSpotSave", "Failed to add item to Wardrobe: ${e.message}", e)
            }
    }

    fun updateItem(item: WardrobeItem) {
        val uid = auth.currentUser?.uid
        if (item.id.isBlank() || uid.isNullOrEmpty()) {
            Log.e("FitSpotSave", "Cannot update item: itemId is blank or currentUser UID is null/empty!")
            return
        }
        val itemWithUser = item.copy(userId = uid)
        collection.document(item.id).set(itemWithUser)
            .addOnSuccessListener {
                Log.d("FitSpotSave", "Successfully updated item ${item.id}")
            }
            .addOnFailureListener { e ->
                Log.e("FitSpotSave", "Failed to update item ${item.id}: ${e.message}", e)
            }
    }

    fun deleteItem(itemId: String) {
        val uid = auth.currentUser?.uid
        if (itemId.isBlank() || uid.isNullOrEmpty()) {
            Log.e("FitSpotSave", "Cannot delete item: itemId is blank or currentUser UID is null/empty!")
            return
        }
        collection.document(itemId).delete()
            .addOnSuccessListener {
                Log.d("FitSpotSave", "Successfully deleted item $itemId")
            }
            .addOnFailureListener { e ->
                Log.e("FitSpotSave", "Failed to delete item $itemId: ${e.message}", e)
            }
    }
}