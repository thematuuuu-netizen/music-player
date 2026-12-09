package com.spike.glass.design.glass

/**
 * AGSL 1.0 shaders for Android API 33+ (`RuntimeShader` + `RenderEffect.createRuntimeShaderEffect`),
 * ported from `mohamedalsamrai/liquidum` (`shaders/glass_material.glsl`, `shaders/lens_material.glsl`,
 * `shaders/backdrop.frag`, `shaders/lens.frag`) at commit `e38c6f7f9acef684ed0454fabb6aeacfb5c45d66`.
 *
 * Compose/Android divergence documented explicitly:
 * - Uses single GPU blur pass (`RenderEffect.createBlurEffect(2.9dp * density)`) chained into
 *   `PLATTER_AGSL` / `GLASS_BUTTON_AGSL` (`uFrosted`), replacing Liquidum's dual heavy + 0.46dp
 *   rim-ramp Vogel blur inside `backdrop.frag:564-570`.
 * - Uses crisp static Compose vector icons drawn on top of `platterLayer` and sampled by `LENS_AGSL`
 *   instead of Liquidum's `uContentAtlas` sprite sheet (`§5` no-atlas rule).
 * - Uses explicit `float4` uniforms instead of uniform arrays for Mali-G615 AGSL stability.
 */
object AgslShaders {

    private const val SHARED_MATERIAL_HELPERS = """
        const float3 kLuma = float3(0.2126, 0.7152, 0.0722);
        const float kGlassTone = 0.97;
        const float2 kLightDir = float2(0.70710678, 0.70710678);
        const float kRimHeight = 1.0;

        float roundBox(float2 pos, float4 boxShape, float radiusVal) {
            float2 qVal = abs(pos - boxShape.xy) - boxShape.zw + radiusVal;
            return length(max(qVal, 0.0)) + min(max(qVal.x, qVal.y), 0.0) - radiusVal;
        }

        float capsuleDist(float2 pos, float4 capShape) {
            return roundBox(pos, capShape, min(capShape.z, capShape.w));
        }

        float2 roundOutward(float2 pos, float4 boxShape, float radiusVal, float ovalAmt) {
            float2 delta = pos - boxShape.xy;
            float2 halfExtent = max(boxShape.zw, float2(1.0));
            float2 qVal = abs(delta) - halfExtent + radiusVal;
            float2 grad;
            if (qVal.x > 0.0 && qVal.y > 0.0) {
                float qLen = length(qVal);
                grad = qLen > 1e-4 ? qVal / qLen : float2(0.7071, 0.7071);
            } else {
                grad = qVal.x > qVal.y ? float2(1.0, 0.0) : float2(0.0, 1.0);
            }
            grad *= float2(delta.x < 0.0 ? -1.0 : 1.0, delta.y < 0.0 ? -1.0 : 1.0);
            float2 ovalDir = delta / halfExtent;
            float ovalLen = length(ovalDir);
            ovalDir = ovalLen > 1e-4 ? ovalDir / ovalLen : grad;
            float2 blended = mix(grad, ovalDir, ovalAmt);
            float bLen = length(blended);
            return bLen > 1e-4 ? blended / bLen : grad;
        }

        float2 capsuleOutward(float2 pos, float4 capShape, float ovalAmt) {
            return roundOutward(pos, capShape, min(capShape.z, capShape.w), ovalAmt);
        }

        float sagArc(float depthVal, float heightVal) {
            float uVal = clamp(1.0 - depthVal / max(heightVal, 0.001), 0.0, 1.0);
            return 1.0 - sqrt(max(1.0 - uVal * uVal, 0.0));
        }

        float3 vibrantColor(float3 col, float3 matParams) {
            float lum = dot(col, kLuma);
            return clamp(matParams.x * (col - lum) + matParams.y * lum + matParams.z, 0.0, 1.0);
        }

        float3 applyGlassFace(float3 col, float4 faceParams, float chromaAmt) {
            float lum = dot(col, kLuma);
            float3 mapped = faceParams.x + (faceParams.y - faceParams.x) * lum + (col - lum) * chromaAmt;
            return clamp(kGlassTone * mix(mapped, float3(faceParams.w), faceParams.z), 0.0, 1.0);
        }

        float3 applyRimLight(
            float3 col,
            float2 pos,
            float4 capShape,
            float kDensity,
            float curvature,
            float3 rimMat,
            float amount
        ) {
            float depthDp = max(-capsuleDist(pos, capShape), 0.0) / max(kDensity, 0.001);
            if (amount <= 0.0 || depthDp >= kRimHeight + 0.5 / max(kDensity, 0.001)) {
                return col;
            }
            float2 nrm = capsuleOutward(pos, capShape, 0.0);
            float uVal = min(depthDp / kRimHeight, 1.0);
            float rimAlpha = abs(dot(nrm, kLightDir)) * (1.0 - curvature * uVal);
            rimAlpha *= clamp((kRimHeight - depthDp) * kDensity * 2.0 + 0.5, 0.0, 1.0);
            return mix(col, vibrantColor(col, rimMat), rimAlpha * amount);
        }

        float gaussEdge(float zVal) {
            float xVal = abs(zVal) * 0.70710678;
            float tVal = 1.0 / (1.0 + 0.3275911 * xVal);
            float erfcHalf = tVal * (0.254829592 + tVal * (-0.284496736 + tVal * (1.421413741 +
                tVal * (-1.453152027 + tVal * 1.061405429)))) * exp(-xVal * xVal);
            return zVal >= 0.0 ? 0.5 * erfcHalf : 1.0 - 0.5 * erfcHalf;
        }

        float shadeShape(float2 pos, float4 capShape, float kDensity, float3 shadowCfg, float reachDp) {
            float dDp = capsuleDist(pos - float2(0.0, shadowCfg.x * kDensity), capShape) / max(kDensity, 0.001);
            if (dDp >= reachDp) {
                return 0.0;
            }
            return gaussEdge((dDp - shadowCfg.z) / max(shadowCfg.y, 0.001));
        }

        float3 applyWash(float3 col, float amount) {
            float lum = dot(col, kLuma);
            return clamp(col + amount * (0.2 * (col - lum) + 0.05), 0.0, 1.0);
        }
    """

