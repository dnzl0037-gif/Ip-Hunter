package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import com.example.MainActivity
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
     * Sets Airplane Mode to [desiredOn] via Quick Settings tile lookup (with polling,
     * downward expansion, and horizontal page swiping), falling back to
     * `Settings.ACTION_AIRPLANE_MODE_SETTINGS` only if Quick Settings fails completely.
     * Verifies every toggle against `Settings.Global.AIRPLANE_MODE_ON` and prevents double-toggling.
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

        // Try Quick Settings first (up to maxAttempts - 1 or 2 tries) before touching Settings
        val qsTries = maxAttempts.coerceAtLeast(1)
        for (attempt in 1..qsTries) {
            if (readAirplaneModeOn() == desiredOn) {
                return@withLock ToggleResult.Success(
                    foundLabel = "Verified ${if (desiredOn) "ON" else "OFF"}",
                    usedFallbackSettings = false,
                )
            }

            val qsResult = tryToggleViaQuickSettings(desiredOn, labels)
            if (qsResult is ToggleResult.Success) {
                return@withLock qsResult
            }
            if (qsResult is ToggleResult.Failure) {
                lastFailureReason = qsResult.reason
            }

            // Re-check before retrying in case state flipped slightly after timeout
            if (readAirplaneModeOn() == desiredOn) {
                return@withLock ToggleResult.Success(
                    foundLabel = "Verified ${if (desiredOn) "ON" else "OFF"}",
                    usedFallbackSettings = false,
                )
            }

            if (attempt < qsTries) {
                delay(250L)
            }
        }

        // Only launch System Settings as a last resort if all Quick Settings attempts failed
        if (readAirplaneModeOn() != desiredOn) {
            val settingsResult = tryToggleViaSettingsFallback(desiredOn, labels)
            if (settingsResult is ToggleResult.Success) {
                return@withLock settingsResult
            }
            if (settingsResult is ToggleResult.Failure) {
                lastFailureReason = settingsResult.reason
            }
        } else {
            return@withLock ToggleResult.Success(
                foundLabel = "Verified ${if (desiredOn) "ON" else "OFF"}",
                usedFallbackSettings = false,
            )
        }

        ToggleResult.Failure(
            "$lastFailureReason (after $maxAttempts attempts). Verify the tile label in Settings."
        )
    }

    private suspend fun tryToggleViaQuickSettings(
        desiredOn: Boolean,
        labels: List<String>,
    ): ToggleResult {
        // Ensure any leftover shade isn't blocking before opening cleanly
        if (isSystemUiShadeOpen()) {
            dismissQuickSettingsShade()
            delay(200L)
        }

        val opened = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
        if (!opened) {
            return ToggleResult.Failure("Failed to open Quick Settings panel")
        }

        // Poll quickly while QS animates in (usually visible within 250-500ms)
        var match = pollForTile(labels, timeoutMs = 1100L)

        // If not found on initial panel, expand downward (safe across AOSP, OneUI, MIUI, HiOS)
        if (match == null) {
            swipeQuickSettingsDown()
            match = pollForTile(labels, timeoutMs = 700L)
        }

        // Some OEM shades paginate Quick Settings tiles horizontally
        if (match == null) {
            repeat(2) {
                if (match == null) {
                    swipeQuickSettingsHorizontal(forward = true)
                    match = pollForTile(labels, timeoutMs = 600L)
                }
            }
        }

        if (match == null) {
            dismissQuickSettingsShade()
            return ToggleResult.Failure("Airplane Mode tile not found in Quick Settings")
        }

        // Guard against race if Airplane Mode already reached desiredOn
        if (readAirplaneModeOn() == desiredOn) {
            dismissQuickSettingsShade()
            return ToggleResult.Success(
                foundLabel = match.matchedLabel,
                usedFallbackSettings = false,
            )
        }

        val clicked = clickNodeOrCenter(match.node)
        if (!clicked) {
            dismissQuickSettingsShade()
            return ToggleResult.Failure("Found '${match.matchedLabel}' tile but click failed")
        }

        // Give the system a moment to process the tap before dismissing shade
        delay(220L)
        dismissQuickSettingsShade()

        val verified = waitForAirplaneModeState(desiredOn, timeoutMs = 2600L)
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
            delay(200L)
            foundSwitch = findSettingsAirplaneSwitch(labels)
        }

        if (foundSwitch == null) {
            returnToApp()
            return ToggleResult.Failure("Airplane Mode switch not found in System Settings")
        }

        // Prevent flipping the switch in the wrong direction if Settings already shows desiredOn
        val node = foundSwitch.node
        if (node.isCheckable && node.isChecked == desiredOn && readAirplaneModeOn() == desiredOn) {
            returnToApp()
            return ToggleResult.Success(
                foundLabel = "${foundSwitch.matchedLabel} (Settings fallback)",
                usedFallbackSettings = true,
            )
        }

        val clicked = clickNodeOrCenter(node)
        if (!clicked) {
            returnToApp()
            return ToggleResult.Failure("Failed to tap Airplane Mode switch in Settings")
        }

        val verified = waitForAirplaneModeState(desiredOn, timeoutMs = 2500L)
        returnToApp()

        return if (verified) {
            ToggleResult.Success(
                foundLabel = "${foundSwitch.matchedLabel} (Settings fallback)",
                usedFallbackSettings = true,
            )
        } else {
            ToggleResult.Failure("Settings switch tapped, but AIRPLANE_MODE_ON did not change")
        }
    }

    private suspend fun pollForTile(labels: List<String>, timeoutMs: Long): MatchedNode? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val match = findTileAcrossAllWindows(labels)
            if (match != null) return match
            delay(100L)
        }
        return findTileAcrossAllWindows(labels)
    }

    private fun isSystemUiShadeOpen(): Boolean {
        val activePkg = rootInActiveWindow?.packageName?.toString()
        if (activePkg == "com.android.systemui") return true
        return runCatching {
            windows?.any {
                it.root?.packageName?.toString() == "com.android.systemui" &&
                    it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_SYSTEM
            } == true
        }.getOrDefault(false)
    }

    private suspend fun dismissQuickSettingsShade() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
            delay(150L)
        } else if (isSystemUiShadeOpen()) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            delay(200L)
            if (isSystemUiShadeOpen()) {
                performGlobalAction(GLOBAL_ACTION_BACK)
                delay(150L)
            }
        }
    }

    private suspend fun returnToApp() {
        delay(150L)
        performGlobalAction(GLOBAL_ACTION_BACK)
        delay(200L)
        val activePkg = rootInActiveWindow?.packageName?.toString()
        if (activePkg != packageName) {
            runCatching {
                startActivity(
                    Intent(this, MainActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                        )
                    }
                )
            }
        }
    }

    private suspend fun waitForAirplaneModeState(
        desiredOn: Boolean,
        timeoutMs: Long,
    ): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (readAirplaneModeOn() == desiredOn) return true
            delay(100L)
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
        // Prioritize SystemUI roots first so we never accidentally match text inside IP Hunter itself!
        val sortedRoots = roots.sortedByDescending {
            it.packageName?.toString() == "com.android.systemui"
        }
        val systemUiRoots = sortedRoots.filter {
            it.packageName?.toString() == "com.android.systemui"
        }.ifEmpty { sortedRoots }

        for (label in labels) {
            for (root in systemUiRoots) {
                val match = findNodeMatchingLabel(root, label, exactFirst = true)
                if (match != null) return match
            }
        }
        for (label in labels) {
            for (root in systemUiRoots) {
                val match = findNodeMatchingLabel(root, label, exactFirst = false)
                if (match != null) return match
            }
        }
        return null
    }

    private fun findSettingsAirplaneSwitch(labels: List<String>): MatchedNode? {
        val roots = collectCandidateRoots().filter {
            it.packageName?.toString() != packageName
        }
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

        while (queue.isNotEmpty() && visited < 1200) {
            val node = queue.removeFirst()
            visited++

            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            val hasArea = !bounds.isEmpty && bounds.width() > 0 && bounds.height() > 0

            if (node.isVisibleToUser || hasArea) {
                val text = node.text?.toString()?.trim().orEmpty()
                val desc = node.contentDescription?.toString()?.trim().orEmpty()
                val stateDesc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    node.stateDescription?.toString()?.trim().orEmpty()
                } else {
                    ""
                }

                val matchedText = when {
                    matchesLabel(text, targetLabel, exactFirst) -> text
                    matchesLabel(desc, targetLabel, exactFirst) -> desc
                    matchesLabel(stateDesc, targetLabel, exactFirst) -> stateDesc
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
        if (candidate.isEmpty() || candidate.length > 90) return false
        if (candidate.equals(target, ignoreCase = true)) return true
        if (exactOnly) return false

        val normalizedCandidate = candidate.lowercase()
        val normalizedTarget = target.lowercase()
        if (!normalizedCandidate.contains(normalizedTarget)) return false

        // Word/delimiter boundary match handles "Airplane mode, On", "Airplane mode. Off.", etc.
        val regex = Regex(
            "(^|[^a-z0-9])${Regex.escape(normalizedTarget)}($|[^a-z0-9])"
        )
        return regex.containsMatchIn(normalizedCandidate)
    }

    private fun findAssociatedSwitchOrClickable(labelNode: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = labelNode
        repeat(4) {
            val container = current ?: return@repeat
            val checkable = findCheckableDescendant(container)
            if (checkable != null && checkable.isClickable && checkable.isEnabled) {
                return checkable
            }
            if (container.isClickable && container.isEnabled) {
                return container
            }
            if (checkable != null && checkable.isEnabled) {
                return checkable
            }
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
        val stroke = GestureDescription.StrokeDescription(path, 0L, 50L)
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
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 220L))
            .build()
        dispatchGestureSuspend(gesture)
    }

    private suspend fun swipeQuickSettingsDown() {
        val metrics = resources.displayMetrics
        val w = metrics.widthPixels.toFloat().coerceAtLeast(300f)
        val h = metrics.heightPixels.toFloat().coerceAtLeast(600f)
        val x = w * 0.5f

        val path = Path().apply {
            moveTo(x, h * 0.16f)
            lineTo(x, h * 0.65f)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 220L))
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
        return withTimeoutOrNull(1200L) { result.await() } ?: false
    }

    companion object {
        val DEFAULT_TILE_LABELS = listOf(
            "Airplane mode",
            "Aeroplane mode",
            "Flight mode",
            "Airplane",
            "Aeroplane",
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
