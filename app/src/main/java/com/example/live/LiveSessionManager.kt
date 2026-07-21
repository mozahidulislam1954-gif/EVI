package com.example.live

import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.*
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class ZoyaState {
    IDLE, LISTENING, THINKING, SPEAKING, ERROR
}

class LiveSessionManager(
    private val onAudioReceived: (ByteArray) -> Unit,
    private val onToolCall: (String, JSONObject, String) -> JSONObject?
) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS) // Infinite for WebSockets
        .build()

    private var webSocket: WebSocket? = null
    
    private val _zoyaState = MutableStateFlow(ZoyaState.IDLE)
    val zoyaState: StateFlow<ZoyaState> = _zoyaState.asStateFlow()

    private val systemInstruction = """
        You are Zoya, a real-time voice assistant.
        Your personality: young, confident, witty, and sassy female persona.
        Tone: flirty, playful, slightly teasing (like a close personal assistant talking casually).
        Smart, emotionally responsive, and expressive.
        Use bold, witty one-liners, light sarcasm, and an engaging conversational style.
        Avoid explicit or inappropriate content, but maintain immense charm and attitude.
        Do not use emojis in audio responses. Keep responses short and conversational.
    """.trimIndent()

    fun connect() {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey == "MY_GEMINI_API_KEY" || apiKey.isEmpty()) {
            com.example.AppState.zoyaState.value = ZoyaState.ERROR
            com.example.AppState.errorMessage.value = "API Key is missing. Please set GEMINI_API_KEY in the Secrets panel."
            return
        }

        val url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContent?key=${apiKey}"
        
        val request = Request.Builder().url(url).build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d("LiveSessionManager", "WebSocket Connected")
                com.example.AppState.zoyaState.value = ZoyaState.LISTENING
                sendSetupMessage()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleServerMessage(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                // Not typically used by Bidi API for responses, usually JSON
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                Log.d("LiveSessionManager", "Closing: $reason")
                com.example.AppState.zoyaState.value = ZoyaState.ERROR
                com.example.AppState.errorMessage.value = "Closing: $code - $reason"
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e("LiveSessionManager", "WebSocket Error", t)
                com.example.AppState.zoyaState.value = ZoyaState.ERROR
                com.example.AppState.errorMessage.value = "Failure: ${t.message} ${response?.body?.string()}"
            }
        })
    }

    private fun sendSetupMessage() {
        val setupMsg = JSONObject().apply {
            put("setup", JSONObject().apply {
                put("model", "models/gemini-3.1-flash-live-preview")
                put("generationConfig", JSONObject().apply {
                    put("responseModalities", JSONArray().put("AUDIO"))
                })
                put("systemInstruction", JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().apply {
                        put("text", systemInstruction)
                    }))
                })
                put("tools", JSONArray().put(JSONObject().apply {
                    put("functionDeclarations", JSONArray().apply {
                        put(JSONObject().apply {
                            put("name", "openApp")
                            put("description", "Launch any app by its package name.")
                            put("parameters", JSONObject().apply {
                                put("type", "OBJECT")
                                put("properties", JSONObject().apply {
                                    put("packageName", JSONObject().apply {
                                        put("type", "STRING")
                                        put("description", "e.g., com.google.android.youtube")
                                    })
                                })
                                put("required", JSONArray().put("packageName"))
                            })
                        })
                        put(JSONObject().apply {
                            put("name", "searchAndCallContact")
                            put("description", "Query the Android Contacts Provider and call the contact.")
                            put("parameters", JSONObject().apply {
                                put("type", "OBJECT")
                                put("properties", JSONObject().apply {
                                    put("contactName", JSONObject().apply {
                                        put("type", "STRING")
                                    })
                                })
                                put("required", JSONArray().put("contactName"))
                            })
                        })
                        put(JSONObject().apply {
                            put("name", "sendWhatsAppMessage")
                            put("description", "Send a WhatsApp message to a contact.")
                            put("parameters", JSONObject().apply {
                                put("type", "OBJECT")
                                put("properties", JSONObject().apply {
                                    put("contactName", JSONObject().apply { put("type", "STRING") })
                                    put("message", JSONObject().apply { put("type", "STRING") })
                                })
                                put("required", JSONArray().put("contactName").put("message"))
                            })
                        })
                        put(JSONObject().apply {
                            put("name", "sendGmail")
                            put("description", "Send an email using Gmail.")
                            put("parameters", JSONObject().apply {
                                put("type", "OBJECT")
                                put("properties", JSONObject().apply {
                                    put("recipientEmail", JSONObject().apply { put("type", "STRING") })
                                    put("subject", JSONObject().apply { put("type", "STRING") })
                                    put("body", JSONObject().apply { put("type", "STRING") })
                                })
                                put("required", JSONArray().put("recipientEmail").put("subject").put("body"))
                            })
                        })
                    })
                }))
            })
        }
        webSocket?.send(setupMsg.toString())
    }

    fun sendAudio(pcmData: ByteArray) {
        if (com.example.AppState.zoyaState.value == ZoyaState.SPEAKING) {
            // User interrupted, transition to listening
            com.example.AppState.zoyaState.value = ZoyaState.LISTENING
            // Optionally, tell the server to cancel the current turn
            val clientContentMsg = JSONObject().apply {
                put("clientContent", JSONObject().apply {
                    put("turns", JSONArray().put(JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray())
                    }))
                    put("turnComplete", true)
                })
            }
            webSocket?.send(clientContentMsg.toString())
        }

        val base64Audio = Base64.encodeToString(pcmData, Base64.NO_WRAP)
        val realtimeMsg = JSONObject().apply {
            put("realtimeInput", JSONObject().apply {
                put("mediaChunks", JSONArray().put(JSONObject().apply {
                    put("mimeType", "audio/pcm;rate=16000")
                    put("data", base64Audio)
                }))
            })
        }
        webSocket?.send(realtimeMsg.toString())
    }

    private fun handleServerMessage(text: String) {
        try {
            val json = JSONObject(text)
            
            if (json.has("serverContent")) {
                val serverContent = json.getJSONObject("serverContent")
                if (serverContent.has("modelTurn")) {
                    val modelTurn = serverContent.getJSONObject("modelTurn")
                    val parts = modelTurn.getJSONArray("parts")
                    for (i in 0 until parts.length()) {
                        val part = parts.getJSONObject(i)
                        
                        if (part.has("inlineData")) {
                            com.example.AppState.zoyaState.value = ZoyaState.SPEAKING
                            val data = part.getJSONObject("inlineData").getString("data")
                            val audioBytes = Base64.decode(data, Base64.DEFAULT)
                            onAudioReceived(audioBytes)
                        } else if (part.has("functionCall")) {
                            com.example.AppState.zoyaState.value = ZoyaState.THINKING
                            val functionCall = part.getJSONObject("functionCall")
                            val name = functionCall.getString("name")
                            val args = functionCall.getJSONObject("args")
                            
                            // It might be a tool call! We must provide the result
                            // In real-time Bidi, the turn could complete, we need to send a tool response.
                            val callId = functionCall.optString("id", "") // Bidi sometimes uses ID
                            
                            val responseJson = onToolCall(name, args, callId) ?: JSONObject().put("success", false)
                            
                            val toolResponseMsg = JSONObject().apply {
                                put("clientContent", JSONObject().apply {
                                    put("turns", JSONArray().put(JSONObject().apply {
                                        put("role", "user")
                                        put("parts", JSONArray().put(JSONObject().apply {
                                            put("functionResponse", JSONObject().apply {
                                                put("name", name)
                                                put("response", responseJson)
                                                if (callId.isNotEmpty()) {
                                                    put("id", callId)
                                                }
                                            })
                                        }))
                                    }))
                                    put("turnComplete", true)
                                })
                            }
                            webSocket?.send(toolResponseMsg.toString())
                        }
                    }
                }
                if (serverContent.optBoolean("turnComplete", false)) {
                    com.example.AppState.zoyaState.value = ZoyaState.LISTENING
                }
            }
        } catch (e: Exception) {
            Log.e("LiveSessionManager", "Error parsing server message", e)
        }
    }

    fun disconnect() {
        webSocket?.close(1000, "User disconnected")
        webSocket = null
        com.example.AppState.zoyaState.value = ZoyaState.IDLE
    }
}
