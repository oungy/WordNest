package io.github.oungy.wordnest.ui

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry

internal fun descendants(root: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
    yield(root)
    for (i in 0 until root.childCount) root.getChild(i)?.let { yieldAll(descendants(it)) }
}

internal fun find(label: String, click: Boolean = false, timeoutMillis: Long = 12_000) {
    val end = SystemClock.uptimeMillis() + timeoutMillis
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val automation = instrumentation.uiAutomation
    var attempts = 0
    var forward = true
    while (SystemClock.uptimeMillis() < end) {
        val root = automation.rootInActiveWindow
        val nodes = root?.let(::descendants) ?: emptySequence()
        for (match in nodes) {
            // UiAutomation may cache the old disabled label after Compose has already
            // inserted the selected chip. Read dynamic text and enabled state afresh.
            // Refresh matching nodes only. A binder call for each entry can exhaust
            // the timeout before a long, rapidly changing list is traversed even once.
            fun matches() = match.text?.contains(label) == true || match.contentDescription?.contains(label) == true
            if (!matches() || !match.refresh() || !match.isVisibleToUser || !matches()) continue
            if (!click) return
            var node: AccessibilityNodeInfo? = match
            while (node != null) {
                node.refresh()
                if (node.isEnabled && node.isClickable && node.isVisibleToUser &&
                    node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    instrumentation.waitForIdleSync()
                    return
                }
                node = node.parent
            }
        }
        // Compose prunes offscreen nodes. Settings can span multiple viewports
        // at 200% font scale, even in portrait.
        if (++attempts % 4 == 0) {
            val scroller = nodes.firstOrNull { it.isScrollable }
            val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            if (scroller?.performAction(action) == false) forward = !forward
        }
        SystemClock.sleep(120)
    }
    val visible = automation.rootInActiveWindow?.let(::descendants)?.filter { it.isVisibleToUser }
        ?.mapNotNull { it.text?.toString()?.takeIf { text -> text.contains(" / 12") || text == "aisle" } }
        ?.toList()
    error("Could not locate or activate $label (click=$click, visible picker controls=$visible)")
}

internal fun clickText(label: String) = find(label, click = true)

internal fun chooseFirstAisle() {
    find("aisle")
    InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(300, 6_000)
    clickText("aisle")
    find("1 / 12")
    clickText("1 / 12")
}
