package com.liquidsystem

import android.content.Context
import kotlin.math.max
import kotlin.math.min

/** Clamps [value] into [low, high]; never throws even if low > high. */
internal fun clampTo(value: Float, low: Float, high: Float): Float = max(low, min(value, high))

/**
 * Now Bar material, motion and geometry settings.
 * Geometry is in dp. Material values use the ranges shown in the Now bar studio.
 */
internal data class NowBarSettings(
    // Material
    val refraction: Float = 1f,          // 0..1.8
    val thickness: Float = .6f,          // 0..1 fluid thickness (edge depth)
    val gloss: Float = .7f,              // 0..1 surface reflection / highlight strength
    val movement: Float = .6f,           // 0..1 liquid movement speed
    val dropletIntensity: Float = .7f,   // 0..1 droplet brightness
    val elasticity: Float = .5f,         // 0..1 spring bounce
    val animationIntensity: Float = 1f,  // 0..1.5 overall motion amplitude / speed
    val dropletEnabled: Boolean = true,
    val trackTransitionEnabled: Boolean = true,
    val expandCollapseEnabled: Boolean = true,
    // Geometry (dp)
    val minWidth: Float = 160f,
    val maxWidth: Float = 420f,
    val minHeight: Float = 40f,
    val maxHeight: Float = 64f,
    val collapsedWidth: Float = 200f,
    val collapsedHeight: Float = 44f,
    val expandedWidth: Float = 400f,
    val expandedHeight: Float = 96f,
    val offsetX: Float = 0f,             // -120..120 horizontal position
    val offsetY: Float = 0f,             // -80..80 vertical position
    val cornerRadius: Float = 22f,       // 0..80, effectively capped at half the bar height
    val contentPadding: Float = 14f,     // 4..32
    val maxStretch: Float = 14f,         // 0..48 maximum animation stretch
    val expandedSpacing: Float = 10f,    // 0..40 spacing inside the expanded state
)

/** Forces every value into its legal range, keeping min <= max everywhere. */
internal fun NowBarSettings.normalized(): NowBarSettings {
    val minW = minWidth.coerceIn(120f, 400f)
    val maxW = maxWidth.coerceIn(minW, 720f)
    val minH = minHeight.coerceIn(32f, 80f)
    val maxH = maxHeight.coerceIn(minH, 160f)
    return copy(
        refraction = refraction.coerceIn(0f, 1.8f),
        thickness = thickness.coerceIn(0f, 1f),
        gloss = gloss.coerceIn(0f, 1f),
        movement = movement.coerceIn(0f, 1f),
        dropletIntensity = dropletIntensity.coerceIn(0f, 1f),
        elasticity = elasticity.coerceIn(0f, 1f),
        animationIntensity = animationIntensity.coerceIn(0f, 1.5f),
        minWidth = minW,
        maxWidth = maxW,
        minHeight = minH,
        maxHeight = maxH,
        collapsedWidth = clampTo(collapsedWidth, minW, maxW),
        collapsedHeight = clampTo(collapsedHeight, minH, maxH),
        expandedWidth = clampTo(expandedWidth, minW, maxW),
        expandedHeight = clampTo(expandedHeight, minH, maxH),
        offsetX = offsetX.coerceIn(-120f, 120f),
        offsetY = offsetY.coerceIn(-80f, 80f),
        cornerRadius = cornerRadius.coerceIn(0f, 80f),
        contentPadding = contentPadding.coerceIn(4f, 32f),
        maxStretch = maxStretch.coerceIn(0f, 48f),
        expandedSpacing = expandedSpacing.coerceIn(0f, 40f),
    )
}

internal val NowBarPresetNames = listOf("Balanced", "Crystal", "Molten", "Minimal")

/** Replaces material and motion values with a preset; geometry and position are kept. */
internal fun NowBarSettings.applyPreset(name: String): NowBarSettings = when (name) {
    "Crystal" -> copy(
        refraction = 1.4f, thickness = .85f, gloss = .95f, movement = .4f,
        dropletIntensity = .6f, elasticity = .35f, animationIntensity = 1f,
        dropletEnabled = true, trackTransitionEnabled = true, expandCollapseEnabled = true,
        maxStretch = 10f,
    )
    "Molten" -> copy(
        refraction = 1.7f, thickness = .4f, gloss = .6f, movement = .9f,
        dropletIntensity = 1f, elasticity = .9f, animationIntensity = 1.3f,
        dropletEnabled = true, trackTransitionEnabled = true, expandCollapseEnabled = true,
        maxStretch = 24f,
    )
    "Minimal" -> copy(
        refraction = .3f, thickness = .2f, gloss = .3f, movement = .15f,
        dropletIntensity = 0f, elasticity = .1f, animationIntensity = .4f,
        dropletEnabled = false, trackTransitionEnabled = false, expandCollapseEnabled = true,
        maxStretch = 4f,
    )
    else -> copy(
        refraction = 1f, thickness = .6f, gloss = .7f, movement = .6f,
        dropletIntensity = .7f, elasticity = .5f, animationIntensity = 1f,
        dropletEnabled = true, trackTransitionEnabled = true, expandCollapseEnabled = true,
        maxStretch = 14f,
    )
}.normalized()

