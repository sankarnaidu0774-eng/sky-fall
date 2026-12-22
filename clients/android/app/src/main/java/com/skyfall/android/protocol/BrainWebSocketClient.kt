package com.skyfall.android.protocol

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

interface BrainEventListener {
    fun onConnected()
    fun onDisconnected(reason: String)
    fun onMessage(type: String, payload: JSONObject)
    fun onError(error: String)
}

/**
 * WebSocket client connecting the Android app to `sky-fall serve` (default ws://10.0.2.2:8765 on emulator).
 */
class BrainWebSocketClient(
    private val listener: BrainEventListener
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private var socket: WebSocket? = null

    val isConnected: Boolean
        get() = socket != null

    fun connect(url: String) {
        disconnect()
        val request = Request.Builder().url(url).build()
        socket = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(SkyFallProtocol.buildHello())
                listener.onConnected()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val json = JSONObject(text)
                    val type = json.optString("type", "unknown")
                    listener.onMessage(type, json)
                } catch (e: Exception) {
                    listener.onError("Invalid JSON from brain: ${e.message}")
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                socket = null
                listener.onDisconnected(reason.ifBlank { "Closed ($code)" })
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                socket = null
                listener.onError(t.message ?: "Unable to reach Sky-Fall brain")
                listener.onDisconnected("Disconnected")
            }
        })
    }

    fun send(rawJson: String): Boolean {
        return socket?.send(rawJson) ?: false
    }

    fun disconnect() {
        socket?.close(1000, "Client closed")
        socket = null
    }
}
