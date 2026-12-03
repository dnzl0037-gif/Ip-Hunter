package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

sealed interface ToggleResult {
    data class Success(
        val foundLabel: String,
        val usedFallbackSettings: Boolean,
    ) : ToggleResult

    data class Failure(
        val reason: String,
    ) : ToggleResult
}

class AirplaneAccessibilityService : AccessibilityService() {

    private val toggleMutex = Mutex()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Windows are inspected on demand during active toggle operations.
    }

    override fun onInterrupt() {
        // No continuous state to interrupt.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
        super.onDestroy()
    }

    /**
     * Sets Airplane Mode to [desiredOn] via Quick Settings tile lookup (with panel expansion
     * and horizontal page swiping), falling back to `Settings.ACTION_AIRPLANE_MODE_SETTINGS`.
     * Verifies every toggle against `Settings.Global.AIRPLANE_MODE_ON` and retries up to 3 times.
     */
    suspend fun setAirplaneMode(
        desiredOn: Boolean,
        tileLabelOverride: String = "",
        maxAttempts: Int = 3,
    ): ToggleResult = toggleMutex.withLock {
        if (readAirplaneModeOn() == desiredOn) {
            return@withLock ToggleResult.Success(
                foundLabel = "Already ${if (desiredOn) "ON" else "OFF"}",
                usedFallbackSettings = false,
            )
        }

        val labels = buildCandidateLabels(tileLabelOverride)
        var lastFailureReason = "Could not locate Airplane Mode tile"

        for (attempt in 1..maxAttempts.coerceAtLeast(1)) {
            // 1. Try Quick Settings
            val qsResult = tryToggleViaQuickSettings(desiredOn, labels)
            if (qsResult is ToggleResult.Success) {
                return@withLock qsResult
            }
            if (qsResult is ToggleResult.Failure) {
                lastFailureReason = qsResult.reason
            }

            // 2. Fallback: Settings.ACTION_AIRPLANE_MODE_SETTINGS
            val settingsResult = tryToggleViaSettingsFallback(desiredOn, labels)
            if (settingsResult is ToggleResult.Success) {
                return@withLock settingsResult
            }
            if (settingsResult is ToggleResult.Failure) {
                lastFailureReason = settingsResult.reason
            }

            if (attempt < maxAttempts) {
                delay(500L)
            }
        }

        ToggleResult.Failure(
            "$lastFailureReason (after $maxAttempts attempts). Verify the tile label in Settings."
        )
    }

    private suspend fun tryToggleViaQuickSettings(
        desiredOn: Boolean,
        labels: List<String>,
    ): ToggleResult {
        val opened = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
        if (!opened) {
            return ToggleResult.Failure("Failed to open Quick Settings panel")
        }
        delay(650L)

        var match = findTileAcrossAllWindows(labels)

        // Expand Quick Settings fully by calling GLOBAL_ACTION_QUICK_SETTINGS a second time
        if (match == null) {
            performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            delay(650L)
            match = findTileAcrossAllWindows(labels)
        }

        // Some OEM shades (One UI / MIUI / ColorOS) paginate QS tiles horizontally
        if (match == null) {
            repeat(2) {
                if (match == null) {
                    swipeQuickSettingsHorizontal(forward = true)
                    delay(550L)
                    match = findTileAcrossAllWindows(labels)
                }
            }
        }

        // Try one downward expansion swipe if still not visible
        if (match == null) {
            swipeQuickSettingsDown()
            delay(550L)
            match = findTileAcrossAllWindows(labels)
        }

        if (match == null) {
            closeSystemPanelsIfOpen()
            return ToggleResult.Failure("Airplane Mode tile not found in Quick Settings")
        }

        val clicked = clickNodeOrCenter(match.node)
        delay(350L)
        closeSystemPanelsIfOpen()

        if (!clicked) {
            return ToggleResult.Failure("Found '${match.matchedLabel}' tile but click failed")
        }

        val verified = waitForAirplaneModeState(desiredOn, timeoutMs = 2400L)
        return if (verified) {
            ToggleResult.Success(
                foundLabel = match.matchedLabel,
                usedFallbackSettings = false,
            )
        } else {
            ToggleResult.Failure(
                "Clicked '${match.matchedLabel}' tile, but AIRPLANE_MODE_ON did not change to $desiredOn"
            )
        }
    }

    private suspend fun tryToggleViaSettingsFallback(
        desiredOn: Boolean,
        labels: List<String>,
    ): ToggleResult {
        val intent = Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val launched = runCatching { startActivity(intent) }.isSuccess
        if (!launched) {
            return ToggleResult.Failure("Unable to open Airplane Mode Settings")
        }

        var foundSwitch: MatchedNode? = null
        val deadline = System.currentTimeMillis() + 2400L
        while (System.currentTimeMillis() < deadline && foundSwitch == null) {
            delay(300L)
            foundSwitch = findSettingsAirplaneSwitch(labels)
        }

        if (foundSwitch == null) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            return ToggleResult.Failure("Airplane Mode switch not found in System Settings")
        }

        val clicked = clickNodeOrCenter(foundSwitch.node)
        if (!clicked) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            return ToggleResult.Failure("Failed to tap Airplane Mode switch in Settings")
        }

        val verified = waitForAirplaneModeState(desiredOn, timeoutMs = 2200L)
        delay(250L)
        performGlobalAction(GLOBAL_ACTION_BACK)

        return if (verified) {
            ToggleResult.Success(
                foundLabel = "${foundSwitch.matchedLabel} (Settings fallback)",
                usedFallbackSettings = true,
            )
        } else {
            ToggleResult.Failure("Settings switch tapped, but AIRPLANE_MODE_ON did not change")
        }
    }

    private suspend fun closeSystemPanelsIfOpen() {
        performGlobalAction(GLOBAL_ACTION_BACK)
        delay(250L)
        val activePkg = rootInActiveWindow?.packageName?.toString()
        if (activePkg == "com.android.systemui") {
            performGlobalAction(GLOBAL_ACTION_BACK)
            delay(200L)
        }
    }

    private suspend fun waitForAirplaneModeState(
        desiredOn: Boolean,
        timeoutMs: Long,
    ): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (readAirplaneModeOn() == desiredOn) return true
            delay(200L)
        }
        return readAirplaneModeOn() == desiredOn
    }

    private fun readAirplaneModeOn(): Boolean {
        return try {
            Settings.Global.getInt(contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
        } catch (_: Throwable) {
            false
        }
    }

    private data class MatchedNode(
        val node: AccessibilityNodeInfo,
        val matchedLabel: String,
    )

    private fun findTileAcrossAllWindows(labels: List<String>): MatchedNode? {
        val roots = collectCandidateRoots()
        for (label in labels) {
            for (root in roots) {
                val match = findNodeMatchingLabel(root, label, exactFirst = true)
                if (match != null) return match
            }
        }
        for (label in labels) {
            for (root in roots) {
                val match = findNodeMatchingLabel(root, label, exactFirst = false)
                if (match != null) return match
            }
        }
        return null
    }

    private fun findSettingsAirplaneSwitch(labels: List<String>): MatchedNode? {
        val roots = collectCandidateRoots()
        for (root in roots) {
            for (label in labels) {
                val labelMatch = findNodeMatchingLabel(root, label, exactFirst = false)
                if (labelMatch != null) {
                    val switchNode = findAssociatedSwitchOrClickable(labelMatch.node)
                    if (switchNode != null) {
                        return MatchedNode(switchNode, labelMatch.matchedLabel)
                    }
                }
            }
        }
        return null
    }

    private fun collectCandidateRoots(): List<AccessibilityNodeInfo> {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        runCatching {
            windows?.forEach { window ->
                window.root?.let { roots.add(it) }
            }
        }
        rootInActiveWindow?.let { active ->
            if (roots.none { it == active }) {
                roots.add(active)
            }
        }
        return roots
    }

    private fun findNodeMatchingLabel(
        root: AccessibilityNodeInfo,
        targetLabel: String,
        exactFirst: Boolean,
    ): MatchedNode? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0

        while (queue.isNotEmpty() && visited < 400) {
            val node = queue.removeFirst()
            visited++

            if (node.isVisibleToUser) {
                val text = node.text?.toString()?.trim().orEmpty()
                val desc = node.contentDescription?.toString()?.trim().orEmpty()

                val matchedText = when {
                    matchesLabel(text, targetLabel, exactFirst) -> text
                    matchesLabel(desc, targetLabel, exactFirst) -> desc
                    else -> null
                }

                if (matchedText != null) {
                    return MatchedNode(node, matchedText)
                }
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun matchesLabel(candidate: String, target: String, exactOnly: Boolean): Boolean {
        if (candidate.isEmpty() || candidate.length > 80) return false
        if (candidate.equals(target, ignoreCase = true)) return true
        if (exactOnly) return false

        val normalizedCandidate = candidate.lowercase()
        val normalizedTarget = target.lowercase()
        if (!normalizedCandidate.contains(normalizedTarget)) return false

        // Match whole phrase or phrase followed by state delimiter (e.g., "Airplane mode, Off")
        val regex = Regex(
            "(^|[\\s,:;])${Regex.escape(normalizedTarget)}($|[\\s,:;\\n\\-])"
        )
        return regex.containsMatchIn(normalizedCandidate)
    }

    private fun findAssociatedSwitchOrClickable(labelNode: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        // Walk up up to 3 ancestors and search for a Switch/CheckBox descendant, else clickable row
        var current: AccessibilityNodeInfo? = labelNode
        repeat(4) {
            val container = current ?: return@repeat
            val checkable = findCheckableDescendant(container)
            if (checkable != null) return checkable
            if (container.isClickable) return container
            current = container.parent
        }
        return findClickableAncestor(labelNode) ?: labelNode
    }

    private fun findCheckableDescendant(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 40) {
            val node = queue.removeFirst()
            visited++
            if (node.isCheckable && node.isEnabled && node.isVisibleToUser) {
                return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        repeat(6) {
            val item = current ?: return null
            if (item.isClickable && item.isEnabled) return item
            current = item.parent
        }
        return null
    }

    private suspend fun clickNodeOrCenter(node: AccessibilityNodeInfo): Boolean {
        val clickable = findClickableAncestor(node) ?: node
        if (clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        val bounds = Rect()
        clickable.getBoundsInScreen(bounds)
        if (bounds.isEmpty) {
            node.getBoundsInScreen(bounds)
        }
        if (bounds.isEmpty) return false
        return tapAt(bounds.exactCenterX(), bounds.exactCenterY())
    }

    private suspend fun tapAt(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureSuspend(gesture)
    }

    private suspend fun swipeQuickSettingsHorizontal(forward: Boolean) {
        val metrics = resources.displayMetrics
        val w = metrics.widthPixels.toFloat().coerceAtLeast(300f)
        val h = metrics.heightPixels.toFloat().coerceAtLeast(600f)
        val startX = if (forward) w * 0.85f else w * 0.15f
        val endX = if (forward) w * 0.15f else w * 0.85f
        val y = h * 0.30f

        val path = Path().apply {
            moveTo(startX, y)
            lineTo(endX, y)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 260L))
            .build()
        dispatchGestureSuspend(gesture)
    }

    private suspend fun swipeQuickSettingsDown() {
        val metrics = resources.displayMetrics
        val w = metrics.widthPixels.toFloat().coerceAtLeast(300f)
        val h = metrics.heightPixels.toFloat().coerceAtLeast(600f)
        val x = w * 0.5f

        val path = Path().apply {
            moveTo(x, h * 0.12f)
            lineTo(x, h * 0.68f)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 280L))
            .build()
        dispatchGestureSuspend(gesture)
    }

    private suspend fun dispatchGestureSuspend(gesture: GestureDescription): Boolean {
        val result = CompletableDeferred<Boolean>()
        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    result.complete(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    result.complete(false)
                }
            },
            null
        )
        if (!dispatched) return false
        return withTimeoutOrNull(1500L) { result.await() } ?: false
    }

    companion object {
        val DEFAULT_TILE_LABELS = listOf(
            "Airplane mode",
            "Aeroplane mode",
            "Flight mode",
            "Airplane",
            "Flight",
        )

        @Volatile
        var instance: AirplaneAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun buildCandidateLabels(override: String): List<String> {
            val trimmed = override.trim()
            if (trimmed.isEmpty()) return DEFAULT_TILE_LABELS
            return (listOf(trimmed) + DEFAULT_TILE_LABELS)
                .distinctBy { it.lowercase() }
        }

        fun isServiceEnabledInSettings(context: Context): Boolean {
            if (_isConnected.value && instance != null) return true
            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            if (am == null || !am.isEnabled) return false

            val expectedFull = ComponentName(
                context,
                AirplaneAccessibilityService::class.java
            ).flattenToString()
            val expectedShort = ComponentName(
                context,
                AirplaneAccessibilityService::class.java
            ).flattenToShortString()

            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false

            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServices)
            while (splitter.hasNext()) {
                val component = splitter.next()
                if (component.equals(expectedFull, ignoreCase = true) ||
                    component.equals(expectedShort, ignoreCase = true)
                ) {
                    return true
                }
            }
            return false
        }
    }
}
