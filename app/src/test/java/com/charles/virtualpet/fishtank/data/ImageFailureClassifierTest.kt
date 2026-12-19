package com.charles.virtualpet.fishtank.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Unit tests for [ImageFailureClassifier]: which download failures are treated
 * as transient (not recorded in Crashlytics) versus actionable bugs.
 *
 * Background: Crashlytics issue #43 tracked repeated
 * "java.net.SocketException - Software caused connection abort" reports from
 * the store image download in ImageCacheManager.getImage. Those are
 * environmental connection failures, in the same family as the DNS/connect
 * noise from issue #6, so the classifier must treat them as transient.
 */
class ImageFailureClassifierTest {
    @Test
    fun socketExceptionConnectionAbortIsTransient() {
        // The exact failure from Crashlytics issue #43.
        assertTrue(ImageFailureClassifier.isTransient(SocketException("Software caused connection abort")))
    }

    @Test
    fun socketFamilyAndDnsFailuresAreTransient() {
        assertTrue(ImageFailureClassifier.isTransient(ConnectException("Connection refused")))
        assertTrue(ImageFailureClassifier.isTransient(SocketTimeoutException("timeout")))
        assertTrue(ImageFailureClassifier.isTransient(UnknownHostException("Unable to resolve host")))
        assertTrue(ImageFailureClassifier.isTransient(NoRouteToHostException("No route to host")))
        assertTrue(ImageFailureClassifier.isTransient(InterruptedIOException("stream closed")))
    }

    @Test
    fun plainIoExceptionIsTransient() {
        // Safety net: unexpected IO failures from the cache download are
        // environmental too and must not become Crashlytics noise.
        assertTrue(ImageFailureClassifier.isTransient(IOException("stream error")))
    }

    @Test
    fun cancellationIsTransient() {
        assertTrue(ImageFailureClassifier.isTransient(kotlinx.coroutines.CancellationException("cancelled")))
    }

    @Test
    fun programmingErrorsAreNotTransient() {
        assertFalse(ImageFailureClassifier.isTransient(IllegalArgumentException("bad arg")))
        assertFalse(ImageFailureClassifier.isTransient(NullPointerException("npe")))
        assertFalse(ImageFailureClassifier.isTransient(IllegalStateException("bad state")))
    }
}