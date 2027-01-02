package com.alananasss.kittytune.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import org.intellij.lang.annotations.Language
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

/**
 * The map of the Relief full player: contour lines in the cover's colour, and the cover itself as the ground above a
 * certain altitude, so its outline is one of the lines. Ported from ii-p3drovfx (GPL-3.0,
 * github.com/P3DROVFX/ii-p3drovfx, `nowplaying/shaders/relief.frag`), with its constants.
 *
 * Skia's shaders have no `fwidth`, which the original leans on for every edge, line and light. Drawing the whole
 * field three times to get the differences would triple its cost, nearly all of which is the noise. So the noise
 * also returns its slope, and the rest (the waves, the summits: no noise in it) is worked out at the pixel and at
 * its two neighbours, each with the noise carried over along that slope.
 *
 * Lengths are dp at any scale: `unit` is how many of them a drawn pixel covers.
 */
@Language("GLSL")
internal val RELIEF_SKSL = """
    uniform shader cover;
    uniform shader cover2;
    uniform float2 coverSize;
    uniform float2 coverSize2;
    uniform float unit;
    uniform float2 resolution;
    uniform float time;
    uniform float pulse;
    uniform float beat;
    uniform float drive;
    uniform float hiTime;
    uniform float2 bassSustain;
    uniform float bassFlow;
    uniform float radialFlow;
    uniform float4 bandsEnergy;  // low-mid, mid, high, centroid
    uniform float4 bandsHit;     // low-mid, mid, high, flux
    uniform float4 phases;       // groove, melody, shimmer, drift
    uniform float4 specA;
    uniform float4 specB;
    uniform float4 swellRadius;
    uniform float4 swellHeight;
    uniform float4 swellForce;
    uniform float spin;
    uniform float lineStrength;
    uniform float grain;         // size of the land forms: 1 at 1280x800, more on a bigger page
    uniform float footStart;     // where the map starts to blur under the controls
    uniform float4 calm;         // x, y, radius x, radius y of the quiet area behind the text
    uniform float2 peak;
    uniform float peakRadius;
    uniform float focusRadius;
    uniform float rise;
    uniform float4 baseColor;
    uniform float4 inkColor;
    // The next song, while it takes over: a second summit and its colours, spreading like ink from `origin`.
    uniform float2 peak2;
    uniform float peakRadius2;
    uniform float focusRadius2;
    uniform float rise2;
    uniform float4 baseColor2;
    uniform float4 inkColor2;
    uniform float2 origin;
    uniform float spread;

    float2 rot2(float2 v, float a) {
        float s = sin(a);
        float c = cos(a);
        return float2(c * v.x - s * v.y, s * v.x + c * v.y);
    }

    // Value noise on whole numbers below 2^24, exact in a float, and its slope: (d/dx, d/dy, d/dz, value).
    float4 wrap289(float4 x) { return x - floor((x + 0.5) / 289.0) * 289.0; }
    float4 permute(float4 x) { x = wrap289(x); return wrap289((x * 34.0 + 10.0) * x); }
    float4 noised(float3 x) {
        float3 i = floor(x);
        float3 f = x - i;
        float3 u = f * f * (3.0 - 2.0 * f);
        float3 du = 6.0 * f * (1.0 - f);
        float4 column = permute(permute(i.x + float4(0.0, 1.0, 0.0, 1.0)) + i.y + float4(0.0, 0.0, 1.0, 1.0));
        float4 a = permute(column + i.z) / 289.0;
        float4 b = permute(column + i.z + 1.0) / 289.0;
        float4 c = mix(a, b, u.z);
        float2 e = mix(c.xz, c.yw, u.x);
        float2 g = mix((b - a).xz, (b - a).yw, u.x);
        return float4(du.x * mix(c.y - c.x, c.w - c.z, u.y), du.y * (e.y - e.x), du.z * mix(g.x, g.y, u.y), mix(e.x, e.y, u.y));
    }
    // fine = 0 silences the two fine octaves: the coast of the cover is smooth.
    float4 fbm(float3 p, float fine, float hiPhase, float hiBoost) {
        float4 n = noised(p);
        float4 s = 0.5 * n;
        p = p * 2.03 + float3(11.7, 3.1, 5.3);
        n = noised(p);
        s += 0.25 * float4(n.xyz * 2.03, n.w);
        p = p * 2.03 + float3(11.7, 3.1, 5.3);
        float sharp = fine * (1.0 + hiBoost);
        n = noised(p + float3(0.0, 0.0, hiPhase * 0.55));
        s += 0.125 * float4(n.xyz * 4.1209 * sharp, 0.5 + (n.w - 0.5) * sharp);
        p = p * 2.03 + float3(11.7, 3.1, 5.3);
        n = noised(p + float3(0.0, 0.0, hiPhase * 0.95));
        s += 0.0625 * float4(n.xyz * 8.365427 * sharp, 0.5 + (n.w - 0.5) * sharp);
        return s;
    }

    float summitAt(float2 px, float2 at, float radius) { return length((px - at) * float2(0.92, 1.06)) / radius; }

    // Everything at a place of the page that needs no noise: how the music moves the land there.
    struct Place {
        float push; float glide; float fine; float hiBoost; float strength; float twist; float coast;  // for ground()
        float rim; float2 turned;       // the corners, seen from a turned place
        float contrast; float dance; float coastDance; float land;  // for altitude()
        float shock; float outer; float settle;
        float hill; float apron; float crest; float shimmer; float second; float away;
    };

    Place survey(float2 px) {
        Place o;
        float w2 = rise2 / max(rise + rise2, 1e-4);
        float2 top = mix(peak, peak2, w2);
        float topRadius = mix(peakRadius, peakRadius2, w2);

        float d1 = summitAt(px, peak, peakRadius);
        float d = rise > 1e-4 ? d1 / rise : 1e4;
        float near = exp(-d1 * d1 * 0.55) * rise;
        float hill = 13.5 * exp(-d1 * d1 * 0.95) * rise;
        float radius = peakRadius;
        float reach = d1;
        o.second = -1.0;
        if (rise2 > 0.0) {
            float d2 = summitAt(px, peak2, peakRadius2);
            float near2 = exp(-d2 * d2 * 0.55) * rise2;
            float hill2 = 13.5 * exp(-d2 * d2 * 0.95) * rise2;
            o.second = hill2 - hill;
            reach = mix(d1, d2, w2);
            radius = mix(radius, peakRadius2, near2 / max(near + near2, 1e-4));
            near = max(near, near2);
            hill = max(hill, hill2);
            d = min(d, rise2 > 1e-4 ? d2 / rise2 : 1e4);
        }
        o.hill = hill;
        o.away = d;
        o.apron = 26.0 * exp(-reach * 0.32);
        o.fine = 1.0 - near * 0.96;
        float land = smoothstep(0.88, 1.45, d);       // waves push the land outward, not the cover's coast
        float shockLand = smoothstep(0.72, 1.15, d);
        float coast = smoothstep(0.68, 1.22, d) * (1.0 - smoothstep(1.45, 2.55, d));
        o.land = land;

        float lowMid = bandsEnergy.x;
        float mid = bandsEnergy.y;
        float high = bandsEnergy.z;
        float lowMidHit = bandsHit.x;
        float midHit = bandsHit.y;
        float highHit = bandsHit.z;
        float flux = bandsHit.w;
        float kinetic = 0.28 + 0.72 * drive;          // slow songs move less

        // The rim of the page turns as one piece around the centre: the same land seen from a turned place, blended
        // with the still middle, so nothing stretches. Crisp highs only add fine detail there.
        float2 corner = step(float2(0.5), clamp(px / resolution, 0.0, 1.0)) * resolution;
        float cornerDist = length(px - corner) / max(min(resolution.x, resolution.y) * 0.44, 1.0);
        float cornerMask = pow(1.0 - smoothstep(0.0, 1.02, cornerDist), 1.65) * land;
        float ultraHigh = clamp(specB.w * 0.90 + specB.z * 0.35, 0.0, 1.0);
        float cornerGate = smoothstep(0.18, 0.58, ultraHigh * 0.60 + highHit * 0.95) * (0.22 + 0.78 * drive);
        float2 hub = resolution * 0.5;
        o.rim = abs(spin) > 0.0005 ? smoothstep(1.12, 1.25, length((px - hub) / hub)) * land : 0.0;
        o.turned = hub + rot2(px - hub, -spin);
        if (o.rim > 0.0) o.apron = mix(o.apron, 26.0 * exp(-0.32 * summitAt(o.turned, top, max(topRadius, 1.0))), o.rim);

        float2 from = px - top;
        float dist = length(from);
        float rc = dist / max(topRadius, 1.0);
        float rcFlow = dist / max(244.0 * grain, 1.0);
        float angle = atan(from.y, from.x + (abs(from.x) < 1e-4 ? 1e-4 : 0.0));

        // Four rings going out at once, so quick double kicks do not cancel each other. A soft hit is a thin line, a
        // hard one a wide front with a wake behind it.
        float4 dr = float4(rc) - swellRadius;
        float4 front = mix(float4(0.52), float4(0.19), step(float4(0.0), dr)) * (0.45 + 0.75 * swellForce);
        float shockFront = dot(exp(-(dr * dr) / (front * front)), swellHeight);
        float4 wake = (1.0 - smoothstep(float4(-0.18), float4(0.20), dr)) * exp(-max(float4(0.0), -dr) * 1.75) * swellHeight * (0.3 + 0.7 * swellForce);
        float shockWake = dot(sin(dr * 8.5), wake) * 0.42;
        float wakeSum = dot(wake, float4(1.0));

        // A long held sub-bass: a broad, slow pressure wave.
        float hold = bassSustain.x;
        float subEnv = exp(-max(0.0, rc - 0.85) * 0.28);
        float subRoll = 0.5 + 0.5 * sin(rc * 2.1 - bassSustain.y);
        o.crest = clamp(shockFront * 1.15 + max(0.0, shockWake) * 0.55 + hold * subRoll * subEnv * 0.85, 0.0, 1.65) * shockLand;

        // Every land form is born in the cover and travels outwards for good.
        o.push = (shockFront * 0.30 + wakeSum * 0.12 + shockWake * 0.07
            + (pulse * 0.05 + beat * 0.10) * exp(-max(0.0, rc - 0.85) * 0.45)) * land;
        o.glide = (sin(rcFlow * 1.35 - phases.y) * (0.022 * mid + 0.015 * midHit)
            + cos(rcFlow * 0.85 + phases.x) * (0.028 * lowMid + 0.018 * lowMidHit)) * kinetic * land
            + sin(rcFlow * 4.0 - phases.z * 2.0 + angle * 4.0) * (0.007 * high + 0.010 * highHit) * drive * land;
        o.hiBoost = ((0.14 * high + 0.18 * highHit) * kinetic + (0.34 * ultraHigh + 0.38 * highHit) * cornerGate * cornerMask) * land;
        o.strength = 1.9 + 0.52 * pulse + 0.24 * beat * land + 0.35 * shockFront * land + 0.34 * hold * subEnv * land
            + (0.26 * lowMid + 0.24 * mid + 0.12 * midHit * kinetic + 0.10 * flux * drive) * land;
        o.twist = ((mid - lowMid) * (0.08 + 0.16 * drive) + sin(phases.y) * (0.04 + 0.10 * drive) * mid
            + (midHit - lowMidHit) * 0.12 * drive) * land;
        o.coast = smoothstep(0.70, 1.38, d);

        // Eight zones of the spectrum, each bending the land in its own way.
        float a0 = angle + phases.w;
        float a1 = angle - phases.w;
        float4 lowModes = float4(cos(rc * 1.35 - phases.x), cos(a0 * 2.0 + rc * 0.9 - phases.x),
            sin(a0 * 2.0 - rc * 1.1 + phases.x), cos(a0 * 3.0 + rc * 1.35 - phases.y));
        float4 highModes = float4(sin(a1 * 3.0 - rc * 1.7 + phases.y), cos(a1 * 4.0 + rc * 2.1 - phases.y),
            sin(a1 * 5.0 - rc * 2.7 + phases.z * 2.0), cos(a1 * 6.0 + rc * 3.4 - phases.z * 3.0));
        float lowDance = dot(lowModes, specA) * (0.16 + 0.18 * drive);
        float highDance = dot(highModes, specB) * ((0.06 + 0.10 * drive) + 0.24 * cornerGate * cornerMask);
        o.dance = (lowDance + highDance) * (0.88 + 0.22 * flux * drive) * land;
        o.coastDance = (cos(angle * 3.0 + phases.y) * (specA.z * 0.08 + specB.x * 0.10)
            + sin(angle * 5.0 - phases.z) * (specB.z * 0.05 + specB.w * 0.07) * drive) * coast * (0.28 + 0.22 * drive);
        o.shimmer = clamp((ultraHigh * 0.45 + highHit * 0.65) * cornerGate * cornerMask
            + max(0.0, highDance) * (0.18 + 0.26 * high * drive), 0.0, 1.25) * land;

        o.contrast = 3.2 + 0.46 * pulse + 1.40 * beat * land + 0.44 * hold * subEnv * land
            + (0.30 * lowMid + 0.26 * mid + 0.22 * midHit * kinetic + 0.12 * high * drive) * land;
        o.outer = smoothstep(1.12, 1.65, d);
        o.shock = shockFront * 2.10 + shockWake * 1.00 + (subRoll - 0.35) * 1.60 * hold * subEnv;
        // Gentler land at the foot of the summit, so what leaves the cover passes through.
        float foot = smoothstep(1.0, 1.5, d) * (1.0 - smoothstep(1.9, 3.2, d));
        o.settle = mix(1.0, 0.0020 * radius / grain, near) * (1.0 - 0.45 * foot);
        return o;
    }

    // The place of the page on the cylinder of land around the cover, which slides outwards with the music.
    float3 cylinder(float2 px, Place o) {
        float2 from = px - mix(peak, peak2, rise2 / max(rise + rise2, 1e-4));
        float far = length(from) / max(244.0 * grain, 1.0);
        // A plain log of the distance made the forms small and slow around the cover, where the lines piled up.
        float along = log(max(far, 0.22) + 2.0) * 5.0 - radialFlow - o.push;
        float beyond = max(0.0, far - 1.8);
        // No girth at the centre, so a moving one never shows a pinch.
        float girth = (2.95 + 0.3 * beyond * beyond / (beyond + 0.6)) * smoothstep(0.0, 0.35, far);
        float2 way = rot2(from / max(length(from), 1e-4), o.glide);
        return float3(way * girth, along);
    }

    float3 bend(float3 p, float2 warp, Place o) {
        return float3(rot2(p.xy, warp.x * o.strength * 0.40 * o.coast), p.z + warp.y * o.strength * 1.08 * o.coast);
    }

    // The land around 0 and what warps it (yz), at a place and at its two neighbours.
    void ground(float2 px, float2 pxX, float2 pxY, Place o, Place oX, Place oY, out float3 l, out float3 lX, out float3 lY) {
        float3 p = cylinder(px, o);
        float3 stepX = cylinder(pxX, oX) - p;
        float3 stepY = cylinder(pxY, oY) - p;
        float hiPhase = hiTime * 0.55;
        // The land also changes by itself all the time, each of the three layers its own way.
        float4 a = fbm(p * 0.88 + float3(1.3, 2.7, 0.0) + time * float3(0.62, 0.46, 0.0), o.fine, hiPhase, o.hiBoost * 0.5);
        float4 b = fbm(p * 0.88 + float3(7.3, 3.1, 4.9) + time * float3(-0.46, 0.62, 0.0), o.fine, hiPhase, o.hiBoost * 0.5);
        float2 warp = float2(a.w, b.w) - 0.5;
        float2 warpX = rot2(warp + 0.88 * float2(dot(a.xyz, stepX), dot(b.xyz, stepX)), oX.twist);
        float2 warpY = rot2(warp + 0.88 * float2(dot(a.xyz, stepY), dot(b.xyz, stepY)), oY.twist);
        warp = rot2(warp, o.twist);
        float3 q = bend(p, warp, o);
        float4 h = fbm(q + time * float3(-0.27, -0.36, 0.0), o.fine, hiPhase, o.hiBoost);
        l = float3(h.w - 0.5, warp);
        lX = float3(h.w - 0.5 + dot(h.xyz, bend(p + stepX, warpX, oX) - q), warpX);
        lY = float3(h.w - 0.5 + dot(h.xyz, bend(p + stepY, warpY, oY) - q), warpY);
    }

    float altitude(float h, Place o) {
        float v = h * o.contrast * 12.0 + o.dance + o.coastDance;
        // Kept under the altitude of the cover, so no hole opens away from it.
        v = 4.45 * v / sqrt(4.45 * 4.45 + v * v);
        v += o.shock * o.outer;
        v = 5.15 * v / sqrt(5.15 * 5.15 + v * v);
        return 6.0 + v * o.settle + o.hill;
    }

    // Two lands averaged are flatter than either.
    float3 blend(float3 still, float3 turned, float rim) {
        return (still * (1.0 - rim) + turned * rim) / sqrt(rim * rim + (1.0 - rim) * (1.0 - rim));
    }

    float lineOf(float v, Place o) { return (v - o.hill) * 1.45 + o.apron + bassFlow + o.crest * 0.55; }

    half4 main(float2 at) {
        float2 px = at * unit;
        float2 pxX = px + float2(unit, 0.0);
        float2 pxY = px + float2(0.0, unit);
        Place o = survey(px);
        Place oX = survey(pxX);
        Place oY = survey(pxY);
        float3 l = float3(0.0);
        float3 lX = float3(0.0);
        float3 lY = float3(0.0);
        if (o.rim < 1.0) ground(px, pxX, pxY, o, oX, oY, l, lX, lY);
        if (o.rim > 0.0) {
            float3 t;
            float3 tX;
            float3 tY;
            ground(o.turned, oX.turned, oY.turned, o, oX, oY, t, tX, tY);
            l = blend(l, t, o.rim);
            lX = blend(lX, tX, oX.rim);
            lY = blend(lY, tY, oY.rim);
        }
        float v = altitude(l.x, o);
        float vX = altitude(lX.x, oX);
        float vY = altitude(lY.x, oY);
        float g = max(abs(vX - v) + abs(vY - v), 1e-4);
        float slopePx = g / unit;

        // The colours: a wash of the second pair, its edge torn by the land, thin ahead of itself and darker where
        // the pigment gathers.
        float3 base = baseColor.rgb;
        float3 ink = inkColor.rgb;
        if (spread > 0.0) {
            float rough = clamp(l.y * 0.5 + l.x * 0.24, -0.2, 0.2);
            float edge = spread * 1.8 - 0.4 - length(px - origin) / length(resolution) - rough;
            float wash = 0.34 * smoothstep(-0.18, 0.0, edge) + 0.66 * smoothstep(-0.015, 0.05, edge);
            base = mix(base, baseColor2.rgb, wash);
            ink = mix(ink, inkColor2.rgb, wash);
            // Two pigments halfway are not mud: keep the wet edge vivid.
            base = clamp(mix(float3(dot(base, float3(0.299, 0.587, 0.114))), base, 1.0 + 2.4 * wash * (1.0 - wash)), 0.0, 1.0);
            float wet = (edge - 0.012) / (edge > 0.012 ? 0.06 : 0.012);
            base *= 1.0 - 0.2 * exp(-wet * wet);
        }

        // Focus: sharp near the cover, blurred far away, behind the text and under the controls.
        float text = 1.0 - smoothstep(0.45, 1.25, length((px - calm.xy) / calm.zw));
        float foot = smoothstep(footStart, footStart + 130.0, px.y);
        float away = max(smoothstep(focusRadius, focusRadius * 2.3, length(px - peak)), 1.0 - rise);
        if (rise2 > 0.0) away = min(away, max(smoothstep(focusRadius2, focusRadius2 * 2.3, length(px - peak2)), 1.0 - rise2));
        float far = max(away, max(0.9 * text, foot));
        float quiet = min(max(text, foot * 1.35), 1.4);

        // Contour lines, one in five thicker, carried outwards on a long slope of their own (`apron`).
        float k = lineOf(v, o);
        float gk = max(abs(lineOf(vX, oX) - k) + abs(lineOf(vY, oY) - k), 1e-4) / unit;
        float n = floor(k + 0.5);
        float dist = abs(k - n) / gk;
        bool thick = mod(n, 5.0) < 0.5;
        float w = (thick ? 2.0 : 1.0) + (0.72 * beat + 0.45 * o.crest + 0.32 * bassSustain.x + 0.16 * bandsHit.y
            + (thick ? 0.18 * bandsHit.z : 0.08 * bandsEnergy.z)) * (1.0 - far);
        float line = (1.0 - smoothstep(w * 0.5 - 0.5, w * 0.5 + 0.5 + 4.5 * far, dist))
            * (thick ? mix(1.0, 0.8, far) : 0.8 * (1.0 - 0.72 * far));

        // Above this altitude, the cover.
        float top = 13.2 - 0.28 * pulse - 0.34 * beat - 0.24 * bassSustain.x - 0.08 * bandsEnergy.x;

        // Steps of colour and light, on the land without the summit: it would be one bright halo.
        float2 slopes = float2(vX - v, vY - v) / unit;
        float energy = min(1.0, (bandsEnergy.x + bandsEnergy.y + bandsEnergy.z) * 1.5);
        float lightAngle = 0.785398 + (bandsEnergy.w - 0.5) * 0.32 * energy + sin(phases.y) * 0.10 * bandsEnergy.y;
        float lit = clamp(dot(slopes / (length(slopes) + 0.06), float2(cos(lightAngle), sin(lightAngle))), -1.0, 1.0);
        float landV = v - o.hill * 0.88;
        float gl = max(abs(vX - oX.hill * 0.88 - landV) + abs(vY - oY.hill * 0.88 - landV), 1e-4);
        float steps = (smoothstep(-0.5, 0.5, (landV - 9.4) / gl) * 0.13
            + smoothstep(-0.5, 0.5, (landV - 7.8) / gl) * 0.09
            + smoothstep(-0.5, 0.5, (landV - 6.2) / gl) * 0.06) * smoothstep(1.35, 2.20, o.away);
        float slope = smoothstep(5.0, 11.0, v) * (1.0 - far);
        float3 c = mix(mix(base, base * 0.80, quiet * 0.55), ink, steps);
        c = mix(c, base * 0.62, max(-lit, 0.0) * 0.30 * slope);
        c = mix(c, ink, max(lit, 0.0) * (0.07 + 0.03 * bandsEnergy.y + 0.04 * bandsHit.z) * slope);

        // The shadow of the cover. Away from the summit nothing is tall enough to cast one.
        float2 behind = px - float2(14.0, 19.0);
        bool shaded = (rise > 0.0 && summitAt(behind, peak, peakRadius) < 2.0) || (rise2 > 0.0 && summitAt(behind, peak2, peakRadius2) < 2.0);
        if (shaded && v < top + 1.0) {
            Place s = survey(behind);
            float3 sl;
            float3 sX;
            float3 sY;
            ground(behind, behind, behind, s, s, s, sl, sX, sY);
            c = mix(c, base * 0.34, 0.62 * smoothstep(top - 2.4, top + 1.4, altitude(sl.x, s)));
        }

        float close = length(px - peak) / (peakRadius * 1.7);
        float close2 = length(px - peak2) / (peakRadius2 * 1.7);
        float boost = (0.42 * beat + 0.68 * o.crest + 0.24 * o.shimmer + 0.12 * bandsHit.y) * (1.0 - quiet * 0.65);
        c = mix(c, ink, clamp(line * mix(0.42, 0.58, max(rise * exp(-close * close), rise2 * exp(-close2 * close2))) * (1.0 + boost) * lineStrength, 0.0, 0.96));

        // The cover, and the light edge that sets it apart from any background.
        float above = smoothstep(-0.5, 0.5, (v - top) / g);
        if (above > 0.0) {
            float2 uv = clamp((px - peak) / (peakRadius * 2.5) + 0.5, 0.0, 1.0);
            float3 art = cover.eval(uv * coverSize).rgb;
            if (rise2 > 0.0) {
                float2 uv2 = clamp((px - peak2) / (peakRadius2 * 2.5) + 0.5, 0.0, 1.0);
                float go = max(abs(oX.second - o.second) + abs(oY.second - o.second), 1e-4);
                art = mix(art, cover2.eval(uv2 * coverSize2).rgb, smoothstep(-0.5, 0.5, o.second / go));
            }
            art = mix(art, art * 0.78, max(-lit, 0.0) * (1.0 - smoothstep(0.0, 2.4, v - top)));
            c = mix(c, art, above);
        }
        c = mix(c, ink, 1.0 - smoothstep(1.4, 2.6, abs(v - top) / slopePx));
        return half4(half3(c), 1.0);
    }
"""

