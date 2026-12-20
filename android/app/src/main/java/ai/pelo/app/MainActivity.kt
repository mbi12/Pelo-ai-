package ai.pelo.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

class MainActivity : AppCompatActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var chatBox: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var sendBtn: Button
    private lateinit var micBtn: Button
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pad = (12 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(pad, pad, pad, pad / 2) }
        top.addView(Button(this).apply {
            text = "Hands"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })
        top.addView(Button(this).apply {
            text = "Memory"
            setOnClickListener { showMemory() }
        })
        top.addView(Button(this).apply {
            text = "New chat"
            setOnClickListener {
                PeloApi.newConversation(this@MainActivity)
                chatBox.removeAllViews()
                addBubble("New conversation started.", false)
            }
        })
        root.addView(top)

        scroll = ScrollView(this).apply { layoutParams = LinearLayout.LayoutParams(-1, 0, 1f) }
        chatBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        scroll.addView(chatBox)
        root.addView(scroll)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(pad, pad / 2, pad, pad) }
        input = EditText(this).apply {
            hint = "Ask Pelo…  (\"remember that …\" to teach it)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        micBtn = Button(this).apply {
            text = "🎤"
            setOnClickListener { if (!busy) recordAndSend() }
        }
        sendBtn = Button(this).apply {
            text = "Send"
            setOnClickListener { send(input.text.toString()) }
        }
        row.addView(input); row.addView(micBtn); row.addView(sendBtn)
        root.addView(row)

        setContentView(root)
        addBubble("Hi! I'm Pelo. Ask me anything, say \"remember that …\" and I'll keep it.", false)
        checkBrain()
    }

    private fun checkBrain() {
        scope.launch {
            val h = runCatching { PeloApi.health(this@MainActivity) }.getOrNull()
            runOnUiThread {
                if (h == null || h.isBlank()) {
                    addBubble("⚠️ Brain not reachable at ${PreferenceStore.brainUrl(this@MainActivity)}. Tap Memory to see / retry.", false)
                }
            }
        }
    }

    private fun addBubble(text: String, isUser: Boolean) {
        val tv = TextView(this).apply {
            this.text = text
            textSize = 16f
            setPadding(28, 18, 28, 18)
            setTextIsSelectable(true)
            background = if (isUser) android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFFDCF8C6.toInt()); cornerRadius = 28f
            } else android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFFF0F0F0.toInt()); cornerRadius = 28f
            }
        }
        val wrap = LinearLayout.LayoutParams(-2, -2).apply {
            gravity = if (isUser) Gravity.END else Gravity.START
            bottomMargin = 12
        }
        val holder = LinearLayout(this).apply { layoutParams = wrap; addView(tv) }
        chatBox.addView(holder)
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun send(text: String) {
        val t = text.trim()
        if (t.isEmpty() || busy) return
        busy = true
        input.text.clear()
        addBubble(t, true)
        scope.launch {
            val res = runCatching { PeloApi.chat(this@MainActivity, t) }.getOrNull()
            runOnUiThread {
                busy = false
                if (res == null) {
                    addBubble("Could not reach the brain. Check internet / brain URL.", false)
                } else {
                    val note = if (res.remembered != null) "\n\n(remembered: ${res.remembered})" else ""
                    addBubble(res.reply + note + "\n— ${res.provider}", false)
                }
            }
        }
    }

    private fun recordAndSend() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 7)
            return
        }
        Toast.makeText(this, "Listening… tap again to stop", Toast.LENGTH_SHORT).show()
        micBtn.text = "⏹"
        scope.launch {
            val pcm = recordFor(6)
            val wav = PeloApi.pcmToWav(pcm, 16000)
            val text = runCatching { PeloApi.transcribe(this@MainActivity, wav) }.getOrNull()
            runOnUiThread {
                micBtn.text = "🎤"
                if (text.isNullOrBlank()) addBubble("(could not hear anything — check mic / add GROQ_API_KEY for voice)", false)
                else send(text)
            }
        }
    }

    private fun recordFor(seconds: Int): ByteArray {
        val rate = 16000
        val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 2)
        rec.startRecording()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(minBuf)
        val max = rate * 2 * seconds
        while (out.size() < max) {
            val n = rec.read(buf, 0, buf.size)
            if (n > 0) out.write(buf, 0, n)
        }
        rec.stop(); rec.release()
        return out.toByteArray()
    }

    private fun showMemory() {
        scope.launch {
            val list = runCatching { PeloApi.memories(this@MainActivity) }.getOrNull() ?: emptyList()
            runOnUiThread {
                addBubble(
                    if (list.isEmpty()) "Memory: nothing saved yet.\nTry: remember that my favourite food is seswaa"
                    else "What I remember:\n• " + list.joinToString("\n• "), false,
                )
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
