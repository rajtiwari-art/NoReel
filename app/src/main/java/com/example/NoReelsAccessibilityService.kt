package com.example

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.SystemClock
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

const val MODE_BLOCK = true

class NoReelsAccessibilityService : AccessibilityService() {

  private var lastActionTime = 0L
  private var burstWindowStartTime = 0L
  private var burstActionCount = 0
  private var pausedUntilTime = 0L

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    if (event == null) return
    if (event.packageName?.toString() != YOUTUBE_PACKAGE) return

    val eventType = event.eventType
    if (
      eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
        eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
    ) {
      return
    }

    val now = SystemClock.elapsedRealtime()
    if (shouldThrottle(now)) return

    val root = rootInActiveWindow ?: return
    try {
      if (root.packageName?.toString() != YOUTUBE_PACKAGE) return
      if (root.isPassword) return
      if (!isShortsScreen(root)) return

      recordAction(now)
      if (MODE_BLOCK) {
        performGlobalAction(GLOBAL_ACTION_BACK)
      } else {
        performSwipeUpGesture()
      }
    } finally {
      recycleNodeCompat(root)
    }
  }

  override fun onInterrupt() {
    // No state or logging required.
  }

  private fun shouldThrottle(now: Long): Boolean {
    if (now < pausedUntilTime) return true
    if (lastActionTime != 0L && now - lastActionTime < DEBOUNCE_MS) return true
    return false
  }

  private fun recordAction(now: Long) {
    if (burstWindowStartTime == 0L || now - burstWindowStartTime > BURST_WINDOW_MS) {
      burstWindowStartTime = now
      burstActionCount = 1
    } else {
      burstActionCount += 1
    }
    lastActionTime = now
    if (burstActionCount >= MAX_ACTIONS_IN_WINDOW) {
      pausedUntilTime = now + PAUSE_DURATION_MS
      burstActionCount = 0
    }
  }

  private fun isShortsScreen(root: AccessibilityNodeInfo): Boolean {
    if (hasShortsViewId(root)) return true
    return hasShortsFallbackMarkers(root)
  }

  private fun hasShortsViewId(root: AccessibilityNodeInfo): Boolean {
    for (viewId in SHORTS_VIEW_IDS) {
      val matches = root.findAccessibilityNodeInfosByViewId(viewId) ?: continue
      var found = false
      for (node in matches) {
        if (!node.isPassword && node.isVisibleToUser) {
          found = true
        }
        recycleNodeCompat(node)
      }
      if (found) return true
    }
    return false
  }

  private fun hasShortsFallbackMarkers(root: AccessibilityNodeInfo): Boolean {
    var hasShortsLabel = false
    var hasLike = false
    var hasDislike = false
    var hasComment = false
    var hasShare = false

    val queue = ArrayDeque<AccessibilityNodeInfo>()
    for (i in 0 until root.childCount) {
      root.getChild(i)?.let { queue.addLast(it) }
    }

    var visited = 0
    try {
      while (queue.isNotEmpty() && visited < MAX_TRAVERSAL_NODES) {
        val node = queue.removeFirst()
        visited += 1
        try {
          if (node.isPassword) continue

          if (node.isVisibleToUser) {
            val desc = node.contentDescription
            if (desc != null) {
              if (!hasShortsLabel && desc.contains(MARKER_SHORTS, ignoreCase = true)) {
                hasShortsLabel = true
              }
              if (!hasDislike && desc.contains(MARKER_DISLIKE, ignoreCase = true)) {
                hasDislike = true
              } else if (!hasLike && desc.contains(MARKER_LIKE, ignoreCase = true)) {
                hasLike = true
              }
              if (!hasComment && desc.contains(MARKER_COMMENT, ignoreCase = true)) {
                hasComment = true
              }
              if (!hasShare && desc.contains(MARKER_SHARE, ignoreCase = true)) {
                hasShare = true
              }
            }

            if (hasShortsLabel && hasLike && hasDislike && hasComment && hasShare) {
              return true
            }
          }

          val childCount = node.childCount
          for (i in 0 until childCount) {
            if (visited + queue.size >= MAX_TRAVERSAL_NODES) break
            node.getChild(i)?.let { queue.addLast(it) }
          }
        } finally {
          recycleNodeCompat(node)
        }
      }
    } finally {
      while (queue.isNotEmpty()) {
        recycleNodeCompat(queue.removeFirst())
      }
    }

    return false
  }

  private fun performSwipeUpGesture() {
    val (width, height) = getScreenDimensions()
    if (width <= 0f || height <= 0f) return

    val centerX = width * 0.5f
    val startY = height * 0.72f
    val endY = height * 0.25f

    val path = Path().apply {
      moveTo(centerX, startY)
      lineTo(centerX, endY)
    }
    val stroke = GestureDescription.StrokeDescription(path, 0L, SWIPE_DURATION_MS)
    val gesture = GestureDescription.Builder().addStroke(stroke).build()
    dispatchGesture(gesture, null, null)
  }

  private fun getScreenDimensions(): Pair<Float, Float> {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val windowManager = getSystemService(WindowManager::class.java)
      if (windowManager != null) {
        val bounds = windowManager.currentWindowMetrics.bounds
        return bounds.width().toFloat() to bounds.height().toFloat()
      }
    }
    val metrics = resources.displayMetrics
    return metrics.widthPixels.toFloat() to metrics.heightPixels.toFloat()
  }

  @Suppress("DEPRECATION")
  private fun recycleNodeCompat(node: AccessibilityNodeInfo) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      node.recycle()
    }
  }

  companion object {
    private const val YOUTUBE_PACKAGE = "com.google.android.youtube"

    private val SHORTS_VIEW_IDS = listOf(
      "com.google.android.youtube:id/reel_player_page_container",
      "com.google.android.youtube:id/reel_recycler",
      "com.google.android.youtube:id/shorts_container",
    )

    private const val MARKER_SHORTS = "Shorts"
    private const val MARKER_LIKE = "like"
    private const val MARKER_DISLIKE = "dislike"
    private const val MARKER_COMMENT = "comment"
    private const val MARKER_SHARE = "share"

    private const val DEBOUNCE_MS = 1000L
    private const val BURST_WINDOW_MS = 5000L
    private const val MAX_ACTIONS_IN_WINDOW = 3
    private const val PAUSE_DURATION_MS = 5000L
    private const val SWIPE_DURATION_MS = 220L
    private const val MAX_TRAVERSAL_NODES = 300
  }
}
