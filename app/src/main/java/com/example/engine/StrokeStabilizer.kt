package com.example.engine

import android.graphics.PointF
import kotlin.math.hypot

/**
 * Weighted stream-line stabilizer shared by every brush, eraser, smudge, blur,
 * and freehand lasso/fill tool.
 */
object StrokeStabilizer {

    /**
     * Returns the blend weight (0.10..1.0) applied per pointer move sample.
     * Level 0 passes raw input through untouched; level 10 applies maximum smoothing.
     */
    fun smoothingWeight(level: Int): Float {
        val clamped = level.coerceIn(0, 10)
        if (clamped == 0) return 1f
        return (1f - clamped * 0.082f).coerceIn(0.10f, 0.92f)
    }

    /**
     * Computes the stabilized point toward [raw] given the [previous] smoothed position.
     */
    fun smooth(previous: PointF?, raw: PointF, level: Int): PointF {
        if (previous == null) return PointF(raw.x, raw.y)
        val weight = smoothingWeight(level)
        if (weight >= 0.999f) return PointF(raw.x, raw.y)
        return PointF(
            previous.x + (raw.x - previous.x) * weight,
            previous.y + (raw.y - previous.y) * weight
        )
    }

    /**
     * Gentle catch-up point appended on release when stabilization is enabled,
     * so curves finish near the lifted pointer without leaving a short trailing gap.
     */
    fun catchUpPoint(lastSmoothed: PointF, releasePoint: PointF, level: Int): PointF? {
        if (level.coerceIn(0, 10) == 0) return null
        val dx = releasePoint.x - lastSmoothed.x
        val dy = releasePoint.y - lastSmoothed.y
        val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (dist < 1.5f) return null
        return PointF(
            lastSmoothed.x + dx * 0.55f,
            lastSmoothed.y + dy * 0.55f
        )
    }

    /** Short Spanish descriptor shown beside the stabilizer level. */
    fun describeLevel(level: Int): String = when (level.coerceIn(0, 10)) {
        0 -> "Apagado"
        in 1..3 -> "Ligero"
        in 4..6 -> "Medio"
        in 7..8 -> "Fuerte"
        else -> "Máximo"
    }
}
