package com.sriram.reelremote.accessibility

data class UiNodeSnapshot(
    val id: Int,
    val viewIdResourceName: String?,
    val contentDescription: String?,
    val text: String?,
    val isClickable: Boolean,
    val isVisibleToUser: Boolean = true,
    val boundsLeft: Int = 0,
    val boundsTop: Int = 0,
    val boundsRight: Int = 100,
    val boundsBottom: Int = 100,
    val children: List<UiNodeSnapshot> = emptyList()
) {
    val centerX: Float get() = (boundsLeft + boundsRight) / 2f
    val centerY: Float get() = (boundsTop + boundsBottom) / 2f

    fun isOnScreen(screenWidth: Int, screenHeight: Int): Boolean {
        if (!isVisibleToUser) return false
        if (boundsRight <= boundsLeft || boundsBottom <= boundsTop) return false
        val cx = centerX
        val cy = centerY
        return cx >= 0f && cx <= screenWidth && cy >= 0f && cy <= screenHeight
    }
}

enum class TargetControlKind {
    LIKE,
    COMMENTS,
    MUTE,
    PLAY_PAUSE
}

object InstagramNodeMatcher {
    private val likeViewIds = setOf(
        "row_feed_button_like",
        "like_button",
        "reel_like_button",
        "clips_like_button"
    )

    private val commentViewIds = setOf(
        "row_feed_button_comment",
        "comment_button",
        "comments_button",
        "reel_comment_button",
        "clips_comment_button"
    )

    private val muteViewIds = setOf(
        "mute_button",
        "audio_button",
        "sound_button",
        "volume_button",
        "clips_audio_button",
        "clips_volume_button",
        "audio_indicator"
    )

    private val playPauseViewIds = setOf(
        "clips_video_container",
        "video_container",
        "reel_viewer_video_container",
        "play_pause_button"
    )

    fun findMatchingNode(
        root: UiNodeSnapshot?,
        kind: TargetControlKind,
        screenWidth: Int = Int.MAX_VALUE,
        screenHeight: Int = Int.MAX_VALUE
    ): UiNodeSnapshot? {
        if (root == null) return null
        val queue = ArrayDeque<UiNodeSnapshot>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (current.isOnScreen(screenWidth, screenHeight) && matches(current, kind)) {
                return current
            }
            for (child in current.children) {
                queue.addLast(child)
            }
        }
        return null
    }

    fun findMatchingNodeId(
        root: UiNodeSnapshot?,
        kind: TargetControlKind,
        screenWidth: Int = Int.MAX_VALUE,
        screenHeight: Int = Int.MAX_VALUE
    ): Int? = findMatchingNode(root, kind, screenWidth, screenHeight)?.id

    fun matches(node: UiNodeSnapshot, kind: TargetControlKind): Boolean {
        val resName = node.viewIdResourceName
            ?.substringAfterLast('/')
            ?.lowercase()
            .orEmpty()
        val desc = node.contentDescription?.trim()?.lowercase().orEmpty()

        return when (kind) {
            TargetControlKind.LIKE -> {
                if (resName in likeViewIds) return true
                matchesLikeDescription(desc)
            }
            TargetControlKind.COMMENTS -> {
                if (resName in commentViewIds) return true
                matchesCommentsDescription(desc)
            }
            TargetControlKind.MUTE -> {
                if (resName in muteViewIds) return true
                matchesMuteDescription(desc)
            }
            TargetControlKind.PLAY_PAUSE -> {
                if (resName in playPauseViewIds && node.isClickable) return true
                desc == "play" || desc == "pause" || desc == "play video" || desc == "pause video"
            }
        }
    }

    private fun matchesLikeDescription(desc: String): Boolean {
        if (desc.isEmpty()) return false
        return desc == "like" ||
            desc == "unlike" ||
            desc == "liked" ||
            desc.startsWith("like,") ||
            desc.startsWith("unlike,") ||
            (desc.startsWith("like ") && !desc.startsWith("like this")) ||
            desc.startsWith("unlike ") ||
            desc == "double tap to like"
    }

    private fun matchesCommentsDescription(desc: String): Boolean {
        if (desc.isEmpty()) return false
        return desc == "comment" ||
            desc == "comments" ||
            desc == "view comments" ||
            desc == "open comments" ||
            desc.startsWith("comment,") ||
            desc.startsWith("comments,") ||
            desc.startsWith("comment ") ||
            desc.startsWith("comments ") ||
            (desc.startsWith("view all ") && desc.contains("comment"))
    }

    private fun matchesMuteDescription(desc: String): Boolean {
        if (desc.isEmpty()) return false
        return desc.contains("mute") ||
            desc.contains("unmute") ||
            desc == "sound on" ||
            desc == "sound off" ||
            desc == "audio on" ||
            desc == "audio off" ||
            desc.contains("turn on sound") ||
            desc.contains("turn off sound") ||
            desc.contains("volume")
    }
}
