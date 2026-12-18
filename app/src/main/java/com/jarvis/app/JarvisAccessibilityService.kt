package com.jarvis.app

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class JarvisAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile
        var latestVisibleScreen: String? = null
            private set
        @Volatile
        var latestCaptureTime: Long = 0L
            private set

        private val supportedPackages = setOf(
            "com.whatsapp",
            "com.instagram.android",
            "org.telegram.messenger",
            "com.facebook.orca",
            "com.twitter.android",
            "com.snapchat.android",
            "com.google.android.youtube",
            "com.linkedin.android",
            "com.google.android.gm",
            "com.google.android.apps.docs"
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val packageName = event?.packageName?.toString() ?: return
        if (packageName !in supportedPackages) return
        val root = rootInActiveWindow ?: return
        val visibleText = mutableListOf<String>()
        collectVisibleText(root, visibleText)
        val snapshot = visibleText
            .distinct()
            .joinToString("\n")
            .take(5000)
            .takeIf { it.isNotBlank() }
            ?.let { "App: $packageName\n$it" }
        latestVisibleScreen = snapshot
        latestCaptureTime = if (snapshot != null) System.currentTimeMillis() else 0L
    }

    private fun collectVisibleText(node: AccessibilityNodeInfo, output: MutableList<String>) {
        if (!node.isVisibleToUser || node.isPassword) return
        val className = node.className?.toString().orEmpty()
        if (!className.contains("EditText", ignoreCase = true)) {
            node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(output::add)
            node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(output::add)
        }
        for (index in 0 until node.childCount) {
            node.getChild(index)?.let { child ->
                collectVisibleText(child, output)
                child.recycle()
            }
        }
    }

    override fun onInterrupt() {
        latestVisibleScreen = null
        latestCaptureTime = 0L
    }

    override fun onDestroy() {
        latestVisibleScreen = null
        latestCaptureTime = 0L
        super.onDestroy()
    }
}
