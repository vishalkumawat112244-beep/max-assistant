package com.vishal.max

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class MaxAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: MaxAccessibilityService? = null
            private set

        fun getCurrentScreenText(): String {
            val svc = instance ?: return ""
            val root = svc.rootInActiveWindow ?: return ""
            val sb = StringBuilder()
            collectText(root, sb)
            return sb.toString().trim()
        }

        private fun collectText(node: AccessibilityNodeInfo?, sb: StringBuilder) {
            if (node == null || sb.length > 800) return
            node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let {
                if (sb.isNotEmpty()) sb.append(" | ")
                sb.append(it)
            }
            for (i in 0 until node.childCount) {
                collectText(node.getChild(i), sb)
            }
        }

        fun tapByLabel(label: String): Boolean {
            val svc = instance ?: return false
            val root = svc.rootInActiveWindow ?: return false
            val target = findNodeByText(root, label.lowercase()) ?: return false
            var current: AccessibilityNodeInfo? = target
            while (current != null) {
                if (current.isClickable) {
                    return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
                current = current.parent
            }
            return target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }

        private fun findNodeByText(node: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
            val txt = node.text?.toString()?.lowercase().orEmpty()
            val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
            if (txt.contains(query) || desc.contains(query)) {
                return node
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                val found = findNodeByText(child, query)
                if (found != null) return found
            }
            return null
        }

        fun typeIntoFocusedField(text: String): Boolean {
            val svc = instance ?: return false
            val root = svc.rootInActiveWindow ?: return false
            val focus = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            return focus.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        }

        fun scrollDown(): Boolean {
            val svc = instance ?: return false
            val metrics = svc.resources.displayMetrics
            val x = metrics.widthPixels * 0.5f
            val startY = metrics.heightPixels * 0.72f
            val endY = metrics.heightPixels * 0.28f
            val path = Path().apply {
                moveTo(x, startY)
                lineTo(x, endY)
            }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, 260))
                .build()
            return svc.dispatchGesture(gesture, null, null)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance == this) {
            instance = null
        }
        super.onDestroy()
    }
}
