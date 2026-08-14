/*
 * This file is part of LiquidBounce (https://github.com/CCBlueX/LiquidBounce)
 *
 * Copyright (c) 2015 - 2026 CCBlueX
 *
 * LiquidBounce is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * LiquidBounce is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with LiquidBounce. If not, see <https://www.gnu.org/licenses/>.
 */

package net.ccbluex.liquidbounce.api.core

import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer

/**
 * OkHttp interceptor that reports download progress.
 *
 * This replaces the `OkHttpProgressInterceptor` that was previously provided by the
 * removed MCEF (browser) dependency, so download progress tracking (e.g. for the
 * marketplace) keeps working without the browser integration.
 */
class ProgressInterceptor(
    private val progressListener: ProgressListener? = null,
) : Interceptor {

    fun interface ProgressListener {
        fun update(bytesRead: Long, contentLength: Long, done: Boolean)
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalResponse = chain.proceed(chain.request())
        val body = originalResponse.body ?: return originalResponse

        return originalResponse.newBuilder()
            .body(ProgressResponseBody(body, progressListener))
            .build()
    }

    private class ProgressResponseBody(
        private val delegate: ResponseBody,
        private val progressListener: ProgressListener?,
    ) : ResponseBody() {
        private var contentLength = -1L

        override fun contentType() = delegate.contentType()

        override fun contentLength(): Long = delegate.contentLength()

        override fun source(): BufferedSource {
            if (contentLength == -1L) {
                contentLength = delegate.contentLength()
            }

            return object : ForwardingSource(delegate.source()) {
                private var totalBytesRead = 0L

                override fun read(sink: Buffer, byteCount: Long): Long {
                    val bytesRead = super.read(sink, byteCount)
                    val done = bytesRead == -1L
                    val current = if (done) totalBytesRead else totalBytesRead + bytesRead
                    progressListener?.update(current, contentLength, done)
                    if (!done) totalBytesRead += bytesRead
                    return bytesRead
                }
            }.buffer()
        }
    }
}
