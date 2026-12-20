package ai.pelo.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/**
 * Foreground service: keeps Pelo alive (EMUI kills background services otherwise),
 * records mic audio when asked, and sends it to the Pelo brain.
 */
class VoiceService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http = OkHttpClient.Builder().build()
    @Volatile private var recording = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val ch = NotificationChannel(CHANNEL, "Pelo", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, notification("Pelo is ready"))
        when (intent?.action) {
            ACTION_LISTEN -> scope.launch { listenOnce() }
        }
        return START_STICKY
    }

    private fun notification(text: String): Notification =
        Notification.Builder(this, CHANNEL)
            .setContentTitle("Pelo")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()

    private fun listenOnce() {
        if (recording) return
        recording = true
        try {
            val rate = 16000
            val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val rec = AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 2)
            rec.startRecording()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(minBuf)
            val maxBytes = rate * 2 * MAX_SECONDS
            while (recording && out.size() < maxBytes) {
                val n = rec.read(buf, 0, buf.size)
                if (n > 0) out.write(buf, 0, n)
            }
            rec.stop(); rec.release()

            val text = transcribe(out.toByteArray(), rate)
            if (text.isNullOrBlank()) return
            val reply = askBrain(text)
            if (reply != null) {
                getSystemService(NotificationManager::class.java).notify(2, notification(reply))
            }
        } catch (e: Exception) {
            android.util.Log.e("Pelo", "listenOnce failed", e)
        } finally {
            recording = false
        }
    }

    /** Wait for speech (simple energy gate), then send to /transcribe. */
    private fun transcribe(pcm: ByteArray, rate: Int): String? {
        val wav = pcmToWav(pcm, rate)
        val body = JSONObject()
            .put("audio", Base64.encodeToString(wav, Base64.NO_WRAP))
            .put("mime", "audio/wav")
            .toString().toRequestBody("application/json".toMediaType())
        val req = Request.Builder().url("${PreferenceStore.brainUrl(this)}/transcribe").post(body).build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return null
            return JSONObject(r.body!!.string()).optString("text")
        }
    }

    private fun askBrain(text: String): String? {
        val messages = JSONArray().put(JSONObject().put("role", "user").put("content", text))
        val body = JSONObject().put("messages", messages).toString().toRequestBody("application/json".toMediaType())
        val req = Request.Builder().url("${PreferenceStore.brainUrl(this)}/chat").post(body).build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return null
            return JSONObject(r.body!!.string()).optString("reply")
        }
    }

    private fun pcmToWav(pcm: ByteArray, sampleRate: Int): ByteArray {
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

    override fun onDestroy() {
        recording = false
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "pelo"
        const val ACTION_LISTEN = "ai.pelo.action.LISTEN"
        const val MAX_SECONDS = 10
        fun listen(ctx: Context) {
            val i = Intent(ctx, VoiceService::class.java).setAction(ACTION_LISTEN)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }
    }
}

object PreferenceStore {
    private const val PREFS = "pelo_prefs"
    const val KEY_BRAIN_URL = "brain_url"
    const val DEFAULT_BRAIN = "https://pelo-brain-git-arena-8902a265-pelo-ai-sebelembi-6334s-projects.vercel.app"
    fun brainUrl(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_BRAIN_URL, DEFAULT_BRAIN)!!.trimEnd('/')
    fun setBrainUrl(ctx: Context, url: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_BRAIN_URL, url).apply()
    }
}
