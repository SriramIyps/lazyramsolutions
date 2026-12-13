package com.sriram.reelremote.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InstagramNodeMatcherTest {

    @Test
    fun `finds like and unlike nodes by description or resource id`() {
        val tree = UiNodeSnapshot(
            id = 1,
            viewIdResourceName = "com.instagram.android:id/root",
            contentDescription = null,
            text = null,
            isClickable = false,
            children = listOf(
                UiNodeSnapshot(
                    id = 2,
                    viewIdResourceName = "com.instagram.android:id/caption",
                    contentDescription = "People who like this video",
                    text = null,
                    isClickable = true
                ),
                UiNodeSnapshot(
                    id = 3,
                    viewIdResourceName = "com.instagram.android:id/row_feed_button_like",
                    contentDescription = "Like",
                    text = null,
                    isClickable = true
                )
            )
        )
        assertEquals(3, InstagramNodeMatcher.findMatchingNodeId(tree, TargetControlKind.LIKE))
    }

    @Test
    fun `finds mute control and avoids unrelated nodes`() {
        val tree = UiNodeSnapshot(
            id = 1,
            viewIdResourceName = null,
            contentDescription = null,
            text = null,
            isClickable = false,
            children = listOf(
                UiNodeSnapshot(
                    id = 4,
                    viewIdResourceName = null,
                    contentDescription = "More options",
                    text = null,
                    isClickable = true
                ),
                UiNodeSnapshot(
                    id = 5,
                    viewIdResourceName = "com.instagram.android:id/audio_indicator",
                    contentDescription = "Sound off",
                    text = null,
                    isClickable = true
                )
            )
        )
        assertEquals(5, InstagramNodeMatcher.findMatchingNodeId(tree, TargetControlKind.MUTE))
    }

    @Test
    fun `finds comments control and avoids add comment input box`() {
        val tree = UiNodeSnapshot(
            id = 1,
            viewIdResourceName = null,
            contentDescription = null,
            text = null,
            isClickable = false,
            children = listOf(
                UiNodeSnapshot(
                    id = 6,
                    viewIdResourceName = "com.instagram.android:id/layout_comment_thread_edittext",
                    contentDescription = "Add a comment...",
                    text = null,
                    isClickable = true
                ),
                UiNodeSnapshot(
                    id = 7,
                    viewIdResourceName = "com.instagram.android:id/comment_button",
                    contentDescription = "Comment",
                    text = null,
                    isClickable = true
                )
            )
        )
        assertEquals(7, InstagramNodeMatcher.findMatchingNodeId(tree, TargetControlKind.COMMENTS))
    }

    @Test
    fun `returns null when target control is absent from screen`() {
        val tree = UiNodeSnapshot(
            id = 1,
            viewIdResourceName = "com.instagram.android:id/profile",
            contentDescription = "Profile picture",
            text = null,
            isClickable = true
        )
        assertNull(InstagramNodeMatcher.findMatchingNodeId(tree, TargetControlKind.LIKE))
        assertNull(InstagramNodeMatcher.findMatchingNodeId(tree, TargetControlKind.COMMENTS))
        assertNull(InstagramNodeMatcher.findMatchingNodeId(tree, TargetControlKind.MUTE))
    }
}
