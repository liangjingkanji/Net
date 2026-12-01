/*
 * MIT License
 *
 * Copyright (c) 2023 劉強東 https://github.com/liangjingkanji
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package com.drake.net.body

import android.os.SystemClock
import com.drake.net.component.Progress
import com.drake.net.interfaces.ProgressListener
import okhttp3.MediaType
import okhttp3.ResponseBody
import okio.*
import java.io.IOException
import java.util.concurrent.ConcurrentLinkedQueue

class NetResponseBody(
    private val body: ResponseBody,
    private val progressListeners: ConcurrentLinkedQueue<ProgressListener>? = null,
    private val complete: (() -> Unit)? = null
) : ResponseBody() {

    private val progress = progressListeners?.let { Progress() }
    private val bufferedSource by lazy { body.source().toProgress().buffer() }
    private val contentLength by lazy { body.contentLength() }

    override fun contentType(): MediaType? {
        return body.contentType()
    }

    override fun contentLength(): Long {
        return contentLength
    }

    override fun source(): BufferedSource {
        return bufferedSource
    }

    private fun Source.toProgress() = object : ForwardingSource(this) {
        private var readByteCount: Long = 0
        private var completed = false

        @Throws(IOException::class)
        override fun read(sink: Buffer, byteCount: Long): Long {
            try {
                val bytesRead = super.read(sink, byteCount)
                if (progress != null && !progress.finish) reportProgress(progress, bytesRead)
                if (bytesRead == -1L) finishReading()
                return bytesRead
            } catch (e: Exception) {
                finishReading()
                throw e
            }
        }

        private fun reportProgress(progress: Progress, bytesRead: Long) {
            val increment = bytesRead.coerceAtLeast(0)
            readByteCount += increment
            val currentElapsedTime = SystemClock.elapsedRealtime()
            val finished = readByteCount == contentLength || bytesRead == -1L
            progress.currentByteCount = readByteCount
            progress.totalByteCount = contentLength
            progress.finish = finished
            progressListeners?.forEach { listener ->
                listener.intervalByteCount += increment
                val interval = currentElapsedTime - listener.elapsedTime
                if (finished || interval >= listener.interval) {
                    progress.intervalByteCount = listener.intervalByteCount
                    progress.intervalTime = interval
                    listener.onProgress(progress)
                    listener.elapsedTime = currentElapsedTime
                    listener.intervalByteCount = 0L
                }
            }
        }

        @Throws(IOException::class)
        override fun close() {
            try {
                super.close()
            } finally {
                finishReading()
            }
        }

        private fun finishReading() {
            if (completed) return
            completed = true
            complete?.invoke()
        }
    }
}