    /**
     * Dock platter + optional mini-player capsule shader over single shared blurred backdrop (`uFrosted`).
     * Both `uPlatter` (6-tab bar) and `uMini` (Addition 2 mini-player when `.z > 0.5`) share ONE pass.
     */
    const val PLATTER_AGSL: String = """
        uniform shader uFrosted;
        uniform float2 uSize;
        uniform float4 uPass;     // x: density px/dp, y: ovalization, z: refraction (0/1), w: chromaGain
        uniform float4 uPlatter;  // center.xy, halfSize.zw (px)
        uniform float4 uMini;     // center.xy, halfSize.zw (px); z <= 0 when unmounted
        uniform float4 uMiniAnim; // x: miniAlpha 0..1, y: platterInnerDp, z: platterInnerHeightDp, w: unused
        uniform float4 uPill;     // resting pill center.xy, halfSize.zw (px)
        uniform float4 uPillMat;  // x: chroma, y: lumaWeight, z: lift, w: restingWeight (1 - liftProgress)
        uniform float4 uFace;     // x: black, y: white, z: fillAlpha, w: fillGray
        uniform float4 uRim;      // x: chroma, y: lumaWeight, z: lift, w: shadowStrength
        uniform float4 uTouch;    // x: glowCenter.x, y: glowCenter.y, z: glowInv2Var, w: glowAlpha
        uniform float4 uWash;     // x: washAmount, y: accentR, z: accentG, w: accentB

        $SHARED_MATERIAL_HELPERS

        float3 inFrostSample(float2 pos, float4 activeShape, float innerAmt, float innerH, float kDensity, float refractOn) {
            float depthPx = max(-capsuleDist(pos, activeShape), 0.0);
            float2 nrm = capsuleOutward(pos, activeShape, uPass.y);
            float2 qPos = pos - nrm * (innerAmt * kDensity * refractOn * sagArc(depthPx, innerH * kDensity));
            float over = capsuleDist(qPos, activeShape) + 2.5;
            if (over > 0.0) {
                qPos -= capsuleOutward(qPos, activeShape, 0.0) * over;
            }
            float2 clampedPos = clamp(qPos, float2(0.5), max(uSize - float2(0.5), float2(0.5)));
            return uFrosted.eval(clampedPos).rgb;
        }

        half4 main(float2 fragCoord) {
            float kDensity = uPass.x;
            float dp = capsuleDist(fragCoord, uPlatter);
            bool hasMini = uMini.z > 0.5 && uMiniAnim.x > 0.001;
            float dm = hasMini ? capsuleDist(fragCoord, uMini) : 1e6;
            bool isMini = hasMini && (dm < dp);
            float4 activeShape = isMini ? uMini : uPlatter;
            float activeAlpha = isMini ? uMiniAnim.x : 1.0;
            float d = isMini ? dm : dp;

            float cov = clamp(0.5 - d, 0.0, 1.0) * activeAlpha;
            float3 col = float3(0.0);
            if (cov > 0.0) {
                col = inFrostSample(fragCoord, activeShape, uMiniAnim.y, uMiniAnim.z, kDensity, uPass.z);
                col = applyGlassFace(col, uFace, uPass.w);

                if (!isMini && uPillMat.w > 0.001) {
                    float dPill = capsuleDist(fragCoord, uPill);
                    float pillCov = clamp(0.5 - dPill, 0.0, 1.0) * uPillMat.w;
                    if (pillCov > 0.0) {
                        float3 pillCol = vibrantColor(col, uPillMat.xyz);
                        col = mix(col, pillCol, pillCov);
                    }
                }

                col = applyRimLight(col, fragCoord, activeShape, kDensity, 0.7, uRim.xyz, 1.0);

                if (!isMini && uWash.x > 0.001) {
                    col = applyWash(col, uWash.x);
                }
                if (!isMini && uTouch.w > 0.001) {
                    float2 gDelta = fragCoord - uTouch.xy;
                    float glowVal = uTouch.w * exp(-dot(gDelta, gDelta) * uTouch.z);
                    col += glowVal * (1.0 - col);
                }
            }

            float3 platterShadowCfg = float3(8.0, 16.4, 0.85);
            float shPlatter = shadeShape(fragCoord, uPlatter, kDensity, platterShadowCfg, 39.06);
            float shMini = hasMini ? shadeShape(fragCoord, uMini, kDensity, platterShadowCfg, 39.06) * uMiniAnim.x : 0.0;
            float shaded = uRim.w * max(shPlatter, shMini);

            return half4(col * cov, cov + (1.0 - cov) * shaded);
        }
    """

