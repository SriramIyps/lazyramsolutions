package com.sriram.reelremote.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.lang.ref.WeakReference

data class AccessibilitySnapshot(
    val isEnabledInSettings: Boolean = false,
    val isServiceConnected: Boolean = false,
    val inInstagram: Boolean = false,
    val lastActionDetail: String = "Accessibility idle"
)

data class CommandOutcome(
    val ok: Boolean,
    val supported: Boolean = true,
    val active: Boolean = false,
    val reason: String = "",
    val detail: String = ""
)

object AccessibilityBridge {
    const val INSTAGRAM_PACKAGE = "com.instagram.android"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(AccessibilitySnapshot())
    val state: StateFlow<AccessibilitySnapshot> = _state.asStateFlow()

    @Volatile
    private var serviceRef: WeakReference<ReelAccessibilityService>? = null

    fun refreshPermissionState(context: Context) {
        val enabled = isServiceEnabledInSecureSettings(context)
        val connected = serviceRef?.get() != null
        _state.update {
            it.copy(
                isEnabledInSettings = enabled,
                isServiceConnected = connected
            )
        }
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun executeCommand(action: String, onResult: (CommandOutcome) -> Unit) {
        mainHandler.post {
            val service = serviceRef?.get()
            if (service == null) {
                val outcome = CommandOutcome(
                    ok = false,
                    supported = true,
                    reason = "accessibility_disabled",
                    detail = "Enable LAZY RAM SOLUTIONS Accessibility Service on Android"
                )
                _state.update { it.copy(lastActionDetail = outcome.detail) }
                onResult(outcome)
                return@post
            }

            service.performReelAction(action) { outcome ->
                _state.update { it.copy(lastActionDetail = outcome.detail.ifEmpty { outcome.reason }) }
                onResult(outcome)
            }
        }
    }

    internal fun onServiceAttached(service: ReelAccessibilityService, inInstagram: Boolean) {
        serviceRef = WeakReference(service)
        _state.update {
            it.copy(
                isEnabledInSettings = true,
                isServiceConnected = true,
                inInstagram = inInstagram,
                lastActionDetail = "Accessibility service active"
            )
        }
    }

    internal fun onServiceDetached() {
        serviceRef = null
        _state.update {
            it.copy(
                isServiceConnected = false,
                inInstagram = false,
                lastActionDetail = "Accessibility service disconnected"
            )
        }
    }

    internal fun onForegroundChanged(inInstagram: Boolean) {
        _state.update { it.copy(inInstagram = inInstagram) }
    }

    private fun isServiceEnabledInSecureSettings(context: Context): Boolean {
        val enabledFlag = Settings.Secure.getInt(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_ENABLED,
            0
        )
        if (enabledFlag != 1) return false

        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val expectedComponent = ComponentName(context, ReelAccessibilityService::class.java)
        val full = expectedComponent.flattenToString()
        val short = expectedComponent.flattenToShortString()
        return enabledServices.split(':').any { entry ->
            entry.equals(full, ignoreCase = true) || entry.equals(short, ignoreCase = true)
        }
    }
}

class ReelAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeHoldStroke: GestureDescription.StrokeDescription? = null
    private var holdEndPoint: Pair<Float, Float>? = null
    private val holdSafetyRelease = Runnable { releaseHoldIfActive() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        AccessibilityBridge.onServiceAttached(this, isInstagramForeground())
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()
            ?: rootInActiveWindow?.packageName?.toString()
        val inIg = pkg == AccessibilityBridge.INSTAGRAM_PACKAGE
        AccessibilityBridge.onForegroundChanged(inIg)
        if (!inIg) {
            releaseHoldIfActive()
        }
    }

    override fun onInterrupt() {
        releaseHoldIfActive()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        releaseHoldIfActive()
        AccessibilityBridge.onServiceDetached()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        releaseHoldIfActive()
        AccessibilityBridge.onServiceDetached()
        super.onDestroy()
    }