/** One summit of the map: a song's cover, where it stands, and the pair of colours made from it. */
internal class ReliefSummit(
    val cover: FluidTexture,
    val base: Color,
    val ink: Color,
    val x: Float,
    val y: Float,
    val radius: Float,
    val focus: Float,
    /** Its height, 0 (under the ground) to 1. */
    val rise: Float,
)

/** What the map shows in one frame; every length in dp. */
internal class ReliefFrame(
    val width: Float,
    val height: Float,
    val from: ReliefSummit,
    /** The next song, while it takes over. */
    val to: ReliefSummit?,
    /** How far the next song's ink has spread, and the corner it comes from. */
    val spread: Float,
    val originX: Float,
    val grain: Float,
    val footStart: Float,
    /** The quiet area behind the words: its centre and its two radii. */
    val calm: FloatArray,
)

internal class ReliefPainter : AutoCloseable {
    private val builder = effect?.let { RuntimeShaderBuilder(it) }
    private val paint = Paint()

    /** Draws the map with [pixelsPerDp] pixels to a dp. Without the shader, the cover's colour alone. */
    fun draw(canvas: Canvas, frame: ReliefFrame, motion: ReliefMotion, pixelsPerDp: Float) {
        val page = Rect.makeWH(frame.width * pixelsPerDp, frame.height * pixelsPerDp)
        val b = builder
        if (b == null) {
            val base = frame.from.base
            paint.color4f = org.jetbrains.skia.Color4f(base.red, base.green, base.blue, 1f)
            canvas.drawRect(page, paint)
            return
        }
        val to = frame.to ?: frame.from
        b.child("cover", frame.from.cover.shader)
        b.child("cover2", to.cover.shader)
        b.uniform("coverSize", frame.from.cover.width, frame.from.cover.height)
        b.uniform("coverSize2", to.cover.width, to.cover.height)
        b.uniform("unit", 1f / pixelsPerDp)
        b.uniform("resolution", frame.width.coerceAtLeast(1f), frame.height.coerceAtLeast(1f))
        val look = motion.look
        with(motion.pose) {
            b.uniform("time", time)
            b.uniform("pulse", pulse)
            b.uniform("beat", beat)
            b.uniform("drive", drive)
            b.uniform("hiTime", hiTime)
            b.uniform("bassSustain", bassHold, subPhase)
            b.uniform("bassFlow", bassFlow)
            b.uniform("radialFlow", radialFlow)
            b.uniform("bandsEnergy", lowMid, mid, high, centroid)
            b.uniform("bandsHit", lowMidHit, midHit, highHit, flux)
            b.uniform("phases", phase(0), phase(1), phase(2), phase(3))
            b.uniform("specA", zone(0), zone(1), zone(2), zone(3))
            b.uniform("specB", zone(4), zone(5), zone(6), zone(7))
            b.uniform("swellRadius", swellRadius(0), swellRadius(1), swellRadius(2), swellRadius(3))
            val tall = look.rings
            b.uniform("swellHeight", swellHeight(0) * tall, swellHeight(1) * tall, swellHeight(2) * tall, swellHeight(3) * tall)
            b.uniform("swellForce", swellForce(0), swellForce(1), swellForce(2), swellForce(3))
            b.uniform("spin", spin)
            b.uniform("lineStrength", look.lines)
        }
        b.uniform("grain", frame.grain)
        b.uniform("footStart", frame.footStart)
        b.uniform("calm", frame.calm[0], frame.calm[1], frame.calm[2], frame.calm[3])
        with(frame.from) {
            b.uniform("peak", x, y)
            b.uniform("peakRadius", radius.coerceAtLeast(1f))
            b.uniform("focusRadius", focus.coerceAtLeast(1f))
            b.uniform("rise", rise)
            b.uniform("baseColor", base.red, base.green, base.blue, 1f)
            b.uniform("inkColor", ink.red, ink.green, ink.blue, 1f)
        }
        with(to) {
            b.uniform("peak2", x, y)
            b.uniform("peakRadius2", radius.coerceAtLeast(1f))
            b.uniform("focusRadius2", focus.coerceAtLeast(1f))
            b.uniform("rise2", if (frame.to == null) 0f else rise)
            b.uniform("baseColor2", base.red, base.green, base.blue, 1f)
            b.uniform("inkColor2", ink.red, ink.green, ink.blue, 1f)
        }
        b.uniform("origin", frame.originX, 0f)
        b.uniform("spread", if (frame.to == null) 0f else frame.spread)
        b.makeShader(null).use { shader ->
            paint.shader = shader
            canvas.drawRect(page, paint)
            paint.shader = null
        }
    }

