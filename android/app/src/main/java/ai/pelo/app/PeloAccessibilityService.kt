package ai.pelo.app

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * The "hands" of Pelo: reads the screen and performs taps / text input / global actions.
 */
class PeloAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Pelo reads the screen on demand (snapshot()), so nothing is needed here yet.
    }

    override fun onInterrupt() {}

    data class NodeInfo(
        val text: String,
        val contentDescription: String,
        val viewId: String,
        val className: String,
        val clickable: Boolean,
        val bounds: String,
    )

    data class Snapshot(
        val packageName: String?,
        val nodes: List<NodeInfo>,
    ) {
        val screenText: String get() = nodes.joinToString(" ") { listOf(it.text, it.contentDescription).filter { s -> s.isNotBlank() }.joinToString(" ") }.trim()
        fun toMoneyScreen() = MoneyGuard.Screen(packageName, screenText)
    }

    /** Read the current screen (visible text of interactive + text nodes). */
    fun snapshot(): Snapshot? {
        val root = rootInActiveWindow ?: return null
        val out = mutableListOf<NodeInfo>()
        collect(root, out, 0)
        return Snapshot(root.packageName?.toString(), out)
    }

    private fun collect(node: AccessibilityNodeInfo, out: MutableList<NodeInfo>, depth: Int) {
        if (depth > 40 || out.size > 400) return
        val text = node.text?.toString().orEmpty()
        val desc = node.contentDescription?.toString().orEmpty()
        if (text.isNotBlank() || desc.isNotBlank() || node.isClickable) {
            val rect = android.graphics.Rect()
            node.getBoundsInScreen(rect)
            out += NodeInfo(
                text = text,
                contentDescription = desc,
                viewId = node.viewIdResourceName.orEmpty(),
                className = node.className?.toString().orEmpty(),
                clickable = node.isClickable,
                bounds = "${rect.left},${rect.top},${rect.right},${rect.bottom}",
            )
        }
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { collect(it, out, depth + 1) }
        }
    }

    /** Tap the screen at a point (uses a gesture, works on any app). */
    fun tap(x: Float, y: Float): Boolean {
        val path = android.graphics.Path().apply { moveTo(x, y); lineTo(x + 0.5f, y + 0.5f) }
        val gesture = android.accessibilityservice.GestureDescription.Builder()
            .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, 80))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    /** Find a clickable node whose text/description contains [label] and click it. */
    fun clickByText(label: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = find(root, label.lowercase(), 0) ?: return false
        var n: AccessibilityNodeInfo? = target
        while (n != null && !n.isClickable) n = n.parent
        return (n ?: target).performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun find(node: AccessibilityNodeInfo, needle: String, depth: Int): AccessibilityNodeInfo? {
        if (depth > 40) return null
        val hay = (node.text?.toString().orEmpty() + " " + node.contentDescription?.toString().orEmpty()).lowercase()
        if (hay.contains(needle)) return node
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { find(it, needle, depth + 1)?.let { f -> return f } }
        }
        return null
    }

    fun back(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun home(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
    fun recents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    fun openApp(packageName: String): Boolean {
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
        return true
    }

    companion object {
        @Volatile
        var instance: PeloAccessibilityService? = null
    }
}
