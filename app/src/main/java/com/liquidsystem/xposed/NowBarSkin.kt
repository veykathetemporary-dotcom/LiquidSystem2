package com.liquidsystem.xposed

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.PowerManager
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.annotation.RequiresApi
import com.liquidsystem.nowbar.LiquidGlassRenderer
import com.liquidsystem.nowbar.NowBarConfig
import com.liquidsystem.nowbar.NowBarGeometry
import com.liquidsystem.nowbar.Track
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** How a container clipped before any card changed it; shared by every card inside it. */
private class Clip(val children: Boolean, val padding: Boolean) {
    var users = 0
}

/** A container that was made bigger: Samsung's own size, and the size last written to it. */
private class Grown(var width: Int, var height: Int) {
    var setWidth = width
    var setHeight = height
    var users = 0
}

// Cards can share a container, so its original values are kept once, not once per card.
private val clips = WeakHashMap<ViewGroup, Clip>()
private val growths = WeakHashMap<View, Grown>()

// Samsung's view names, as found on a Galaxy S25: the card that is the visible bar, the expanded
// player, layers that paint over the bar, and the coloured lighting behind the content.
private const val PILL_ID = "nowbar_cardview_background"
private const val EXPANDED_ID = "expand_content_rootview"
private val PAINT_IDS = setOf("stack_background_cardview", "nowbar_card_border_stroke_view")
private val LIGHT_IDS = setOf("background_shader_parent")

