package com.sriram.reelremote.accessibility

data class UiNodeSnapshot(
    val id: Int,
    val viewIdResourceName: String?,
    val contentDescription: String?,
    val text: String?,
    val isClickable: Boolean,
    val children: List<UiNodeSnapshot> = emptyList()
)

enum class TargetControlKind {
    LIKE,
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

    private val muteViewIds = setOf(
        "mute_button",
        "audio_button",
        "sound_button",
        "volume_button",
        "clips_audio_button",
        "audio_indicator"
    )

    private val playPauseViewIds = setOf(
        "clips_video_container",
        "video_container",
        "reel_viewer_video_container",
        "play_pause_button"
    )

    fun findMatchingNodeId(root: UiNodeSnapshot?, kind: TargetControlKind): Int? {
        if (root == null) return null
        val queue = ArrayDeque<UiNodeSnapshot>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (matches(current, kind)) {
                return current.id
            }
            for (child in current.children) {
                queue.addLast(child)
            }
        }
        return null
    }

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
            desc.startsWith("like ") ||
            desc.startsWith("unlike ") ||
            desc == "double tap to like"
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
            desc.contains("turn off sound")
    }
}
