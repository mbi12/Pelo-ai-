package ai.pelo.app

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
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

class MainActivity : AppCompatActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http = OkHttpClient()
    private lateinit var status: TextView
    private lateinit var brainUrlBox: EditText
    private lateinit var reply: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        val title = TextView(this).apply { text = "Pelo"; textSize = 24f }
        status = TextView(this).apply { textSize = 14f }

        val enableAcc = Button(this).apply { text = "1. Enable accessibility (hands)" }
        enableAcc.setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }

        val listen = Button(this).apply { text = "2. Speak to Pelo" }
        listen.setOnClickListener {
            VoiceService.listen(this)
            Toast.makeText(this, "Listening… speak now", Toast.LENGTH_SHORT).show()
        }

        brainUrlBox = EditText(this).apply { hint = "Brain URL (https://…)" }
        brainUrlBox.setText(PreferenceStore.brainUrl(this))
        val save = Button(this).apply { text = "Save brain URL" }
        save.setOnClickListener {
            PreferenceStore.setBrainUrl(this, brainUrlBox.text.toString())
            refreshStatus()
        }

        reply = TextView(this).apply { textSize = 16f }

        listOf(title, status, enableAcc, listen, brainUrlBox, save, reply).forEach { root.addView(it) }
        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        pokeBrain()
    }

    private fun refreshStatus() {
        val hands = PeloAccessibilityService.instance != null
        status.text = "Brain: ${PreferenceStore.brainUrl(this)}\nHands (accessibility): ${if (hands) "ON" else "off"}"
    }

    private fun pokeBrain() {
        scope.launch {
            try {
                http.newCall(Request.Builder().url("${PreferenceStore.brainUrl(this@MainActivity)}/health").build()).execute().use { r ->
                    val txt = r.body?.string().orEmpty()
                    runOnUiThread { reply.text = "Brain says: $txt" }
                }
            } catch (e: Exception) {
                runOnUiThread { reply.text = "Brain not reachable: ${e.message}" }
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
