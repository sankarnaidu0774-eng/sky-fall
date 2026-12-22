package com.skyfall.android.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

data class ScreenElement(
    val text: String,
    val contentDescription: String,
    val viewId: String,
    val clickable: Boolean,
    val bounds: Rect
)

/**
 * Android AccessibilityService backing Sky-Fall's screen inspection and gesture execution.
 * Only dispatches gestures when explicitly requested by the active session.
 */
class SkyFallAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: SkyFallAccessibilityService? = null
            private set

        val isEnabled: Boolean
            get() = instance != null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Lightweight passive hook; screen reads happen on demand when the user runs a command.
    }

    override fun onInterrupt() {
        // No continuous feedback queue to interrupt.
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    fun collectVisibleElements(maxNodes: Int = 60): List<ScreenElement> {
        val root = rootInActiveWindow ?: return emptyList()
        val elements = mutableListOf<ScreenElement>()

        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null || elements.size >= maxNodes) return
            val label = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            if (label.isNotEmpty() || desc.isNotEmpty() || node.isClickable) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                elements.add(
                    ScreenElement(
                        text = label,
                        contentDescription = desc,
                        viewId = node.viewIdResourceName.orEmpty(),
                        clickable = node.isClickable,
                        bounds = rect
                    )
                )
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i))
            }
        }

        walk(root)
        return elements
    }

    fun performTap(x: Float, y: Float, onComplete: ((Boolean) -> Unit)? = null) {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60))
            .build()
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                onComplete?.invoke(true)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                onComplete?.invoke(false)
            }
        }, null)
    }

    fun performScroll(down: Boolean = true, onComplete: ((Boolean) -> Unit)? = null) {
        val metrics = resources.displayMetrics
        val cx = metrics.widthPixels * 0.5f
        val startY = metrics.heightPixels * (if (down) 0.72f else 0.30f)
        val endY = metrics.heightPixels * (if (down) 0.28f else 0.72f)
        val path = Path().apply {
            moveTo(cx, startY)
            lineTo(cx, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 260))
            .build()
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                onComplete?.invoke(true)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                onComplete?.invoke(false)
            }
        }, null)
    }

    fun typeIntoFocusedField(text: String): Boolean {
        val focused = findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }
}
