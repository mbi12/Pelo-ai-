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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

/**
 * Foreground service: keeps Pelo alive (EMUI kills background services otherwise),
 * records mic audio when asked, and sends it to the Pelo brain.
 */
class VoiceService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var recording = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val ch = NotificationChannel(CHANNEL, "Pelo", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, notification("Pelo is ready"))
        if (intent?.action == ACTION_LISTEN) scope.launch { listenOnce() }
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

            val text = PeloApi.transcribe(applicationContext, PeloApi.pcmToWav(out.toByteArray(), rate))
            if (text.isNullOrBlank()) return
            val res = PeloApi.chat(applicationContext, text)
            getSystemService(NotificationManager::class.java).notify(2, notification(res.reply))
        } catch (e: Exception) {
            android.util.Log.e("Pelo", "listenOnce failed", e)
        } finally {
            recording = false
        }
    }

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
