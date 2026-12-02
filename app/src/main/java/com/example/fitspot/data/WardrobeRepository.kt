package com.example.fitspot.data

import android.util.Log
import com.example.fitspot.models.WardrobeItem
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class WardrobeRepository {
    private val db = FirebaseFirestore.getInstance()
    private val collection = db.collection("wardrobe")
    private val auth = FirebaseAuth.getInstance()
    
    private val currentUserId: String
        get() = auth.currentUser?.uid ?: ""

    fun getWardrobeItems(): Flow<List<WardrobeItem>> = callbackFlow {
        val uid = currentUserId
        if (uid.isEmpty()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        
        val subscription = collection.whereEqualTo("userId", uid).addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.e("FitSpot", "Error fetching wardrobe: ${error.message}")
                return@addSnapshotListener
            }
            if (snapshot != null) {
                val items = snapshot.toObjects(WardrobeItem::class.java)
                trySend(items)
            }
        }
        awaitClose { subscription.remove() }
    }

    fun updateWardrobeItemPrice(itemId: String, newPrice: String) {
        if (itemId.isBlank()) return
        collection.document(itemId)
            .update("price", newPrice)
            .addOnFailureListener { e ->
                Log.e("FitSpot", "Failed to update price: ${e.message}")
            }
    }

    fun addItem(item: WardrobeItem) {
        val itemWithUser = item.copy(userId = currentUserId)
        collection.add(itemWithUser).addOnFailureListener { 
            Log.e("FitSpot", "Failed to add item to Wardrobe: ${it.message}")
        }
    }

    fun updateItem(item: WardrobeItem) {
        if (item.id.isBlank()) return
        val itemWithUser = item.copy(userId = currentUserId)
        collection.document(item.id).set(itemWithUser).addOnFailureListener {
            Log.e("FitSpot", "Failed to update item: ${it.message}")
        }
    }

    fun deleteItem(itemId: String) {
        if (itemId.isBlank()) return
        collection.document(itemId).delete().addOnFailureListener {
            Log.e("FitSpot", "Failed to delete item: ${it.message}")
        }
    }
}