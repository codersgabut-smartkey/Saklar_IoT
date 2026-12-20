package id.sarama.smartiot.data

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Shared lightweight OkHttpClient singleton so Blynk Cloud and ESP32 AP provisioning
 * reuse a single thread pool and connection pool to minimize RAM and thread overhead.
 */
object SharedHttpClient {
    val base: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .build()
    }
}
