package com.trigr.android

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class TextExpansionService : AccessibilityService() {

    private var lastEventNanos: Long = 0L

    // Tracks the last replacement we performed so we can ignore the
    // self-triggered TYPE_VIEW_TEXT_CHANGED event that follows it.
    @Volatile
    private var lastReplacementText: String? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) return

        // Debounce: ignore events that fire within 80ms of the previous one.
        val now = System.nanoTime()
        if (now - lastEventNanos < DEBOUNCE_NANOS) return
        lastEventNanos = now

        val map = expansionMap
        if (map.isEmpty()) return

        val source: AccessibilityNodeInfo = event.source ?: return
        try {
            val current = source.text?.toString() ?: return
            if (current.isBlank()) return

            // Skip if this is the echo of our own replacement.
            val pending = lastReplacementText
            if (pending != null && current == pending) {
                lastReplacementText = null
                return
            }

            // Trigger mode is always "space" for MVP — match "<trigger> "
            // at the very end of the current text.
            for ((trigger, expansion) in map) {
                val needle = trigger + " "
                if (!current.endsWith(needle)) continue

                val replacement = current.substring(0, current.length - needle.length) +
                    expansion + " "

                val args = Bundle().apply {
                    putCharSequence(
                        AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                        replacement
                    )
                }
                lastReplacementText = replacement
                val ok = source.performAction(
                    AccessibilityNodeInfo.ACTION_SET_TEXT,
                    args
                )

                if (ok) {
                    val cursor = Bundle().apply {
                        putInt(
                            AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,
                            replacement.length
                        )
                        putInt(
                            AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,
                            replacement.length
                        )
                    }
                    source.performAction(
                        AccessibilityNodeInfo.ACTION_SET_SELECTION,
                        cursor
                    )

                    val preview = expansion.take(40).replace("\n", " ")
                    Log.d(TAG, "Expanded: [$trigger] -> [$preview]")
                } else {
                    lastReplacementText = null
                    Log.w(TAG, "ACTION_SET_TEXT failed for trigger [$trigger]")
                }
                break
            }
        } finally {
            @Suppress("DEPRECATION")
            source.recycle()
        }
    }

    override fun onInterrupt() {
        // No-op
    }

    companion object {
        private const val TAG = "TrigrService"
        private const val DEBOUNCE_NANOS = 80_000_000L // 80ms

        @Volatile
        private var expansionMap: Map<String, String> = emptyMap()

        fun loadExpansions(map: Map<String, String>) {
            expansionMap = map
            Log.d(TAG, "Loaded ${map.size} expansions into service")
        }
    }
}
