package com.example.fitspot.data

import android.net.Uri
import android.util.Log
import com.example.fitspot.BuildConfig
import com.example.fitspot.models.ShoppingProduct
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID

class ShoppingRepository {
    private val client = OkHttpClient()
    private val cache = mutableMapOf<String, List<ShoppingProduct>>()

    suspend fun getProductRecommendations(label: String): List<ShoppingProduct> = withContext(Dispatchers.IO) {
        val normalizedLabel = label.trim().lowercase()
        if (cache.containsKey(normalizedLabel)) {
            Log.d("FitSpotShop", "Using cached results for query: $normalizedLabel")
            return@withContext cache[normalizedLabel]!!
        }

        try {
            if (BuildConfig.SERPAPI_KEY.isBlank()) {
                Log.e("FitSpotShop", "SERPAPI_KEY is empty in BuildConfig!")
                throw Exception("SERPAPI_KEY is missing")
            }

            val encodedLabel = URLEncoder.encode(label, "UTF-8")
            val url = "https://serpapi.com/search.json?engine=google_shopping&q=$encodedLabel&api_key=${BuildConfig.SERPAPI_KEY}"
            
            Log.d("FitSpotShop", "Fetching SerpApi for query: $label")

            val request = Request.Builder()
                .url(url)
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                val preview = responseBody.take(500)
                Log.e("FitSpotShop", "SerpApi HTTP ${response.code}: $preview")
                throw Exception("SerpApi HTTP Error ${response.code}")
            }
            
            val jsonObject = JSONObject(responseBody)
            var shoppingResults = jsonObject.optJSONArray("shopping_results")
            
            if (shoppingResults == null) {
                Log.d("FitSpotShop", "shopping_results missing, attempting to fallback to inline_products")
                shoppingResults = jsonObject.optJSONArray("inline_products")
            }

            if (shoppingResults == null) {
                val preview = responseBody.take(500)
                Log.e("FitSpotShop", "No shopping_results or inline_products found: $preview")
                throw Exception("No products found in response.")
            }
            
            val products = mutableListOf<ShoppingProduct>()
            val maxItems = minOf(10, shoppingResults.length()) // Limit to top 10
            
            Log.d("FitSpotShop", "Successfully parsed $maxItems items from JSON")
            
            for (i in 0 until maxItems) {
                val item = shoppingResults.getJSONObject(i)
                products.add(
                    ShoppingProduct(
                        id = UUID.randomUUID().toString(),
                        title = item.optString("title", "Unknown Title"),
                        retailer = item.optString("source", "Unknown Retailer"),
                        price = item.optString("price", "Price N/A"),
                        imageUrl = item.optString("thumbnail", ""),
                        // Fallback from product_link to link safely
                        productUrl = item.optString("product_link", item.optString("link", ""))
                    )
                )
            }
            
            // Save to cache before returning
            cache[normalizedLabel] = products
            return@withContext products

        } catch (e: Exception) {
            Log.e("FitSpotShop", "Exception during SerpApi request: ${e.message}", e)
            throw e
        }
    }
}