private const val NOW_BAR_PREFS = "liquid_nowbar"

internal fun loadNowBarSettings(c: Context): NowBarSettings {
    val p = c.getSharedPreferences(NOW_BAR_PREFS, Context.MODE_PRIVATE)
    val d = NowBarSettings()
    return NowBarSettings(
        refraction = p.getFloat("refraction", d.refraction),
        thickness = p.getFloat("thickness", d.thickness),
        gloss = p.getFloat("gloss", d.gloss),
        movement = p.getFloat("movement", d.movement),
        dropletIntensity = p.getFloat("dropletIntensity", d.dropletIntensity),
        elasticity = p.getFloat("elasticity", d.elasticity),
        animationIntensity = p.getFloat("animationIntensity", d.animationIntensity),
        dropletEnabled = p.getBoolean("dropletEnabled", d.dropletEnabled),
        trackTransitionEnabled = p.getBoolean("trackTransitionEnabled", d.trackTransitionEnabled),
        expandCollapseEnabled = p.getBoolean("expandCollapseEnabled", d.expandCollapseEnabled),
        minWidth = p.getFloat("minWidth", d.minWidth),
        maxWidth = p.getFloat("maxWidth", d.maxWidth),
        minHeight = p.getFloat("minHeight", d.minHeight),
        maxHeight = p.getFloat("maxHeight", d.maxHeight),
        collapsedWidth = p.getFloat("collapsedWidth", d.collapsedWidth),
        collapsedHeight = p.getFloat("collapsedHeight", d.collapsedHeight),
        expandedWidth = p.getFloat("expandedWidth", d.expandedWidth),
        expandedHeight = p.getFloat("expandedHeight", d.expandedHeight),
        offsetX = p.getFloat("offsetX", d.offsetX),
        offsetY = p.getFloat("offsetY", d.offsetY),
        cornerRadius = p.getFloat("cornerRadius", d.cornerRadius),
        contentPadding = p.getFloat("contentPadding", d.contentPadding),
        maxStretch = p.getFloat("maxStretch", d.maxStretch),
        expandedSpacing = p.getFloat("expandedSpacing", d.expandedSpacing),
    ).normalized()
}

internal fun saveNowBarSettings(c: Context, s: NowBarSettings) {
    val n = s.normalized()
    c.getSharedPreferences(NOW_BAR_PREFS, Context.MODE_PRIVATE).edit()
        .putFloat("refraction", n.refraction)
        .putFloat("thickness", n.thickness)
        .putFloat("gloss", n.gloss)
        .putFloat("movement", n.movement)
        .putFloat("dropletIntensity", n.dropletIntensity)
        .putFloat("elasticity", n.elasticity)
        .putFloat("animationIntensity", n.animationIntensity)
        .putBoolean("dropletEnabled", n.dropletEnabled)
        .putBoolean("trackTransitionEnabled", n.trackTransitionEnabled)
        .putBoolean("expandCollapseEnabled", n.expandCollapseEnabled)
        .putFloat("minWidth", n.minWidth)
        .putFloat("maxWidth", n.maxWidth)
        .putFloat("minHeight", n.minHeight)
        .putFloat("maxHeight", n.maxHeight)
        .putFloat("collapsedWidth", n.collapsedWidth)
        .putFloat("collapsedHeight", n.collapsedHeight)
        .putFloat("expandedWidth", n.expandedWidth)
        .putFloat("expandedHeight", n.expandedHeight)
        .putFloat("offsetX", n.offsetX)
        .putFloat("offsetY", n.offsetY)
        .putFloat("cornerRadius", n.cornerRadius)
        .putFloat("contentPadding", n.contentPadding)
        .putFloat("maxStretch", n.maxStretch)
        .putFloat("expandedSpacing", n.expandedSpacing)
        .apply()
}