    internal fun performReelAction(action: String, onResult: (CommandOutcome) -> Unit) {
        if (!isInstagramForeground()) {
            releaseHoldIfActive()
            onResult(
                CommandOutcome(
                    ok = false,
                    supported = true,
                    reason = "not_in_instagram",
                    detail = "Open Instagram Reels on phone first"
                )
            )
            return
        }

        val (width, height) = screenDimensionsPx()
        if (width <= 0f || height <= 0f) {
            onResult(
                CommandOutcome(
                    ok = false,
                    supported = false,
                    reason = "unsupported",
                    detail = "Screen metrics unavailable"
                )
            )
            return
        }

        when (action) {
            "next_reel" -> {
                releaseHoldIfActive()
                dispatchSwipe(
                    startX = width * 0.50f,
                    startY = height * 0.78f,
                    endX = width * 0.50f,
                    endY = height * 0.22f,
                    durationMs = 280L,
                    successDetail = "Next reel",
                    onResult = onResult
                )
            }
            "prev_reel" -> {
                releaseHoldIfActive()
                dispatchSwipe(
                    startX = width * 0.50f,
                    startY = height * 0.24f,
                    endX = width * 0.50f,
                    endY = height * 0.78f,
                    durationMs = 280L,
                    successDetail = "Previous reel",
                    onResult = onResult
                )
            }
            "pause_resume" -> {
                releaseHoldIfActive()
                val match = findVisibleTarget(TargetControlKind.PLAY_PAUSE, width.toInt(), height.toInt())
                if (match != null && match.first.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    onResult(CommandOutcome(ok = true, detail = "Toggled playback"))
                } else {
                    dispatchTap(
                        x = width * 0.44f,
                        y = height * 0.46f,
                        successDetail = "Toggled playback",
                        onResult = onResult
                    )
                }
            }
            "like" -> {
                releaseHoldIfActive()
                val tapped = tapVisibleTargetNode(
                    kind = TargetControlKind.LIKE,
                    screenWidth = width.toInt(),
                    screenHeight = height.toInt(),
                    successDetail = "Toggled like",
                    onResult = onResult
                )
                if (!tapped) {
                    // Fallback: double-tapping the center Reel surface likes reliably across layouts.
                    dispatchDoubleTap(
                        x = width * 0.44f,
                        y = height * 0.46f,
                        successDetail = "Liked Reel",
                        onResult = onResult
                    )
                }
            }
            "comments" -> {
                releaseHoldIfActive()
                val tapped = tapVisibleTargetNode(
                    kind = TargetControlKind.COMMENTS,
                    screenWidth = width.toInt(),
                    screenHeight = height.toInt(),
                    successDetail = "Opened comments",
                    onResult = onResult
                )
                if (!tapped) {
                    onResult(
                        CommandOutcome(
                            ok = false,
                            supported = true,
                            reason = "node_not_found",
                            detail = "Comments button not found on current Reel screen"
                        )
                    )
                }
            }
            "mute" -> {
                releaseHoldIfActive()
                val tapped = tapVisibleTargetNode(
                    kind = TargetControlKind.MUTE,
                    screenWidth = width.toInt(),
                    screenHeight = height.toInt(),
                    successDetail = "Toggled mute",
                    onResult = onResult
                )
                if (!tapped) {
                    toggleSystemMediaMute(onResult)
                }
            }
            "speed_2x_start" -> startSpeed2xHold(width, height, onResult)
            "speed_2x_stop" -> stopSpeed2xHold(onResult)
            else -> onResult(
                CommandOutcome(
                    ok = false,
                    supported = false,
                    reason = "unsupported",
                    detail = "Unsupported command: $action"
                )
            )
        }
    }

