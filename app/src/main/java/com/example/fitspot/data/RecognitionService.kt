package com.example.fitspot.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import com.example.fitspot.BuildConfig
import com.example.fitspot.models.DetectedClothingItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

class RecognitionService {
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private val cache = mutableMapOf<String, List<DetectedClothingItem>>()

    suspend fun scanImageForApparel(context: Context, imageUri: Uri): List<DetectedClothingItem> = withContext(Dispatchers.IO) {
        val cacheKey = imageUri.toString()
        if (cache.containsKey(cacheKey)) {
            Log.d("FitSpot", "Using cached AI recognition for $cacheKey")
            return@withContext cache[cacheKey]!!
        }

        var lastErrorMsg = ""
        var lastErrorCode = -1

        val bitmap = getBitmapFromUri(context, imageUri)
        val resizedBitmap = resizeBitmap(bitmap, 512) 
        val base64Image = encodeImageToBase64(resizedBitmap)

        val prompt = """
            Analyze this image and identify the primary clothing items worn. 
            Return ONLY a JSON object with a single key 'items' containing an array of objects.
            Each object must have:
            - 'label' (String): A highly specific, retail-optimized e-commerce search query for Google Shopping to find this exact item or a very close match. Include gender (if obvious), color, material, pattern, style, and distinctive features (e.g., 'Mens vintage washed oversized blue denim trucker jacket' or 'Womens chunky white platform leather sneakers').
            - 'category' (String): Must be exactly one of: Jackets, Shirts, Pants, Footwear, Accessories, Other.
            - 'confidence' (Float): A number between 0.0 and 1.0 indicating your confidence.
        """.trimIndent()

        val jsonBody = JSONObject().apply {
            put("model", "gpt-4o-mini")
            put("response_format", JSONObject().apply { put("type", "json_object") })
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", JSONArray().apply {
                        put(JSONObject().apply {
                            put("type", "text")
                            put("text", prompt)
                        })
                        put(JSONObject().apply {
                            put("type", "image_url")
                            put("image_url", JSONObject().apply {
                                put("url", "data:image/jpeg;base64,$base64Image")
                            })
                        })
                    })
                })
            })
        }

        val requestBody = jsonBody.toString().toRequestBody("application/json".toMediaType())

        try {
            val url = "https://api.openai.com/v1/chat/completions"
            
            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer ${BuildConfig.OPENAI_API_KEY}")
                .post(requestBody)
                .build()

            val response = client.newCall(request).execute()
            val responseBodyStr = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                lastErrorCode = response.code
                lastErrorMsg = "OpenAI HTTP ${response.code}: $responseBodyStr"
                Log.e("FitSpot", lastErrorMsg)
            } else {
                val responseJson = JSONObject(responseBodyStr)
                val choices = responseJson.optJSONArray("choices")
                if (choices != null && choices.length() > 0) {
                    val contentStr = choices.getJSONObject(0).optJSONObject("message")?.optString("content", "{}") ?: "{}"
                    val contentJson = try { JSONObject(contentStr) } catch (_: Exception) { JSONObject() }
                    val jsonArray = contentJson.optJSONArray("items") ?: JSONArray()
                    
                    val items = mutableListOf<DetectedClothingItem>()
                    for (i in 0 until jsonArray.length()) {
                        val obj = jsonArray.getJSONObject(i)
                        items.add(
                            DetectedClothingItem(
                                id = UUID.randomUUID().toString(),
                                label = obj.optString("label", "Unknown Item"),
                                category = obj.optString("category", "Other"),
                                confidence = obj.optDouble("confidence", 0.0).toFloat()
                            )
                        )
                    }
                    
                    if (items.isNotEmpty()) {
                        cache[cacheKey] = items
                        return@withContext items
                    }
                    lastErrorMsg = "OpenAI returned invalid format: $contentStr"
                } else {
                    lastErrorMsg = "OpenAI returned empty choices array."
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            lastErrorMsg = e.message ?: "Unknown network error"
        }
        
        val userFriendlyMessage = when {
            lastErrorCode == 401 -> "Auth Error (401): The OpenAI API key provided in local.properties is invalid."
            lastErrorCode == 429 -> "Quota Error (429): Your OpenAI account has hit a rate limit or ran out of credits."
            lastErrorCode == 500 || lastErrorCode == 503 -> "Server Error ($lastErrorCode): OpenAI servers are currently busy."
            lastErrorMsg.contains("timeout", ignoreCase = true) -> "Network Error: The connection timed out while uploading the image. Please check your internet connection."
            else -> "Failed to identify apparel. Reason: $lastErrorMsg"
        }
        
        Log.e("FitSpot", userFriendlyMessage)
        throw Exception(userFriendlyMessage)
    }

    private fun getBitmapFromUri(context: Context, uri: Uri): Bitmap {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source)
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
    }

    private fun resizeBitmap(bitmap: Bitmap, maxSize: Int): Bitmap {
        var width = bitmap.width
        var height = bitmap.height
        
        if (width <= maxSize && height <= maxSize) return bitmap

        val bitmapRatio = width.toFloat() / height.toFloat()
        if (bitmapRatio > 1) {
            width = maxSize
            height = (width / bitmapRatio).toInt()
        } else {
            height = maxSize
            width = (height * bitmapRatio).toInt()
        }
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }
    
    private fun encodeImageToBase64(bitmap: Bitmap): String {
        val outputStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, outputStream)
        val byteArray = outputStream.toByteArray()
        return Base64.encodeToString(byteArray, Base64.NO_WRAP)
    }
}