    /**
     * Clear liquid glass lens shader (`LENS_AGSL`), shared by the tab bar selection lens (`TAB_BAR`)
     * and the switch thumb lens (`LensOptics.small(38.33)`).
     */
    const val LENS_AGSL: String = """
        uniform shader uScene;
        uniform float2 uSize;
        uniform float4 uPass;      // x: density px/dp, y: ovalization, z: refraction (0/1), w: unused
        uniform float4 uLens;      // center.xy, halfSize.zw (px)
        uniform float4 uOptics;    // x: liftProgress, y: fade = clamp(4*lift,0,1), z: lensScale, w: warpDp (9.0)
        uniform float4 uLensOpts;  // x: innerDp, y: innerHeightDp, z: saturation, w: faceBlack
        uniform float4 uLensExtra; // x: topShade, y: rimStrength, z: rimShade, w: dispersionScale
        uniform float4 uLensRim;   // x: chroma, y: lumaWeight, z: lift, w: shadowStrength
        uniform float4 uWarpCfg;   // x: warpHeightDp (36.0), y: aberrationDepthDp (14.0), z: unused, w: unused

        $SHARED_MATERIAL_HELPERS

        float3 sampleLensPoint(
            float2 pos,
            float2 loBound,
            float2 hiBound,
            float kDensity,
            float liftAmt,
            float refractOn
        ) {
            float depthPx = max(-capsuleDist(pos, uLens), 0.0);
            float2 innerPos = pos - capsuleOutward(pos, uLens, uPass.y) *
                (uLensOpts.x * kDensity * refractOn * sagArc(depthPx, uLensOpts.y * kDensity));
            float innerDepth = max(-capsuleDist(innerPos, uLens), 0.0);
            float2 warpPos = innerPos + capsuleOutward(innerPos, uLens, uPass.y) *
                (uOptics.w * kDensity * liftAmt * refractOn * sagArc(innerDepth, uWarpCfg.x * kDensity));
            warpPos = clamp(warpPos, loBound, hiBound);
            float2 safePos = clamp(warpPos, float2(0.5), max(uSize - float2(0.5), float2(0.5)));
            float3 col = uScene.eval(safePos).rgb;

            if (uLensOpts.w > 0.001 || abs(uLensOpts.z - 1.0) > 0.001) {
                float lum = dot(col, kLuma);
                float3 mapped = uLensOpts.w + (1.0 - uLensOpts.w) * lum + (col - lum) * uLensOpts.z;
                col = clamp(mapped, 0.0, 1.0);
            }
            float3 lensShadowCfg = float3(7.0, 5.49, 0.05);
            float topSh = 1.0 - uLensExtra.x * (1.0 - shadeShape(innerPos, uLens, kDensity, lensShadowCfg, 1e4));
            return clamp(col * 0.97 * topSh, 0.0, 1.0);
        }

        half4 main(float2 fragCoord) {
            float kDensity = uPass.x * uOptics.z;
            float fadeVal = uOptics.y;
            if (fadeVal <= 0.001) {
                return half4(0.0);
            }

            float d = capsuleDist(fragCoord, uLens);
            float a = clamp(0.5 - d, 0.0, 1.0);
            float3 lensShadowCfg = float3(7.0, 5.49, 0.05);
            float shadowVal = a < 1.0
                ? uLensRim.w * fadeVal * shadeShape(fragCoord, uLens, kDensity, lensShadowCfg, 9.21)
                : 0.0;

            if (a <= 0.0) {
                return half4(0.0, 0.0, 0.0, shadowVal);
            }

            float2 loBound = ceil(uLens.xy - uLens.zw) + 0.5;
            float2 hiBound = ceil(uLens.xy + uLens.zw) - 0.5;
            float2 safeFrag = clamp(fragCoord, float2(0.5), max(uSize - float2(0.5), float2(0.5)));
            float3 unwarped = uScene.eval(safeFrag).rgb;

            float3 glass = sampleLensPoint(fragCoord, loBound, hiBound, kDensity, uOptics.x, uPass.z);
            float depthPx = max(-d, 0.0);
            float spread = clamp(1.0 - depthPx / max(uWarpCfg.y * kDensity, 1.0), 0.0, 1.0) *
                uLensExtra.w * uPass.z;

            if (spread > 0.001) {
                float2x2 aberrationMat = float2x2(-1.499, 2.235, 5.925, 0.706);
                float2 normPos = (fragCoord - uLens.xy) / max(uLens.zw, float2(1.0));
                float2 dispVec = (aberrationMat * normPos) * kDensity;
                float3 dispersed = float3(0.0);
                for (int idx = 0; idx < 7; idx++) {
                    float tVal = float(idx - 3) / 3.0;
                    float3 weightVec = float3(
                        max(tVal, 0.0) * 0.5,
                        (1.0 - abs(tVal)) / 3.0,
                        max(-tVal, 0.0) * 0.5
                    );
                    float2 tapPos = clamp(fragCoord + dispVec * tVal, loBound, hiBound);
                    float3 tapCol = (idx == 3)
                        ? glass
                        : sampleLensPoint(tapPos, loBound, hiBound, kDensity, uOptics.x, uPass.z);
                    dispersed += weightVec * tapCol;
                }
                glass = mix(glass, dispersed, spread);
            }

            float3 outCol = mix(unwarped, glass, fadeVal);
            float3 rimMat = float3(
                uLensRim.x * uLensExtra.y,
                uLensRim.y * uLensExtra.z,
                uLensRim.z * uLensExtra.y
            );
            outCol = applyRimLight(outCol, fragCoord, uLens, kDensity, 0.8, rimMat, fadeVal);

            return half4(outCol * a, a + (1.0 - a) * shadowVal);
        }
    """

