package com.liquidsystem.nowbar

/**
 * The liquid glass. The bar, droplet and flying piece are one distance field, so they merge and
 * neck like liquid. Its edge is treated as a curved bevel that bends the wallpaper behind it.
 *
 * `thickness` sets how wide and deep the curved edge is; `refraction` sets how hard it bends light.
 */
internal const val NOW_BAR_AGSL = """
uniform shader backdrop;
uniform shader frost;       // the same picture, pre-softened
uniform float frostScale;   // frost pixels per backdrop pixel
uniform shader shapeA;
uniform shader shapeB;

uniform float4 pill;        // centre x, centre y, half width, half height
uniform float corner;
uniform float4 drop;        // centre x, centre y, radius x, radius y
uniform float3 chunk;       // centre x, centre y, radius
uniform float3 tail;        // smaller blob behind the flying piece
uniform float merge;
uniform float4 ripple;      // centre x, centre y, strength in px, age in seconds
uniform float dp;
uniform float thickness;
uniform float refraction;
uniform float gloss;
uniform float movement;
uniform float time;
uniform float shimmer;      // 0..1 while sweeping, negative when off
uniform float2 bgOrigin;
uniform float bgScale;
uniform float2 bgOffset;
uniform float opacity;      // 1 when the wallpaper can be sampled
uniform float3 tint;
uniform float4 mark;        // centre x, centre y, half width, half height
uniform float2 shapeSize;
uniform float sdfRange;
uniform float morph;
uniform float2 scaleA;      // liquid stretch of each shape while one turns into the other
uniform float2 scaleB;
uniform float goo;          // swells the outline mid-morph so parts stay connected
uniform float markAlpha;
uniform float3 markColor;

float smin(float a, float b, float k) {
    float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);
    return mix(b, a, h) - k * h * (1.0 - h);
}

float roundBox(float2 p, float2 ext, float r) {
    float2 q = abs(p) - ext + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float scene(float2 p) {
    float d = roundBox(p - pill.xy, pill.zw, corner);
    d += movement * 0.7 * dp * sin(p.x / dp * 0.055 + time * 1.7) * sin(p.y / dp * 0.09 - time * 1.2);
    if (ripple.z > 0.0) {
        float r = length(p - ripple.xy) / dp;
        d += ripple.z * exp(-r / 110.0) * sin(r * 0.16 - ripple.w * 16.0) * exp(-ripple.w * 3.0);
    }
    if (drop.z > 0.0) {
        float2 q = (p - drop.xy) / drop.zw;
        d = smin(d, (length(q) - 1.0) * min(drop.z, drop.w), merge);
    }
    if (chunk.z > 0.0) {
        float piece = length(p - chunk.xy) - chunk.z;
        if (tail.z > 0.0) {
            piece = smin(piece, length(p - tail.xy) - tail.z, merge * 0.8);
        }
        d = smin(d, piece, merge);
    }
    return d;
}

float3 wall(float2 p) {
    return float3(backdrop.eval((p + bgOrigin) * bgScale + bgOffset).rgb);
}

float3 haze(float2 p) {
    return float3(frost.eval(((p + bgOrigin) * bgScale + bgOffset) * frostScale).rgb);
}

half4 main(float2 p) {
    float d = scene(p);
    float coverage = 1.0 - smoothstep(-0.8, 0.8, d);
    float shadowDistance = scene(p - float2(0.0, 7.0 * dp));
    float shadow = 0.30 * (1.0 - smoothstep(-6.0 * dp, 16.0 * dp, shadowDistance)) * (1.0 - coverage);
    float4 result = float4(0.0, 0.0, 0.0, shadow);

    if (coverage > 0.0) {
        float2 e = float2(1.5, 0.0);
        float2 grad = float2(scene(p + e.xy) - scene(p - e.xy), scene(p + e.yx) - scene(p - e.yx));
        grad = grad / max(length(grad), 0.0001);

        float u = 1.0 - clamp(-d / max(thickness, 1.0), 0.0, 1.0);
        float height = sqrt(max(1.0 - u * u, 0.0));
        float slope = u / max(height, 0.35);
        float3 n = normalize(float3(grad * slope, 1.0));

        float2 bend = -grad * slope * thickness * 0.6 * refraction;
        bend += refraction * movement * 2.5 * dp *
            float2(sin(p.y / dp * 0.07 + time), cos(p.x / dp * 0.05 - time * 0.8));

        float3 color = float3(wall(p + bend * 1.12).r, wall(p + bend).g, wall(p + bend * 0.88).b);
        float s = 3.5 * dp;
        float3 soft = (haze(p + bend + float2(s, s)) + haze(p + bend + float2(-s, s)) +
                       haze(p + bend + float2(s, -s)) + haze(p + bend + float2(-s, -s))) * 0.25;
        // Softer and deeper in the flat middle so text stays readable, clear at the curved edge.
        color = mix(color, soft, 0.75 - 0.55 * u);
        color = mix(color, tint, 0.12);
        color = mix(color, float3(0.03, 0.05, 0.09), 0.20 * (1.0 - u));
        color *= 0.86 + 0.18 * u;

        float3 light = normalize(float3(-0.45 + 0.25 * movement * sin(time * 0.7), -0.75, 0.55));
        float3 reflected = reflect(-light, n);
        float spec = pow(max(reflected.z, 0.0), mix(10.0, 70.0, gloss)) * (0.2 + 0.8 * gloss) * smoothstep(0.02, 0.3, u);
        float backGlow = pow(max(dot(n, normalize(float3(0.4, 0.8, 0.45))), 0.0), 16.0) * 0.45 * gloss;
        float fresnel = pow(1.0 - n.z, 2.0);
        float rim = 1.0 - smoothstep(0.0, 1.6 * dp, -d);
        float wave = sin(p.x / dp * 0.028 + time * 0.9 + n.x * 3.0) * sin(p.y / dp * 0.05 - time * 0.6);
        float caustic = pow(max(wave, 0.0), 4.0) * 0.10 * movement;
        float sheen = 0.07 * (1.0 - smoothstep(-pill.w, pill.w * 0.2, p.y - pill.y));

        float3 lights = float3(spec + fresnel * 0.22 + caustic + sheen);
        lights += backGlow * mix(tint, float3(1.0), 0.6);
        lights += rim * (0.14 + 0.34 * abs(grad.y));
        if (shimmer >= 0.0) {
            float x = (p.x - (pill.x - pill.z * 1.4 + shimmer * pill.z * 2.8) + (p.y - pill.y) * 0.6) / (22.0 * dp);
            lights += 0.24 * gloss * exp(-x * x);
        }

        float alpha = clamp(opacity + max(lights.r, max(lights.g, lights.b)), 0.0, 1.0);
        float3 glass = min(color * opacity + lights, float3(alpha));
        result = float4(glass, alpha) * coverage + result * (1.0 - coverage);
    }

    if (markAlpha > 0.0 && mark.z > 0.0) {
        if (abs(p.x - mark.x) < mark.z * 1.8 && abs(p.y - mark.y) < mark.w * 1.8) {
            float2 local = (p - mark.xy) / (mark.zw * 2.0);
            float2 uvA = clamp(local / scaleA + 0.5, 0.0, 1.0);
            float2 uvB = clamp(local / scaleB + 0.5, 0.0, 1.0);
            float value = mix(float(shapeA.eval(uvA * shapeSize).r), float(shapeB.eval(uvB * shapeSize).r), morph);
            value -= goo;
            float dist = (value - 0.5) * 2.0 * sdfRange * (mark.z * 2.0 / shapeSize.x);
            float body = (1.0 - smoothstep(-0.7, 0.7, dist)) * markAlpha;
            float edge = smoothstep(-2.5 * dp, 0.0, dist);
            float3 ink = clamp(markColor * (1.01 - 0.22 * local.y) + edge * 0.22 * gloss, 0.0, 1.0);
            result = float4(ink, 1.0) * body + result * (1.0 - body);
        }
    }
    return half4(result);
}
"""
