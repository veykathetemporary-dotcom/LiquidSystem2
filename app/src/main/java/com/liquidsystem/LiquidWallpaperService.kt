package com.liquidsystem

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.SurfaceHolder

private const val WALLPAPER_SHADER = """
    uniform float2 resolution;
    uniform float time;

    float blob(float2 p, float2 center, float radius, float softness) {
        float d = length(p - center);
        return 1.0 - smoothstep(radius - softness, radius + softness, d);
    }

    half4 palette(float2 p) {
        float2 uv = p / resolution;
        half3 base = mix(half3(0.018, 0.025, 0.055), half3(0.035, 0.065, 0.13), uv.y);
        float t = time;
        float b1 = blob(p, resolution * float2(0.20 + 0.10 * sin(t * 0.19), 0.30 + 0.09 * cos(t * 0.16)), resolution.x * 0.42, resolution.x * 0.20);
        float b2 = blob(p, resolution * float2(0.82 + 0.09 * cos(t * 0.14), 0.58 + 0.12 * sin(t * 0.17)), resolution.x * 0.48, resolution.x * 0.22);
        float b3 = blob(p, resolution * float2(0.47 + 0.12 * sin(t * 0.11 + 2.0), 0.86 + 0.06 * cos(t * 0.21)), resolution.x * 0.34, resolution.x * 0.18);
        base += half3(0.025, 0.16, 0.42) * b1 * 0.78;
        base += half3(0.20, 0.09, 0.43) * b2 * 0.62;
        base += half3(0.05, 0.22, 0.42) * b3 * 0.48;
        return half4(base, 1.0);
    }

    half4 main(float2 fragCoord) {
        float2 p = fragCoord;
        float t = time;
        float2 uv = p / resolution;
        float waveA = sin(uv.y * 13.0 + t * 0.42 + sin(uv.x * 5.0 - t * 0.18));
        float waveB = cos(uv.x * 10.0 - t * 0.31 + sin(uv.y * 7.0 + t * 0.16));
        float waveC = sin((uv.x + uv.y) * 17.0 - t * 0.24);
        float viscosity = 1.0 + 0.28 * sin(t * 0.23);
        float2 bend = float2(waveA * 13.0 + waveC * 5.0, waveB * 11.0 - waveC * 4.0) * viscosity;

        // Sample the procedural scene at a displaced coordinate to create moving glass refraction.
        half4 refracted = palette(clamp(p + bend, float2(0.0), resolution));
        float2 normal = normalize(float2(waveB - waveC, waveA + waveC));
        float rim = pow(abs(sin((waveA + waveB) * 1.55 + t * 0.34)), 9.0);
        float caustic = smoothstep(0.62, 1.0, waveA * 0.5 + waveB * 0.5 + 0.5);
        half3 light = half3(0.30, 0.66, 1.0) * rim * 0.20
                    + half3(0.48, 0.32, 0.92) * caustic * 0.09;
        float edgeShade = 1.0 - 0.18 * smoothstep(0.35, 0.85, length((uv - 0.5) * float2(0.8, 1.0)));
        return half4((refracted.rgb + light) * edgeShade, 1.0);
    }
"""

class LiquidWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = LiquidEngine()

    private inner class LiquidEngine : Engine(), Choreographer.FrameCallback {
        private val handler = Handler(Looper.getMainLooper())
        private var shader: RuntimeShader? = null
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var visible = false
        private var startNanos = 0L
        private var framePosted = false

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            if (Build.VERSION.SDK_INT >= 33) {
                if (shader == null) shader = RuntimeShader(WALLPAPER_SHADER)
                shader?.setFloatUniform("resolution", width.toFloat(), height.toFloat())
                paint.shader = shader
            }
            drawFrame()
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            if (visible) {
                if (startNanos == 0L) startNanos = System.nanoTime()
                scheduleFrame()
            } else {
                stopFrames()
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            stopFrames()
            super.onSurfaceDestroyed(holder)
        }

        override fun doFrame(frameTimeNanos: Long) {
            framePosted = false
            if (!visible) return
            drawFrame()
            scheduleFrame()
        }

        private fun scheduleFrame() {
            if (!visible || framePosted) return
            framePosted = true
            Choreographer.getInstance().postFrameCallback(this)
        }

        private fun stopFrames() {
            if (framePosted) Choreographer.getInstance().removeFrameCallback(this)
            framePosted = false
        }

        private fun drawFrame() {
            val holder = surfaceHolder
            val canvas: Canvas = try {
                holder.lockCanvas() ?: return
            } catch (_: Exception) {
                return
            }
            try {
                if (Build.VERSION.SDK_INT >= 33) {
                    val current = shader ?: RuntimeShader(WALLPAPER_SHADER).also {
                        shader = it
                        it.setFloatUniform("resolution", canvas.width.toFloat(), canvas.height.toFloat())
                        paint.shader = it
                    }
                    current.setFloatUniform("time", (System.nanoTime() - startNanos).toFloat() / 1_000_000_000f)
                    canvas.drawPaint(paint)
                } else {
                    canvas.drawColor(android.graphics.Color.rgb(8, 10, 22))
                }
            } catch (_: Exception) {
                canvas.drawColor(android.graphics.Color.rgb(8, 10, 22))
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
        }
    }
}
