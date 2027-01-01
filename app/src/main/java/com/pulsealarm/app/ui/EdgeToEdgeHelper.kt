package com.pulsealarm.app.ui

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

object EdgeToEdgeHelper {

    /**
     * Pads a root view by the status bar (top), navigation bar (bottom), and optional IME (keyboard)
     * so headers and bottom Save/Cancel buttons are never overlapped on Android 15+ edge-to-edge.
     */
    fun applySystemBarPadding(root: View, includeIme: Boolean = false) {
        val initialLeft = root.paddingLeft
        val initialTop = root.paddingTop
        val initialRight = root.paddingRight
        val initialBottom = root.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val types = if (includeIme) {
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            } else {
                WindowInsetsCompat.Type.systemBars()
            }
            val bars = insets.getInsets(types)
            view.updatePadding(
                left = initialLeft + bars.left,
                top = initialTop + bars.top,
                right = initialRight + bars.right,
                bottom = initialBottom + bars.bottom
            )
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }

    /**
     * Applies only top inset padding to a view (e.g., header text over a full-bleed illustration).
     */
    fun applyTopInsetPadding(target: View) {
        val initialTop = target.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(target) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.updatePadding(top = initialTop + bars.top)
            insets
        }
        ViewCompat.requestApplyInsets(target)
    }

    /**
     * Applies only bottom inset padding to a view (e.g., floating bottom bar over the nav bar).
     */
    fun applyBottomInsetPadding(target: View) {
        val initialBottom = target.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(target) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.updatePadding(bottom = initialBottom + bars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(target)
    }
}