    /**
     * Standalone regular glass button shader (`GLASS_BUTTON_AGSL`, ported from `shaders/glass.frag`
     * + `lib/src/glass_render.dart`). Used by persistent top-right Search/Settings & action buttons.
     */
    const val GLASS_BUTTON_AGSL: String = """
        uniform shader uFrosted;
        uniform float2 uSize;
        uniform float4 uPass;    // x: density px/dp, y: ovalization, z: refraction (0/1), w: chromaGain
        uniform float4 uShape;   // center.xy, halfSize.zw (px)
        uniform float4 uOptics;  // x: innerDp, y: innerHeightDp, z: washAmount, w: shadowStrength
        uniform float4 uFace;    // x: black, y: white, z: fillAlpha, w: fillGray
        uniform float4 uRim;     // x: chroma, y: lumaWeight, z: lift, w: unused
        uniform float4 uTouch;   // x: glowCenter.x, y: glowCenter.y, z: glowInv2Var, w: glowAlpha

        $SHARED_MATERIAL_HELPERS

        half4 main(float2 fragCoord) {
            float kDensity = uPass.x;
            float d = capsuleDist(fragCoord, uShape);
            float cov = clamp(0.5 - d, 0.0, 1.0);
            float3 col = float3(0.0);

            if (cov > 0.0) {
                float depthPx = max(-d, 0.0);
                float2 nrm = capsuleOutward(fragCoord, uShape, uPass.y);
                float2 qPos = fragCoord - nrm *
                    (uOptics.x * kDensity * uPass.z * sagArc(depthPx, uOptics.y * kDensity));
                float over = capsuleDist(qPos, uShape) + 2.5;
                if (over > 0.0) {
                    qPos -= capsuleOutward(qPos, uShape, 0.0) * over;
                }
                float2 safePos = clamp(qPos, float2(0.5), max(uSize - float2(0.5), float2(0.5)));
                col = uFrosted.eval(safePos).rgb;
                col = applyGlassFace(col, uFace, uPass.w);
                col = applyRimLight(col, fragCoord, uShape, kDensity, 0.7, uRim.xyz, 1.0);
                if (uOptics.z > 0.001) {
                    col = applyWash(col, uOptics.z);
                }
                if (uTouch.w > 0.001) {
                    float2 gDelta = fragCoord - uTouch.xy;
                    float glowVal = uTouch.w * exp(-dot(gDelta, gDelta) * uTouch.z);
                    col += glowVal * (1.0 - col);
                }
            }

            float3 shadowCfg = float3(8.0, 16.4, 0.85);
            float shaded = cov < 1.0
                ? uOptics.w * shadeShape(fragCoord, uShape, kDensity, shadowCfg, 39.06)
                : 0.0;

            return half4(col * cov, cov + (1.0 - cov) * shaded);
        }
    """

    val allShaders: Map<String, String> = mapOf(
        "PLATTER_AGSL" to PLATTER_AGSL,
        "LENS_AGSL" to LENS_AGSL,
        "GLASS_BUTTON_AGSL" to GLASS_BUTTON_AGSL,
    )
}