    override fun close() {
        builder?.close()
        paint.close()
    }

    private companion object {
        val effect: RuntimeEffect? by lazy { runCatching { RuntimeEffect.makeForShader(RELIEF_SKSL) }.getOrNull() }
    }
}

/**
 * The resolution of the map against the screen's, as in ii: the lines are soft enough not to show it. The listener can
 * change it, and tests, which have no graphics card, lower it with [LocalReliefMapScale].
 */
internal val LocalReliefMapScale = compositionLocalOf<Float?> { null }

/**
 * Passes the picture through untouched. Skia draws a layer's shader at the full size of the screen whatever the layer
 * measures, unless the layer has a filter that cannot be scaled, which a shader of ours is: then it is drawn at its
 * own size and only then stretched. (An offset of nothing can be scaled, and saves nothing.)
 */
private val ownSize: RenderEffect? by lazy {
    runCatching {
        val same = RuntimeEffect.makeForShader("uniform shader picture; half4 main(float2 at) { return picture.eval(at); }")
        ImageFilter.makeRuntimeShader(RuntimeShaderBuilder(same), "picture", null).asComposeRenderEffect()
    }.getOrNull()
}

/** The map itself. [frame] and [tick] are read while drawing, so what moves redraws it and nothing else. */
@Composable
internal fun ReliefMap(motion: ReliefMotion, tick: () -> Int, frame: () -> ReliefFrame?, sharpness: Float, modifier: Modifier = Modifier) {
    val painter = remember { ReliefPainter() }
    val scale = LocalReliefMapScale.current ?: sharpness
    DisposableEffect(painter) { onDispose { painter.close() } }
    BoxWithConstraints(modifier) {
        Box(
            Modifier
                .size(maxWidth * scale, maxHeight * scale)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = 1f / scale
                    scaleY = 1f / scale
                    renderEffect = ownSize
                    clip = true
                }
                .drawBehind {
                    tick()
                    val now = frame() ?: return@drawBehind
                    drawIntoCanvas { painter.draw(it.nativeCanvas, now, motion, density * scale) }
                },
        )
    }
}