    private fun toggleSystemMediaMute(onResult: (CommandOutcome) -> Unit) {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager == null) {
            onResult(
                CommandOutcome(
                    ok = false,
                    supported = false,
                    reason = "unsupported",
                    detail = "Audio service unavailable"
                )
            )
            return
        }
        audioManager.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            AudioManager.ADJUST_TOGGLE_MUTE,
            AudioManager.FLAG_SHOW_UI
        )
        val muted = audioManager.isStreamMute(AudioManager.STREAM_MUSIC)
        onResult(
            CommandOutcome(
                ok = true,
                active = muted,
                detail = if (muted) "Media muted" else "Media unmuted"
            )
        )
    }

    private fun isInstagramForeground(): Boolean {
        val rootPkg = rootInActiveWindow?.packageName?.toString()
        if (rootPkg != null) {
            return rootPkg == AccessibilityBridge.INSTAGRAM_PACKAGE
        }
        return AccessibilityBridge.state.value.inInstagram
    }

    private fun screenDimensionsPx(): Pair<Float, Float> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = getSystemService(WindowManager::class.java)
            val bounds = wm?.currentWindowMetrics?.bounds
            if (bounds != null) {
                bounds.width().toFloat() to bounds.height().toFloat()
            } else {
                val dm = resources.displayMetrics
                dm.widthPixels.toFloat() to dm.heightPixels.toFloat()
            }
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels.toFloat() to dm.heightPixels.toFloat()
        }
    }

    private fun findVisibleTarget(
        kind: TargetControlKind,
        screenWidth: Int,
        screenHeight: Int
    ): Pair<AccessibilityNodeInfo, UiNodeSnapshot>? {
        val root = rootInActiveWindow ?: return null
        if (root.packageName?.toString() != AccessibilityBridge.INSTAGRAM_PACKAGE) {
            return null
        }

        val nodeMap = HashMap<Int, AccessibilityNodeInfo>(256)
        val snapshot = captureTree(root, nodeMap, nextId = intArrayOf(1), depth = 0)
        val matchedSnap = InstagramNodeMatcher.findMatchingNode(
            root = snapshot,
            kind = kind,
            screenWidth = screenWidth,
            screenHeight = screenHeight
        ) ?: return null
        val targetNode = nodeMap[matchedSnap.id] ?: return null

        var clickable: AccessibilityNodeInfo? = targetNode
        while (clickable != null && !clickable.isClickable) {
            clickable = clickable.parent
        }
        return (clickable ?: targetNode) to matchedSnap
    }

    private fun tapVisibleTargetNode(
        kind: TargetControlKind,
        screenWidth: Int,
        screenHeight: Int,
        successDetail: String,
        onResult: (CommandOutcome) -> Unit
    ): Boolean {
        val (node, snap) = findVisibleTarget(kind, screenWidth, screenHeight) ?: return false
        // Prefer a real touch tap at the visible node bounds since modern Instagram views often ignore ACTION_CLICK.
        if (snap.isOnScreen(screenWidth, screenHeight)) {
            dispatchTap(
                x = snap.centerX,
                y = snap.centerY,
                successDetail = successDetail,
                onResult = onResult
            )
            return true
        }
        if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            onResult(CommandOutcome(ok = true, detail = successDetail))
            return true
        }
        return false
    }

    private fun captureTree(
        node: AccessibilityNodeInfo,
        nodeMap: MutableMap<Int, AccessibilityNodeInfo>,
        nextId: IntArray,
        depth: Int
    ): UiNodeSnapshot? {
        if (depth > MAX_TREE_DEPTH || nodeMap.size >= MAX_TREE_NODES) return null
        val id = nextId[0]++
        nodeMap[id] = node

        val rect = Rect()
        node.getBoundsInScreen(rect)

        val children = ArrayList<UiNodeSnapshot>(node.childCount.coerceAtLeast(0))
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val childSnap = captureTree(child, nodeMap, nextId, depth + 1)
            if (childSnap != null) {
                children.add(childSnap)
            }
        }
        return UiNodeSnapshot(
            id = id,
            viewIdResourceName = node.viewIdResourceName,
            contentDescription = node.contentDescription?.toString(),
            text = node.text?.toString(),
            isClickable = node.isClickable,
            isVisibleToUser = node.isVisibleToUser,
            boundsLeft = rect.left,
            boundsTop = rect.top,
            boundsRight = rect.right,
            boundsBottom = rect.bottom,
            children = children
        )
    }

    private fun dispatchSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long,
        successDetail: String,
        onResult: (CommandOutcome) -> Unit
    ) {
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val accepted = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onResult(CommandOutcome(ok = true, detail = successDetail))
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onResult(
                        CommandOutcome(
                            ok = false,
                            reason = "gesture_cancelled",
                            detail = "Gesture interrupted on phone"
                        )
                    )
                }
            },
            mainHandler
        )
        if (!accepted) {
            onResult(
                CommandOutcome(
                    ok = false,
                    reason = "gesture_cancelled",
                    detail = "Android rejected gesture dispatch"
                )
            )
        }
    }

    private fun dispatchTap(
        x: Float,
        y: Float,
        successDetail: String,
        onResult: (CommandOutcome) -> Unit
    ) {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 75L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val accepted = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onResult(CommandOutcome(ok = true, detail = successDetail))
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onResult(
                        CommandOutcome(
                            ok = false,
                            reason = "gesture_cancelled",
                            detail = "Tap gesture interrupted"
                        )
                    )
                }
            },
            mainHandler
        )
        if (!accepted) {
            onResult(
                CommandOutcome(
                    ok = false,
                    reason = "gesture_cancelled",
                    detail = "Android rejected tap gesture"
                )
            )
        }
    }

    private fun dispatchDoubleTap(
        x: Float,
        y: Float,
        successDetail: String,
        onResult: (CommandOutcome) -> Unit
    ) {
        val p1 = Path().apply { moveTo(x, y) }
        val p2 = Path().apply { moveTo(x, y) }
        val s1 = GestureDescription.StrokeDescription(p1, 0L, 50L)
        val s2 = GestureDescription.StrokeDescription(p2, 120L, 50L)
        val gesture = GestureDescription.Builder()
            .addStroke(s1)
            .addStroke(s2)
            .build()
        val accepted = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onResult(CommandOutcome(ok = true, detail = successDetail))
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onResult(
                        CommandOutcome(
                            ok = false,
                            reason = "gesture_cancelled",
                            detail = "Double-tap interrupted"
                        )
                    )
                }
            },
            mainHandler
        )
        if (!accepted) {
            onResult(
                CommandOutcome(
                    ok = false,
                    reason = "gesture_cancelled",
                    detail = "Android rejected double-tap gesture"
                )
            )
        }
    }

    private fun startSpeed2xHold(
        width: Float,
        height: Float,
        onResult: (CommandOutcome) -> Unit
    ) {
        releaseHoldIfActive()
        val holdX = width * 0.89f
        val holdY = height * 0.30f
        val path = Path().apply { moveTo(holdX, holdY) }
        val holdStroke = GestureDescription.StrokeDescription(path, 0L, HOLD_MAX_MS, true)
        val gesture = GestureDescription.Builder().addStroke(holdStroke).build()

        activeHoldStroke = holdStroke
        holdEndPoint = holdX to holdY
        mainHandler.removeCallbacks(holdSafetyRelease)
        mainHandler.postDelayed(holdSafetyRelease, HOLD_MAX_MS)

        val accepted = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) = Unit

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    activeHoldStroke = null
                    holdEndPoint = null
                    mainHandler.removeCallbacks(holdSafetyRelease)
                }
            },
            mainHandler
        )

        if (accepted) {
            onResult(CommandOutcome(ok = true, active = true, detail = "2× speed active"))
        } else {
            activeHoldStroke = null
            holdEndPoint = null
            mainHandler.removeCallbacks(holdSafetyRelease)
            onResult(
                CommandOutcome(
                    ok = false,
                    active = false,
                    reason = "gesture_cancelled",
                    detail = "Could not start 2× press-and-hold"
                )
            )
        }
    }

    private fun stopSpeed2xHold(onResult: (CommandOutcome) -> Unit) {
        val released = releaseHoldIfActive()
        onResult(
            CommandOutcome(
                ok = true,
                active = false,
                detail = if (released) "2× speed stopped" else "2× speed idle"
            )
        )
    }

    private fun releaseHoldIfActive(): Boolean {
        mainHandler.removeCallbacks(holdSafetyRelease)
        val hold = activeHoldStroke ?: return false
        val pt = holdEndPoint ?: return false
        activeHoldStroke = null
        holdEndPoint = null

        val releasePath = Path().apply { moveTo(pt.first, pt.second) }
        val releaseStroke = hold.continueStroke(releasePath, 0L, 45L, false)
        val gesture = GestureDescription.Builder().addStroke(releaseStroke).build()
        dispatchGesture(gesture, null, mainHandler)
        return true
    }

    private companion object {
        const val MAX_TREE_DEPTH = 24
        const val MAX_TREE_NODES = 1200
        const val HOLD_MAX_MS = 15_000L
    }
}
