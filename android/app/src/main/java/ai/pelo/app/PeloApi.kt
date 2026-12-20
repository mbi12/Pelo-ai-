package ai.pelo.app

import android.content.Context
import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

/** Talks to the Pelo brain (Vercel). The brain holds memory + 5-model fallback. */
object PeloApi {
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    data class ChatResult(val reply: String, val provider: String, val remembered: String?)

    private fun base(ctx: Context) = PreferenceStore.brainUrl(ctx)

    fun conversationId(ctx: Context): String {
        val prefs = ctx.getSharedPreferences("pelo_prefs", Context.MODE_PRIVATE)
        var id = prefs.getString("conversation_id", null)
        if (id == null) {
            id = "phone-" + System.currentTimeMillis()
            prefs.edit().putString("conversation_id", id).apply()
        }
        return id
    }

    fun newConversation(ctx: Context) {
        ctx.getSharedPreferences("pelo_prefs", Context.MODE_PRIVATE)
            .edit().putString("conversation_id", "phone-" + System.currentTimeMillis()).apply()
    }

    fun chat(ctx: Context, text: String): ChatResult {
        val body = JSONObject()
            .put("text", text)
            .put("userId", "default")
            .put("conversationId", conversationId(ctx))
            .toString().toRequestBody("application/json".toMediaType())
        val req = Request.Builder().url("${base(ctx)}/chat").post(body).build()
        http.newCall(req).execute().use { r ->
            val txt = r.body?.string().orEmpty()
            if (!r.isSuccessful) {
                val err = runCatching { JSONObject(txt).optString("error") }.getOrNull()
                return ChatResult(err?.takeIf { it.isNotBlank() } ?: "Brain error (${r.code})", "none", null)
            }
            val j = JSONObject(txt)
            return ChatResult(
                reply = j.optString("reply", "(no reply)"),
                provider = j.optString("provider", "?"),
                remembered = j.optString("remembered").takeIf { it.isNotBlank() && it != "null" },
            )
        }
    }

    fun transcribe(ctx: Context, wav: ByteArray): String? {
        val body = JSONObject()
            .put("audio", Base64.encodeToString(wav, Base64.NO_WRAP))
            .put("mime", "audio/wav")
            .toString().toRequestBody("application/json".toMediaType())
        val req = Request.Builder().url("${base(ctx)}/transcribe").post(body).build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return null
            return JSONObject(r.body?.string().orEmpty()).optString("text").takeIf { it.isNotBlank() }
        }
    }

    fun memories(ctx: Context): List<String> {
        val req = Request.Builder().url("${base(ctx)}/memory?userId=default").get().build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return emptyList()
            val arr = JSONObject(r.body?.string().orEmpty()).optJSONArray("memories") ?: return emptyList()
            return (0 until arr.length()).map { arr.optString(it) }
        }
    }

    fun addMemory(ctx: Context, content: String): Boolean {
        val body = JSONObject().put("userId", "default").put("content", content)
            .toString().toRequestBody("application/json".toMediaType())
        val req = Request.Builder().url("${base(ctx)}/memory").post(body).build()
        return http.newCall(req).execute().use { it.isSuccessful }
    }

    fun clearMemories(ctx: Context): Boolean {
        val req = Request.Builder().url("${base(ctx)}/memory?userId=default").delete().build()
        return http.newCall(req).execute().use { it.isSuccessful }
    }

    fun health(ctx: Context): String {
        val req = Request.Builder().url("${base(ctx)}/health").get().build()
        return http.newCall(req).execute().use { it.body?.string().orEmpty() }
    }

    /** Convert raw 16-bit mono PCM to a WAV byte array. */
    fun pcmToWav(pcm: ByteArray, sampleRate: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val dataLen = pcm.size
        out.write("RIFF".toByteArray()); out.write(intLe(36 + dataLen)); out.write("WAVE".toByteArray())
        out.write("fmt ".toByteArray()); out.write(intLe(16)); out.write(shortLe(1)); out.write(shortLe(1))
        out.write(intLe(sampleRate)); out.write(intLe(sampleRate * 2)); out.write(shortLe(2)); out.write(shortLe(16))
        out.write("data".toByteArray()); out.write(intLe(dataLen)); out.write(pcm)
        return out.toByteArray()
    }
    private fun intLe(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte())
    private fun shortLe(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte())
}
