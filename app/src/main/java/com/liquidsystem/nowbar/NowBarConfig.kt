package com.liquidsystem.nowbar

import java.util.Base64

/**
 * Everything the Now Bar page can change. The same object drives the in-app preview and the
 * System UI hook. Lengths are in dp.
 */
data class NowBarConfig(
    val enabled: Boolean = false,
    // Material
    val refraction: Float = .8f,
    val thickness: Float = 18f,
    val gloss: Float = .7f,
    val liquidMovement: Float = .5f,
    val dropletIntensity: Float = 1f,
    val elasticity: Float = .6f,
    val animationIntensity: Float = .7f,
    // Motion
    val style: String = "Fluid",
    val durationMs: Float = 550f,
    val dropletEntrance: Boolean = true,
    val trackTransition: Boolean = true,
    val fluidResize: Boolean = true,
    // Size and position. Ignored until customGeometry is on, so Samsung's layout stays by default.
    val customGeometry: Boolean = false,
    val minWidth: Float = 200f,
    val maxWidth: Float = 400f,
    val minHeight: Float = 56f,
    val maxHeight: Float = 240f,
    val collapsedWidth: Float = 320f,
    val collapsedHeight: Float = 68f,
    val expandedWidth: Float = 360f,
    val expandedHeight: Float = 180f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val cornerRadius: Float = 34f,
    val contentPadding: Float = 0f,
    val maxStretch: Float = 14f,
    val expandedSpacing: Float = 8f
) {
    /** Forces every value into its slider range and keeps minimum <= maximum. */
    fun sanitized(): NowBarConfig {
        val minW = minWidth.within(Limits.minWidth)
        val maxW = maxWidth.within(Limits.maxWidth).coerceAtLeast(minW)
        val minH = minHeight.within(Limits.minHeight)
        val maxH = maxHeight.within(Limits.maxHeight).coerceAtLeast(minH)
        return copy(
            refraction = refraction.within(Limits.refraction),
            thickness = thickness.within(Limits.thickness),
            gloss = gloss.within(Limits.unit),
            liquidMovement = liquidMovement.within(Limits.unit),
            dropletIntensity = dropletIntensity.within(Limits.droplet),
            elasticity = elasticity.within(Limits.unit),
            animationIntensity = animationIntensity.within(Limits.animation),
            style = if (style in STYLES) style else "Fluid",
            durationMs = durationMs.within(Limits.duration),
            minWidth = minW,
            maxWidth = maxW,
            minHeight = minH,
            maxHeight = maxH,
            // Kept as chosen: the min/max limits are applied where the size is used.
            collapsedWidth = collapsedWidth.within(Limits.width),
            collapsedHeight = collapsedHeight.within(Limits.height),
            expandedWidth = expandedWidth.within(Limits.width),
            expandedHeight = expandedHeight.within(Limits.height),
            offsetX = offsetX.within(Limits.offsetX),
            offsetY = offsetY.within(Limits.offsetY),
            cornerRadius = cornerRadius.within(Limits.corner),
            contentPadding = contentPadding.within(Limits.padding),
            maxStretch = maxStretch.within(Limits.stretch),
            expandedSpacing = expandedSpacing.within(Limits.spacing)
        )
    }

    fun withGeometryReset(): NowBarConfig {
        val d = NowBarConfig()
        return copy(
            minWidth = d.minWidth, maxWidth = d.maxWidth, minHeight = d.minHeight, maxHeight = d.maxHeight,
            collapsedWidth = d.collapsedWidth, collapsedHeight = d.collapsedHeight,
            expandedWidth = d.expandedWidth, expandedHeight = d.expandedHeight,
            offsetX = d.offsetX, offsetY = d.offsetY, cornerRadius = d.cornerRadius,
            contentPadding = d.contentPadding, maxStretch = d.maxStretch, expandedSpacing = d.expandedSpacing
        )
    }

    /** Presets change the material and motion feel only; size and on/off choices are kept. */
    fun withPreset(name: String): NowBarConfig = when (name) {
        "Balanced" -> NowBarConfig().let {
            material(it.refraction, it.thickness, it.gloss, it.liquidMovement, it.dropletIntensity, it.elasticity, it.animationIntensity)
        }
        "Crystal" -> material(1.2f, 14f, .95f, .3f, .9f, .45f, .7f)
        "Deep water" -> material(1f, 30f, .6f, .85f, 1.2f, .8f, .85f)
        "Calm" -> material(.45f, 12f, .45f, .12f, .6f, .25f, .4f)
        else -> this
    }

    private fun material(r: Float, t: Float, g: Float, m: Float, d: Float, e: Float, a: Float) = copy(
        refraction = r, thickness = t, gloss = g, liquidMovement = m,
        dropletIntensity = d, elasticity = e, animationIntensity = a
    )

    /** Base64 of `key=value` lines: safe to pass through a shell command without quoting. */
    fun encode(): String {
        val text = listOf(
            "enabled" to enabled, "refraction" to refraction, "thickness" to thickness, "gloss" to gloss,
            "liquidMovement" to liquidMovement, "dropletIntensity" to dropletIntensity, "elasticity" to elasticity,
            "animationIntensity" to animationIntensity, "style" to style, "durationMs" to durationMs,
            "dropletEntrance" to dropletEntrance, "trackTransition" to trackTransition, "fluidResize" to fluidResize,
            "customGeometry" to customGeometry, "minWidth" to minWidth, "maxWidth" to maxWidth,
            "minHeight" to minHeight, "maxHeight" to maxHeight, "collapsedWidth" to collapsedWidth,
            "collapsedHeight" to collapsedHeight, "expandedWidth" to expandedWidth, "expandedHeight" to expandedHeight,
            "offsetX" to offsetX, "offsetY" to offsetY, "cornerRadius" to cornerRadius,
            "contentPadding" to contentPadding, "maxStretch" to maxStretch, "expandedSpacing" to expandedSpacing
        ).joinToString("\n") { "${it.first}=${it.second}" }
        return Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8))
    }

    companion object {
        val STYLES = listOf("Fluid", "Spring", "Smooth")
        val PRESETS = listOf("Balanced", "Crystal", "Deep water", "Calm")

        /** Never throws: missing or damaged values fall back to the defaults. */
        fun decode(encoded: String?): NowBarConfig {
            val d = NowBarConfig()
            if (encoded.isNullOrBlank()) return d
            val map = runCatching {
                String(Base64.getDecoder().decode(encoded.trim()), Charsets.UTF_8)
                    .lineSequence()
                    .filter { '=' in it }
                    .associate { it.substringBefore('=') to it.substringAfter('=') }
            }.getOrNull() ?: return d
            fun f(key: String, fallback: Float) = map[key]?.toFloatOrNull()?.takeIf { it.isFinite() } ?: fallback
            fun b(key: String, fallback: Boolean) = map[key]?.toBooleanStrictOrNull() ?: fallback
            return NowBarConfig(
                enabled = b("enabled", d.enabled),
                refraction = f("refraction", d.refraction),
                thickness = f("thickness", d.thickness),
                gloss = f("gloss", d.gloss),
                liquidMovement = f("liquidMovement", d.liquidMovement),
                dropletIntensity = f("dropletIntensity", d.dropletIntensity),
                elasticity = f("elasticity", d.elasticity),
                animationIntensity = f("animationIntensity", d.animationIntensity),
                style = map["style"] ?: d.style,
                durationMs = f("durationMs", d.durationMs),
                dropletEntrance = b("dropletEntrance", d.dropletEntrance),
                trackTransition = b("trackTransition", d.trackTransition),
                fluidResize = b("fluidResize", d.fluidResize),
                customGeometry = b("customGeometry", d.customGeometry),
                minWidth = f("minWidth", d.minWidth),
                maxWidth = f("maxWidth", d.maxWidth),
                minHeight = f("minHeight", d.minHeight),
                maxHeight = f("maxHeight", d.maxHeight),
                collapsedWidth = f("collapsedWidth", d.collapsedWidth),
                collapsedHeight = f("collapsedHeight", d.collapsedHeight),
                expandedWidth = f("expandedWidth", d.expandedWidth),
                expandedHeight = f("expandedHeight", d.expandedHeight),
                offsetX = f("offsetX", d.offsetX),
                offsetY = f("offsetY", d.offsetY),
                cornerRadius = f("cornerRadius", d.cornerRadius),
                contentPadding = f("contentPadding", d.contentPadding),
                maxStretch = f("maxStretch", d.maxStretch),
                expandedSpacing = f("expandedSpacing", d.expandedSpacing)
            ).sanitized()
        }
    }
}

/** Slider ranges, shared by the settings page and by [NowBarConfig.sanitized]. */
object Limits {
    val unit = 0f..1f
    val refraction = 0f..1.5f
    val thickness = 4f..40f
    val droplet = 0f..1.5f
    val animation = 0f..1f
    val duration = 150f..1000f
    val width = 160f..440f
    val height = 48f..320f
    val minWidth = 160f..320f
    val maxWidth = 240f..440f
    val minHeight = 48f..96f
    val maxHeight = 96f..320f
    val offsetX = -80f..80f
    val offsetY = -160f..80f
    val corner = 0f..80f
    val padding = 0f..24f
    val stretch = 0f..32f
    val spacing = 0f..32f
}

private fun Float.within(range: ClosedFloatingPointRange<Float>) =
    if (isFinite()) coerceIn(range.start, range.endInclusive) else range.start
