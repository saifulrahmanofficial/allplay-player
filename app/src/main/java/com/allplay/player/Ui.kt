package com.allplay.player

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Programmatic view helpers: the whole UI is built in code, no layouts. */
object Ui {
    val ACCENT = Color.rgb(0xE8, 0x59, 0x0C)
    val BG = Color.rgb(0xF6, 0xF7, 0xF9)
    val TEXT = Color.rgb(0x1B, 0x1E, 0x23)
    val MUTED = Color.rgb(0x6B, 0x72, 0x80)
    val DIVIDER = Color.rgb(0xE5, 0xE7, 0xEB)
    val WHITE = Color.WHITE

    fun dp(context: Context, value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics
        ).toInt()

    fun lp(context: Context, w: Int, h: Int): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(
            if (w == -1) ViewGroup.LayoutParams.MATCH_PARENT else dp(context, w),
            if (h == -1) ViewGroup.LayoutParams.MATCH_PARENT else dp(context, h)
        )
        return p
    }

    fun margins(p: LinearLayout.LayoutParams, context: Context, l: Int, t: Int, r: Int, b: Int): LinearLayout.LayoutParams {
        p.setMargins(dp(context, l), dp(context, t), dp(context, r), dp(context, b))
        return p
    }

    fun rounded(color: Int, radiusDp: Int, context: Context): GradientDrawable {
        val g = GradientDrawable()
        g.shape = GradientDrawable.RECTANGLE
        g.cornerRadius = dp(context, radiusDp).toFloat()
        g.setColor(color)
        return g
    }

    fun text(
        context: Context, value: String, sizeSp: Float, color: Int,
        bold: Boolean = false, gravity: Int = Gravity.START
    ): TextView {
        val tv = TextView(context)
        tv.text = value
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        tv.setTextColor(color)
        tv.gravity = gravity
        if (bold) tv.typeface = Typeface.DEFAULT_BOLD
        return tv
    }

    fun icon(context: Context, resId: Int, sizeDp: Int, tint: Int): ImageView {
        val iv = ImageView(context)
        iv.setImageResource(resId)
        iv.setColorFilter(tint)
        iv.layoutParams = LinearLayout.LayoutParams(dp(context, sizeDp), dp(context, sizeDp))
        return iv
    }

    fun card(context: Context): LinearLayout {
        val card = LinearLayout(context)
        card.orientation = LinearLayout.VERTICAL
        card.background = rounded(WHITE, 18, context)
        card.setPadding(dp(context, 16), dp(context, 14), dp(context, 16), dp(context, 14))
        card.elevation = dp(context, 2).toFloat()
        return card
    }

    fun accentButton(context: Context, label: String): TextView {
        val b = text(context, label, 16f, WHITE, bold = true, gravity = Gravity.CENTER)
        b.background = rounded(ACCENT, 16, context)
        b.setPadding(dp(context, 16), dp(context, 14), dp(context, 16), dp(context, 14))
        b.isClickable = true
        return b
    }

    fun plainButton(context: Context, label: String): TextView {
        val b = text(context, label, 15f, TEXT, bold = false, gravity = Gravity.CENTER)
        val g = rounded(WHITE, 16, context)
        g.setStroke(dp(context, 1), DIVIDER)
        b.background = g
        b.setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12))
        b.isClickable = true
        return b
    }

    fun screenRoot(activity: Activity): LinearLayout {
        val root = LinearLayout(activity)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(BG)
        root.fitsSystemWindows = true
        return root
    }

    fun header(activity: Activity, title: String, subtitle: String? = null): LinearLayout {
        val box = LinearLayout(activity)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(activity, 20), dp(activity, 18), dp(activity, 20), dp(activity, 6))
        box.addView(text(activity, title, 26f, TEXT, bold = true))
        if (subtitle != null) {
            box.addView(text(activity, subtitle, 13f, MUTED))
        }
        return box
    }

    fun rowLayout(context: Context): LinearLayout {
        val row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
        row.isClickable = true
        return row
    }
}
