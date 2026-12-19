package com.charles.virtualpet.fishtank.data

import android.content.Context
import com.google.firebase.crashlytics.FirebaseCrashlytics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InterruptedIOException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URL

/**
 * Classifies download failures so [ImageCacheManager.getImage] only records
 * genuinely actionable problems with Crashlytics.
 */
internal object ImageFailureClassifier {
    /**
     * Returns true for failures that are environmental or expected rather than
     * actionable bugs: offline/DNS/route problems, connection resets or aborts
     * ("Software caused connection abort"), timeouts and coroutine cancellation.
     *
     * The socket family (ConnectException, SocketTimeoutException,
     * SocketException, InterruptedIOException) and UnknownHostException are all
     * subclasses of java.io.IOException; keeping that as a safety net means
     * unexpected IO failures from the cache download also stay out of
     * Crashlytics. Only the narrow, explicitly-listed cases below are recorded.
     */
    fun isTransient(e: Throwable): Boolean = when (e) {
        is SocketException,
        is SocketTimeoutException,
        is java.net.ConnectException,
        is java.net.UnknownHostException,
        is java.net.NoRouteToHostException,
        is InterruptedIOException,
        is java.io.IOException,
        is kotlinx.coroutines.CancellationException -> true
        else -> false
    }
}

class ImageCacheManager(private val context: Context) {
    private val cacheDir = File(context.cacheDir, "store_images")
    
    init {
        // Create cache directory if it doesn't exist
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }
    }
    
    /**
     * Gets image from cache or downloads from URL (Imgur, Firebase Storage, etc.)
     * Returns the local file path if successful, null otherwise
     */
    suspend fun getImage(imageUrl: String, itemId: String): String? = withContext(Dispatchers.IO) {
        try {
            // Check cache first
            val cachedFile = File(cacheDir, "$itemId.jpg")
            if (cachedFile.exists()) {
                return@withContext cachedFile.absolutePath
            }
            
            // Download from URL (works with any HTTP/HTTPS URL)
            val url = URL(imageUrl)
            val connection = url.openConnection()
            connection.connect()
            
            val inputStream = connection.getInputStream()
            val bytes = inputStream.readBytes()
            inputStream.close()
            
            // Save to cache
            FileOutputStream(cachedFile).use { it.write(bytes) }
            
            cachedFile.absolutePath
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Never swallow coroutine cancellation — rethrow so the calling scope
            // tears down correctly. Recording this was the source of the recurring
            // JobCancellationException noise. (Crashlytics issue #7)
            throw e
        } catch (e: Exception) {
            // Transient network failures are environmental, not actionable bugs.
            // GaiException/UnknownHostException was the recurring EAI_NODATA
            // noise. (Crashlytics issue #6) SocketException "Software caused
            // connection abort" is the same family: a connection reset/aborted
            // by the remote side or a flaky network during store image download.
            // (Crashlytics issue #43)
            if (!ImageFailureClassifier.isTransient(e)) {
                FirebaseCrashlytics.getInstance().recordException(e)
            }
            null
        }
    }
    
    /**
     * Gets cached image file if it exists
     */
    fun getCachedImage(itemId: String): File? {
        val cachedFile = File(cacheDir, "$itemId.jpg")
        return if (cachedFile.exists()) cachedFile else null
    }
    
    /**
     * Clears the image cache
     */
    fun clearCache() {
        cacheDir.listFiles()?.forEach { it.delete() }
    }
    
    /**
     * Gets cache size in bytes
     */
    fun getCacheSize(): Long {
        return cacheDir.listFiles()?.sumOf { it.length() } ?: 0L
    }
}