/** Draws nothing, but keeps the original's rounded shape so content is still clipped to it. */
internal class MutedDrawable(val original: Drawable) : Drawable() {
    override fun draw(canvas: Canvas) = Unit
    override fun getOutline(outline: Outline) {
        original.bounds = bounds
        original.getOutline(outline)
        outline.alpha = 0f
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSPARENT
}

private const val SIZE = 0
private const val PADDING = 1
private const val PARENT = 2

/**
 * Re-dresses one of Samsung's Now Bar cards in liquid glass. Samsung's own text, artwork and
 * buttons stay where they are and keep working. Every changed property is remembered and put
 * back by [restore].
 */
@RequiresApi(33)
internal class NowBarSkin(
    val card: ViewGroup,
    val name: String,
    private var config: NowBarConfig,
    private val wallpaper: () -> Wallpaper?,
    private val covers: () -> Unit,
    private val guard: (() -> Unit) -> Unit,
    private val gaveUp: () -> Unit
) : ViewTreeObserver.OnPreDrawListener {

    private val density = card.resources.displayMetrics.density
    private val names = WeakHashMap<View, String>()

    // The glass takes the place of the card Samsung actually draws the bar with.
    private val pill: View = descendants(card, 4).firstOrNull { idName(it).startsWith(PILL_ID) } ?: card
    private val expanded: View? = descendants(card, 4).firstOrNull { idName(it) == EXPANDED_ID }
    // Inner spacing goes on the content, not on the bar itself.
    private val padded: View = (pill as? ViewGroup)?.takeIf { it !== card }?.let { group ->
        (0 until group.childCount).map { group.getChildAt(it) }.firstOrNull { idName(it) == "normal_content_rootview" }
    } ?: card

    private val renderer = LiquidGlassRenderer(density).also { it.config = config }
    private val glass = GlassDrawable(pill, renderer)
    private val expandedRenderer = expanded?.let { LiquidGlassRenderer(density).also { r -> r.config = config } }
    private val expandedGlass = expanded?.let { view -> GlassDrawable(view, expandedRenderer!!) }
    private var appliedWallpaper: Wallpaper? = null

    private var background: Drawable? = pill.background
    private var expandedBackground: Drawable? = expanded?.background
    private val clipToOutline = pill.clipToOutline
    private var frames = 0
    private val unclipped = mutableListOf<ViewGroup>()
    private val muted = WeakHashMap<View, MutedDrawable>()
    private val hiddenImages = WeakHashMap<View, Float>()
    private val hiddenContent = WeakHashMap<View, Float>()

    // Geometry: what Samsung asked for, and what we last set.
    private var geometryActive = false
    private var samsungWidth = 0
    private var samsungHeight = 0
    private var setWidth = 0
    private var setHeight = 0
    private var natural: Natural? = null
    private var signature = 0
    private var padding = paddingOf(padded)
    private var setPadding: Padding? = null
    private var baseX = card.translationX
    private var baseY = card.translationY
    private var setX = Float.NaN
    private var setY = Float.NaN
    private val grownParents = mutableSetOf<View>()
    private var seenWidth = Int.MIN_VALUE
    private var seenHeight = Int.MIN_VALUE
    private val overrides = IntArray(3)
    private var overridesSince = 0L
    private var remeasuredAt = 0L
    private var skippedLastFrame = false

    /** True once Samsung kept undoing our size, so size and position are left to Samsung. */
    var geometryBlocked = false
        private set

    private var contentHidden = false
    private var entrancePending = true
    private var tickScheduled = false
    private val tick = Runnable {
        tickScheduled = false
        redraw()
    }

    private class Natural(
        val centerOffset: Float,
        val expanded: Boolean,
        val needWidth: Float,
        val needHeight: Float
    )

    private data class Padding(val left: Int, val top: Int, val right: Int, val bottom: Int)

    fun attach() {
        var parent = pill.parent
        var level = 0
        while (parent is ViewGroup && level < 5) {
            val container = parent
            clips.getOrPut(container) { Clip(container.clipChildren, container.clipToPadding) }.users++
            unclipped += container
            parent.clipChildren = false
            parent.clipToPadding = false
            parent = parent.parent
            level++
        }
        cover()
        card.viewTreeObserver.addOnPreDrawListener(this)
        redraw()
    }

    fun update(next: NowBarConfig) {
        config = next
        renderer.config = next
        expandedRenderer?.config = next
        geometryBlocked = false
        overrides.fill(0)
        if (!next.trackTransition && !next.dropletEntrance) renderer.cancelAnimations()
        redraw()
    }

    fun playEntrance() {
        entrancePending = true
        redraw()
    }

    fun showTrack(track: Track) {
        if (!card.isShown) return
        renderer.showTrack(track, SystemClock.uptimeMillis())
        redraw()
    }

    /** What was found and covered on this card, for the report. */
    fun describe(): String {
        fun kind(value: Any?) = value?.javaClass?.name?.substringAfterLast('.') ?: "none"
        return "$name ${card.width}x${card.height} glassOn=${idName(pill).ifEmpty { "card" }} ${pill.width}x${pill.height}" +
            " samsungBg=${kind(background)} muted=${muted.keys.map { idName(it).ifEmpty { kind(it) } }}" +
            " expanded=${expanded != null} frames=$frames sizePaused=$geometryBlocked"
    }

    fun hasText(text: String): Boolean = descendants(card).any { it is TextView && it.text?.toString() == text }

    fun restore() {
        card.removeCallbacks(tick)
        card.viewTreeObserver.removeOnPreDrawListener(this)
        renderer.cancelAnimations()
        releaseGeometry()
        hiddenContent.forEach { (view, alpha) ->
            view.animate().cancel()
            view.alpha = alpha
        }
        hiddenContent.clear()
        hiddenImages.forEach { (view, alpha) -> view.alpha = alpha }
        hiddenImages.clear()
        muted.forEach { (view, stand) -> if (view.background === stand) putBack(view, stand.original) }
        muted.clear()
        if (pill.background === glass) putBack(pill, background)
        expanded?.let { if (it.background === expandedGlass) putBack(it, expandedBackground) }
        pill.clipToOutline = clipToOutline
        unclipped.forEach { parent ->
            val clip = clips[parent] ?: return@forEach
            if (--clip.users > 0) return@forEach
            parent.clipChildren = clip.children
            parent.clipToPadding = clip.padding
            clips.remove(parent)
        }
        unclipped.clear()
        redraw()
    }

    /** A background can bring its own padding with it, so the view's padding is put back after. */
    private fun putBack(view: View, drawable: Drawable?) {
        val keep = Padding(view.paddingLeft, view.paddingTop, view.paddingRight, view.paddingBottom)
        view.background = drawable
        view.setPadding(keep.left, keep.top, keep.right, keep.bottom)
    }

    override fun onPreDraw(): Boolean {
        var draw = true
        guard { draw = frame() }
        return draw
    }

    private fun frame(): Boolean {
        if (!card.isShown || card.width == 0 || card.height == 0) return true
        frames++
        val now = SystemClock.uptimeMillis()
        cover()
        refreshWallpaper()
        covers()
        hideSamsungPaint()
        // Samsung shrinks a card it is not showing to nothing; there is no bar to draw then.
        val present = pill.width > 1 && pill.height > 1
        if (present && !renderer.isSized) renderer.setSize(pill.width.toFloat(), pill.height.toFloat(), now)
        if (present && entrancePending) {
            entrancePending = false
            renderer.startEntrance(now)
        }

        if (config.customGeometry && !geometryBlocked) {
            if (!applyGeometry(now)) {
                skippedLastFrame = true
                return false
            }
        }
        if (!config.customGeometry || geometryBlocked) {
            releaseGeometry()
            if (present) renderer.setSize(pill.width.toFloat(), pill.height.toFloat(), now)
        }
        skippedLastFrame = false
        val moving = renderer.step(now)
        if (config.customGeometry && !geometryBlocked) {
            resizeCard(now)
            if (geometryBlocked) releaseGeometry()
        }
        hideContent(renderer.showingTrack(now))
        val opened = expanded
        if (opened != null && opened.alpha > 0f && opened.width > 1 && opened.height > 1) {
            expandedRenderer?.setSize(opened.width.toFloat(), opened.height.toFloat(), now)
            if (expandedRenderer?.step(now) == true) opened.postInvalidateOnAnimation()
        }

        val playing = renderer.isPlaying(now)
        // Only on a change: this setter redraws the window even when the value stays the same.
        val clip = clipToOutline && !playing
        if (pill.clipToOutline != clip) pill.clipToOutline = clip
        if (moving) {
            pill.postInvalidateOnAnimation()
        } else if (config.liquidMovement > 0f && !tickScheduled && isScreenOn() && !isFadedOut()) {
            // Idle liquid motion runs at about 30 frames a second to spare the battery.
            tickScheduled = true
            card.postDelayed(tick, 33)
        }
        return true
    }

    private fun refreshWallpaper() {
        val current = wallpaper() ?: return
        if (current === appliedWallpaper) return
        renderer.setBackdrop(current.bitmap, current.screenWidth, current.screenHeight)
        expandedRenderer?.setBackdrop(current.bitmap, current.screenWidth, current.screenHeight)
        appliedWallpaper = current
        redraw()
    }

    private fun idName(view: View): String = names.getOrPut(view) {
        if (view.id == View.NO_ID) "" else runCatching { view.resources.getResourceEntryName(view.id) }.getOrDefault("")
    }

    private fun redraw() {
        card.invalidate()
        pill.invalidate()
        expanded?.invalidate()
    }

    /** Puts the glass in place, again if Samsung has put its own background back. */
    private fun cover() {
        if (pill.background !== glass) {
            background = pill.background
            pill.background = glass
        }
        val opened = expanded ?: return
        if (opened.background !== expandedGlass) {
            expandedBackground = opened.background
            opened.background = expandedGlass
        }
    }

    /** Samsung stacks several painted layers on the bar; any one of them would bury the glass. */
    private fun hideSamsungPaint() {
        if (pill !== card) mute(card)
        paint(card, card.width, card.height, 4)
        expanded?.let { if (it is ViewGroup && it.width > 1) paint(it, it.width, it.height, 3) }
    }

    private fun paint(parent: ViewGroup, width: Int, height: Int, depth: Int) {
        for (i in 0 until parent.childCount) {
            val view = parent.getChildAt(i)
            // The expanded player is handled on its own, with its own size.
            if (view === expanded) continue
            if (view !== pill) {
                val id = idName(view)
                val covering = view.width >= width * .9f && view.height >= height * .9f && view !is TextView
                if (id in LIGHT_IDS) {
                    if (view.alpha > 0f) {
                        hiddenImages.getOrPut(view) { view.alpha }
                        view.alpha = 0f
                    }
                } else if (id in PAINT_IDS || covering) {
                    mute(view)
                    if (view is ImageView && view.alpha > 0f && view !in hiddenContent) {
                        hiddenImages.getOrPut(view) { view.alpha }
                        view.alpha = 0f
                    }
                }
            }
            if (view is ViewGroup && depth > 1) paint(view, width, height, depth - 1)
        }
    }

    private fun mute(view: View) {
        val current = view.background ?: return
        if (current is MutedDrawable) return
        val stand = MutedDrawable(current)
        muted[view] = stand
        view.background = stand
    }

    /** Everything Samsung shows on the bar: the parts that step aside for a song change. */
    private fun contentViews(): List<View> {
        val own = (0 until card.childCount).map { card.getChildAt(it) }.filter { it !== pill && it !== expanded }
        val inside = (pill as? ViewGroup)?.takeIf { it !== card }?.let { group -> (0 until group.childCount).map { group.getChildAt(it) } }
        return own + inside.orEmpty()
    }

    private fun hideContent(hide: Boolean) {
        if (hide) {
            contentHidden = true
            for (child in contentViews()) {
                if (child !in hiddenContent) hiddenContent[child] = child.alpha
                child.animate().cancel()
                child.alpha = 0f
            }
        } else if (contentHidden) {
            contentHidden = false
            // The saved values stay until the fade back in ends, in case the next song starts first.
            for ((child, alpha) in hiddenContent.entries.map { it.key to it.value }) {
                child.animate().alpha(alpha).setDuration(180)
                    .withEndAction { if (!contentHidden) hiddenContent.remove(child) }
                    .start()
            }
        }
    }

    /**
     * @return false to skip drawing one frame while the card is re-laid out. Never twice in a
     * row: a cancelled frame holds back the whole System UI window.
     */
    private fun applyGeometry(now: Long): Boolean {
        val params = card.layoutParams ?: return true
        val content = contentSignature()
        if (!geometryActive) {
            samsungWidth = params.width
            samsungHeight = params.height
            geometryActive = true
            natural = null
        } else if (natural != null) {
            if (params.width != setWidth || params.height != setHeight) {
                // Samsung asked for a new size (for example expanding the card).
                // Only take the side Samsung changed; the other one still holds our own value.
                if (params.width != setWidth) samsungWidth = params.width
                if (params.height != setHeight) samsungHeight = params.height
                natural = null
                noteOverride(SIZE, now)
                if (geometryBlocked) return true
            } else if (content != signature && now - remeasuredAt >= 250) {
                // The content changed: give Samsung's own layout one pass to show what it needs.
                remeasuredAt = now
                params.width = samsungWidth
                params.height = samsungHeight
                card.layoutParams = params
                natural = null
                return skippedLastFrame
            }
        }
        if (natural == null) {
            // Samsung may still be animating: keep its newest size, which is the one to put back.
            if (params.width != setWidth) samsungWidth = params.width
            if (params.height != setHeight) samsungHeight = params.height
            // Wait until the size holds still, so Samsung's own animations are never fought.
            if (card.isLayoutRequested || params.width != seenWidth || params.height != seenHeight) {
                seenWidth = params.width
                seenHeight = params.height
                renderer.setSize(card.width.toFloat(), card.height.toFloat(), now)
                card.postInvalidateOnAnimation()
                return true
            }
            natural = measureNatural()
            signature = content
            setWidth = params.width
            setHeight = params.height
        }
        val size = natural ?: return true
        // Never smaller than the text and buttons need, unless the user's maximum forces it.
        val width = max(
            NowBarGeometry.targetWidth(config, size.expanded) * density,
            min(size.needWidth, config.maxWidth * density)
        )
        val height = max(
            NowBarGeometry.targetHeight(config, size.expanded) * density,
            min(size.needHeight, config.maxHeight * density)
        )
        renderer.setSize(width, height, now)
        return true
    }

    /** Samsung undid something we set. Too often in a row means we stop, instead of looping. */
    private fun noteOverride(kind: Int, now: Long) {
        if (now - overridesSince > 3000) {
            overridesSince = now
            overrides.fill(0)
        }
        if (++overrides[kind] > 6 && !geometryBlocked) {
            geometryBlocked = true
            gaveUp()
        }
    }

    private fun resizeCard(now: Long) {
        val size = natural ?: return
        val params = card.layoutParams ?: return
        val width = renderer.layoutWidth.roundToInt()
        val height = renderer.layoutHeight.roundToInt()
        if (params.width != width || params.height != height) {
            params.width = width
            params.height = height
            card.layoutParams = params
        }
        setWidth = width
        setHeight = height
        growParents(width, height, now)
        applyPadding(size.expanded, now)
        applyPosition(size)
        scaleContent(min(1f, min(width / size.needWidth, height / size.needHeight)))
    }

    /** A parent with a fixed size would cut off (and ignore touches on) a larger card. */
    private fun growParents(width: Int, height: Int, now: Long) {
        var parent = card.parent
        var level = 0
        while (parent is ViewGroup && level < 2) {
            val params = parent.layoutParams
            if (params != null) {
                var grown = growths[parent]
                if (grown != null && (params.width != grown.setWidth || params.height != grown.setHeight)) {
                    // Samsung gave the container a new size; that is now the one to put back.
                    if (params.width != grown.setWidth) grown.width = params.width
                    if (params.height != grown.setHeight) grown.height = params.height
                    grown.setWidth = params.width
                    grown.setHeight = params.height
                    noteOverride(PARENT, now)
                }
                val wider = params.width in 1 until width
                val taller = params.height in 1 until height
                if (wider || taller) {
                    if (grown == null) grown = Grown(params.width, params.height).also { growths[parent] = it }
                    if (grownParents.add(parent)) grown.users++
                    if (wider) params.width = width
                    if (taller) params.height = height
                    grown.setWidth = params.width
                    grown.setHeight = params.height
                    parent.layoutParams = params
                }
            }
            parent = parent.parent
            level++
        }
    }

    private fun applyPadding(expanded: Boolean, now: Long) {
        val current = paddingOf(padded)
        val last = setPadding
        if (last == null) {
            padding = current
        } else if (current != last) {
            // Take only the sides Samsung changed; the others still include our extra space.
            padding = Padding(
                if (current.left != last.left) current.left else padding.left,
                if (current.top != last.top) current.top else padding.top,
                if (current.right != last.right) current.right else padding.right,
                if (current.bottom != last.bottom) current.bottom else padding.bottom
            )
            noteOverride(PADDING, now)
        }
        val extra = (config.contentPadding * density).roundToInt()
        val spacing = if (expanded) (config.expandedSpacing * density / 2f).roundToInt() else 0
        val wanted = Padding(padding.left + extra, padding.top + extra + spacing, padding.right + extra, padding.bottom + extra + spacing)
        if (current != wanted) padded.setPadding(wanted.left, wanted.top, wanted.right, wanted.bottom)
        setPadding = wanted
    }

    private fun applyPosition(size: Natural) {
        if (card.translationX != setX) baseX = card.translationX
        if (card.translationY != setY) baseY = card.translationY
        // Keep the card centred where Samsung had it while its width changes.
        val parent = card.parent as? View
        val recentre = if (parent == null) 0f else size.centerOffset - (card.left + card.width / 2f - parent.width / 2f)
        val x = baseX + config.offsetX * density + if (abs(recentre) > .5f) recentre else 0f
        val y = baseY + config.offsetY * density
        if (card.translationX != x) card.translationX = x
        if (card.translationY != y) card.translationY = y
        setX = x
        setY = y
    }

    private fun scaleContent(factor: Float) {
        for (child in contentViews()) {
            val scale = factor.coerceIn(.3f, 1f)
            if (child.scaleX != scale) child.scaleX = scale
            if (child.scaleY != scale) child.scaleY = scale
        }
    }

    private fun releaseGeometry() {
        if (!geometryActive) return
        geometryActive = false
        natural = null
        card.layoutParams?.let {
            it.width = samsungWidth
            it.height = samsungHeight
            card.layoutParams = it
        }
        if (setPadding != null) {
            padded.setPadding(padding.left, padding.top, padding.right, padding.bottom)
            setPadding = null
        }
        if (!setX.isNaN()) card.translationX = baseX
        if (!setY.isNaN()) card.translationY = baseY
        setX = Float.NaN
        setY = Float.NaN
        scaleContent(1f)
        grownParents.forEach { view ->
            val grown = growths[view] ?: return@forEach
            if (--grown.users > 0) return@forEach
            growths.remove(view)
            view.layoutParams?.let {
                // Only undo our own value; if Samsung has changed it since, Samsung's stays.
                if (it.width == grown.setWidth) it.width = grown.width
                if (it.height == grown.setHeight) it.height = grown.height
                view.layoutParams = it
            }
        }
        grownParents.clear()
    }

    /**
     * How much room the visible text, icons and buttons need: the widest row and the tallest
     * column, ignoring the empty space Samsung's layout spreads between them.
     */
    private fun measureNatural(): Natural {
        val cardAt = IntArray(2).also { card.getLocationInWindow(it) }
        val at = IntArray(2)
        val boxes = mutableListOf<RectF>()
        for (view in descendants(card)) {
            if (view is ViewGroup || !view.isShown || view.width == 0 || view.height == 0) continue
            // The hidden expanded player is far bigger than the bar and must not count.
            if (generateSequence(view) { it.parent as? View }.takeWhile { it !== card }
                    .any { it === expanded || (hiddenContent[it] ?: it.alpha) == 0f }) continue
            if (view.width >= card.width * .9f && view.height >= card.height * .9f) continue
            view.getLocationInWindow(at)
            val x = (at[0] - cardAt[0]).toFloat()
            val y = (at[1] - cardAt[1]).toFloat()
            boxes += RectF(x, y, x + intrinsicWidth(view), y + view.height)
        }
        var row = 0f
        var column = 0f
        for (box in boxes) {
            var wide = 0f
            var tall = 0f
            for (other in boxes) {
                if (box.centerY() >= other.top && box.centerY() < other.bottom) wide += other.width()
                if (box.centerX() >= other.left && box.centerX() < other.right) tall += other.height()
            }
            row = max(row, wide)
            column = max(column, tall)
        }
        val own = if (setPadding != null) padding else paddingOf(padded)
        val extra = (12f + 2f * config.contentPadding) * density
        val needWidth = if (boxes.isEmpty()) 1f else row + own.left + own.right + extra
        val needHeight = if (boxes.isEmpty()) 1f else column + own.top + own.bottom + extra
        val parent = card.parent as? View
        val centerOffset = if (parent == null) 0f else card.left + card.width / 2f - parent.width / 2f
        return Natural(centerOffset, card.height > 110f * density, max(1f, needWidth), max(1f, needHeight))
    }

    /** Stretched text and progress bars can be narrower than they are laid out now. */
    private fun intrinsicWidth(view: View): Float = when (view) {
        is Button -> view.width.toFloat()
        is TextView -> min(
            view.width.toFloat(),
            view.paint.measureText(view.text?.toString().orEmpty()) + view.compoundPaddingLeft + view.compoundPaddingRight
        )
        is ProgressBar -> min(view.width.toFloat(), 96f * density)
        else -> view.width.toFloat()
    }

    private fun paddingOf(view: View) = Padding(view.paddingLeft, view.paddingTop, view.paddingRight, view.paddingBottom)

    private fun contentSignature(): Int =
        descendants(card).fold(1) { hash, view -> 31 * hash + view.visibility + 17 * System.identityHashCode(view) }

    /** System UI often hides things by fading them out, which still counts as "shown". */
    private fun isFadedOut() = generateSequence<View>(pill) { it.parent as? View }.any { it.alpha == 0f }

    private fun isScreenOn() =
        card.context.getSystemService(PowerManager::class.java)?.isInteractive == true

    private fun descendants(root: ViewGroup, depth: Int = 8): Sequence<View> = sequence {
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i)
            yield(child)
            if (child is ViewGroup && depth > 1) yieldAll(descendants(child, depth - 1))
        }
    }

    private inner class GlassDrawable(private val host: View, private val renderer: LiquidGlassRenderer) : Drawable() {
        private val location = IntArray(2)
        private val fallback = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(150, 40, 52, 76) }

        override fun draw(canvas: Canvas) {
            val area = bounds
            if (area.width() < 2 || area.height() < 2) return
            val radius = NowBarGeometry.corner(config.cornerRadius * density, area.width().toFloat(), area.height().toFloat())
            if (!canvas.isHardwareAccelerated) {
                // Screenshots of the view drawn in software cannot run shaders.
                canvas.drawRoundRect(area.left.toFloat(), area.top.toFloat(), area.right.toFloat(), area.bottom.toFloat(), radius, radius, fallback)
                return
            }
            guard {
                if (!renderer.isSized) renderer.setSize(area.width().toFloat(), area.height().toFloat(), SystemClock.uptimeMillis())
                host.getLocationOnScreen(location)
                renderer.draw(
                    canvas, area.exactCenterX(), area.exactCenterY(),
                    location[0].toFloat(), location[1].toFloat(), SystemClock.uptimeMillis()
                )
            }
        }

        override fun getOutline(outline: Outline) {
            val radius = NowBarGeometry.corner(config.cornerRadius * density, bounds.width().toFloat(), bounds.height().toFloat())
            outline.setRoundRect(bounds, radius)
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}
