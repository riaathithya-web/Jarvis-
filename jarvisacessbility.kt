class JarvisAccessibility : AccessibilityService() {
    companion object { var instance: JarvisAccessibility? = null }
    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun clickByText(text: String): Boolean {
        val node = rootInActiveWindow
            ?.findAccessibilityNodeInfosByText(text)?.firstOrNull() ?: return false
        var n: AccessibilityNodeInfo? = node
        while (n != null && !n.isClickable) n = n.parent
        return n?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false
    }
}
