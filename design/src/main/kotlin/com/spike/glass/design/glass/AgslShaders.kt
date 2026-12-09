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

    /**
     * Static Apple-method artwork ambient shader (`§6` + `ambient-artwork/SKILL.md`).
     * Stacks 4 rotated, quadratically twisted square copies at 25%, 50%, 80%, and 125% viewport
     * width and oversaturates them prior to the GPU blur pass. Zero animation, zero bass reaction.
     */
    const val COVER_AMBIENT_AGSL: String = """
        uniform shader uCover;
        uniform float2 uSize;
        uniform float4 uCoverSize; // xy: source cover pixel dims
        uniform float4 uStyle;     // x: saturation (1.72), y: lumaGain (0.72), z: twistRadians (1.15), w: seed

        const float3 kAmbLuma = float3(0.2126, 0.7152, 0.0722);

        float2 rot2d(float2 p, float ang) {
            float ca = cos(ang);
            float sa = sin(ang);
            return float2(p.x * ca - p.y * sa, p.x * sa + p.y * ca);
        }

        float2 twistUv(float2 uv, float2 pivot, float radius, float ang) {
            float2 d = uv - pivot;
            float dist = length(d);
            if (dist < radius) {
                float ratio = (radius - dist) / max(radius, 0.001);
                d = rot2d(d, ratio * ratio * ang);
            }
            return pivot + d;
        }

        float3 sampleMirroredCover(float2 uvNorm) {
            float2 m = abs(mod(uvNorm, 2.0) - 1.0);
            float2 px = clamp(m * uCoverSize.xy, float2(0.5), max(uCoverSize.xy - float2(0.5), float2(0.5)));
            return uCover.eval(px).rgb;
        }

        float3 layerSample(float2 uv, float scaleFrac, float2 centerShift, float baseRot, float twistAng) {
            float invScale = 1.0 / max(scaleFrac, 0.1);
            float2 local = rot2d((uv - float2(0.5) - centerShift) * invScale, baseRot);
            float2 twisted = twistUv(local + float2(0.5), float2(0.5), 0.78, twistAng);
            return sampleMirroredCover(twisted);
        }

        half4 main(float2 fragCoord) {
            float2 normCoord = fragCoord / max(uSize, float2(1.0));
            float aspect = uSize.y / max(uSize.x, 1.0);
            float2 squareUv = float2(normCoord.x, (normCoord.y - 0.5) * aspect + 0.5);

            float s = uStyle.w;
            float twistAmt = uStyle.z;
            float3 c125 = layerSample(squareUv, 1.25, float2(-0.04, 0.03), 0.32 + s, twistAmt);
            float3 c080 = layerSample(squareUv, 0.80, float2(0.18, 0.22), -0.48 + s * 0.5, -twistAmt * 0.9);
            float3 c050 = layerSample(squareUv, 0.50, float2(-0.22, -0.18), 0.85, twistAmt * 0.75);
            float3 c025 = layerSample(squareUv, 0.25, float2(0.20, -0.24), -1.10, -twistAmt * 0.65);

            float3 blended = c125 * 0.34 + c080 * 0.28 + c050 * 0.22 + c025 * 0.16;
            float lum = dot(blended, kAmbLuma);
            float3 vivid = clamp(lum + (blended - lum) * uStyle.x, 0.0, 1.0) * uStyle.y;
            return half4(vivid, 1.0);
        }
    """

    /**
     * Rounded-rectangle distance-field feather mask (`25%..33%` smoothstep per side) dissolving the
     * cover artwork invisibly into its static ambient backdrop (`ambient-artwork/SKILL.md`).
     */
    const val FEATHER_COVER_AGSL: String = """
        uniform shader uScene;
        uniform float2 uSize;
        uniform float4 uFeather; // x: cornerRadiusPx, y: featherPx

        $SHARED_MATERIAL_HELPERS

        half4 main(float2 fragCoord) {
            float2 safePos = clamp(fragCoord, float2(0.5), max(uSize - float2(0.5), float2(0.5)));
            half4 srcCol = uScene.eval(safePos);
            float4 boxCfg = float4(uSize * 0.5, uSize * 0.5);
            float distInside = -roundBox(fragCoord, boxCfg, uFeather.x);
            float edgeAlpha = smoothstep(0.0, max(uFeather.y, 1.0), distInside);
            return half4(srcCol.rgb * edgeAlpha, srcCol.a * edgeAlpha);
        }
    """

    /**
     * Animated 3-colour 3D displaced plane Halo (`§6` + `shadergradient/SKILL.md` + `KNOWN-BUGS §6`).
     * Exact user parameters: plane, #ff5005/#dbba95/#d0bce1, uStrength 2.4, uDensity 0.5,
     * brightness 1.3 (+<=8% bass), uSpeed 0.2, range 0..20, distance 1.96, azimuth 180, polar 90,
     * pos (-1.4,0,0), rot (0,10,50), FOV 90, perceptual Oklab mixing, 4-octave FBM + domain warp.
     */
    const val HALO_AGSL: String = """
        uniform shader uBase;
        uniform float2 uSize;
        uniform float4 uColor0;  // #ff5005
        uniform float4 uColor1;  // #dbba95
        uniform float4 uColor2;  // #d0bce1
        uniform float4 uParams;  // x: uStrength (2.4), y: uDensity (0.5), z: phase (0..20), w: uSpeed (0.2)
        uniform float4 uView;    // x: distance (1.96), y: fovRad (1.5708), z: posX (-1.4), w: rotZRad (0.8727)
        uniform float4 uLight;   // x: brightness (1.3 * bassBoost), y: grainAmt, z: envAmt, w: bassLift

        float hash31(float3 p) {
            p = fract(p * 0.1031);
            p += dot(p, p.yzx + 33.33);
            return fract((p.x + p.y) * p.z);
        }

        float noise3d(float3 p) {
            float3 cell = floor(p);
            float3 f = fract(p);
            float3 u = f * f * (3.0 - 2.0 * f);

            float n000 = hash31(cell + float3(0.0, 0.0, 0.0));
            float n100 = hash31(cell + float3(1.0, 0.0, 0.0));
            float n010 = hash31(cell + float3(0.0, 1.0, 0.0));
            float n110 = hash31(cell + float3(1.0, 1.0, 0.0));
            float n001 = hash31(cell + float3(0.0, 0.0, 1.0));
            float n101 = hash31(cell + float3(1.0, 0.0, 1.0));
            float n011 = hash31(cell + float3(0.0, 1.0, 1.0));
            float n111 = hash31(cell + float3(1.0, 1.0, 1.0));

            float nx00 = mix(n000, n100, u.x);
            float nx10 = mix(n010, n110, u.x);
            float nx01 = mix(n001, n101, u.x);
            float nx11 = mix(n011, n111, u.x);
            float nxy0 = mix(nx00, nx10, u.y);
            float nxy1 = mix(nx01, nx11, u.y);
            return mix(nxy0, nxy1, u.z);
        }

        float fbm4(float3 p) {
            float val = 0.0;
            float amp = 0.5;
            float3 cur = p;
            for (int oct = 0; oct < 4; oct++) {
                val += amp * noise3d(cur);
                cur = cur * 2.02 + float3(17.1, 31.7, 11.3);
                amp *= 0.5;
            }
            return val;
        }

        float haloHeight(float2 planeP, float tVal, float densityVal, float strengthVal) {
            float3 coord = float3(planeP * densityVal, tVal);
            float wx = fbm4(coord + float3(0.0, 0.0, tVal * 0.25));
            float wy = fbm4(coord + float3(5.2, 1.3, -tVal * 0.20));
            float3 warped = coord + float3(wx - 0.5, wy - 0.5, 0.0) * 1.35;
            float h = fbm4(warped);
            return h * strengthVal;
        }

        float3 srgbToLin(float3 c) {
            return pow(clamp(c, 0.0, 1.0), float3(2.2));
        }

        float3 linToSrgb(float3 c) {
            return pow(clamp(c, 0.0, 1.0), float3(1.0 / 2.2));
        }

        float cbrtApprox(float v) {
            return v >= 0.0 ? pow(max(v, 1e-6), 1.0 / 3.0) : -pow(max(-v, 1e-6), 1.0 / 3.0);
        }

        float3 linToOklab(float3 c) {
            float l = 0.41222147 * c.r + 0.53633254 * c.g + 0.05144599 * c.b;
            float m = 0.21190350 * c.r + 0.68069955 * c.g + 0.10739696 * c.b;
            float s = 0.08830246 * c.r + 0.28171884 * c.g + 0.62997870 * c.b;
            float ls = cbrtApprox(l);
            float ms = cbrtApprox(m);
            float ss = cbrtApprox(s);
            return float3(
                0.21045426 * ls + 0.79361779 * ms - 0.00407205 * ss,
                1.97799850 * ls - 2.42859220 * ms + 0.45059371 * ss,
                0.02590404 * ls + 0.78277177 * ms - 0.80867577 * ss
            );
        }

        float3 oklabToLin(float3 lab) {
            float ls = lab.x + 0.39633778 * lab.y + 0.21580376 * lab.z;
            float ms = lab.x - 0.10556135 * lab.y - 0.06385417 * lab.z;
            float ss = lab.x - 0.08948418 * lab.y - 1.29148555 * lab.z;
            float l = ls * ls * ls;
            float m = ms * ms * ms;
            float s = ss * ss * ss;
            return float3(
                4.07674166 * l - 3.30771159 * m + 0.23096993 * s,
                -1.26843800 * l + 2.60975740 * m - 0.34131940 * s,
                -0.00419609 * l - 0.70341861 * m + 1.70761470 * s
            );
        }

        half4 main(float2 fragCoord) {
            half4 baseRef = uBase.eval(float2(0.5));
            float2 safeSize = max(uSize, float2(1.0));
            float2 ndc = (fragCoord / safeSize) * 2.0 - 1.0;
            float aspect = safeSize.x / safeSize.y;
            float tanHalfFov = tan(uView.y * 0.5); // FOV 90 deg -> 1.0

            // Camera (distance 1.96, azimuth 180, polar 90), object pos (-1.4,0,0), rot (0, 10deg, 50deg)
            float2 viewRay = float2(ndc.x * aspect, ndc.y) * tanHalfFov * (uView.x * 0.65);
            float2 shifted = viewRay - float2(uView.z * 0.38, 0.0);
            float cz = cos(uView.w);
            float sz = sin(uView.w);
            float2 planeCoord = float2(
                shifted.x * cz - shifted.y * sz,
                (shifted.x * sz + shifted.y * cz) * cos(0.1745) // 10 deg y-tilt projection
            );

            float tLoop = sin(uParams.z * 0.31415926) * 2.4 + uParams.z * uParams.w * 0.35;
            float strengthVal = uParams.x + uLight.w * 0.25;
            float densityVal = uParams.y;

            float h0 = haloHeight(planeCoord, tLoop, densityVal, strengthVal);
            float eps = 0.035;
            float hx = haloHeight(planeCoord + float2(eps, 0.0), tLoop, densityVal, strengthVal);
            float hy = haloHeight(planeCoord + float2(0.0, eps), tLoop, densityVal, strengthVal);

            float3 surfNrm = normalize(float3(-(hx - h0) / eps * 0.22, -(hy - h0) / eps * 0.22, 1.0));
            float3 keyLight = normalize(float3(-0.45, -0.55, 0.72));
            float sheen = clamp(dot(surfNrm, keyLight) * 0.5 + 0.5, 0.0, 1.0);

            // Broad perceptual Oklab stops across height + diagonal plane orientation
            float bandVal = clamp((h0 / max(strengthVal, 0.1)) * 0.85 + 0.18 * (planeCoord.x - planeCoord.y * 0.5), 0.0, 1.0);
            float w1 = smoothstep(0.10, 0.62, bandVal);
            float w2 = smoothstep(0.46, 0.94, bandVal);

            float3 lab0 = linToOklab(srgbToLin(uColor0.rgb));
            float3 lab1 = linToOklab(srgbToLin(uColor1.rgb));
            float3 lab2 = linToOklab(srgbToLin(uColor2.rgb));
            float3 mixLab = mix(mix(lab0, lab1, w1), lab2, w2);
            float3 colLin = max(oklabToLin(mixLab), float3(0.0));

            // Gentle 3D environment dome & soft specular highlight (no harsh white clipping)
            float envTerm = uLight.z * (0.45 + 0.55 * sheen);
            float gain = mix(0.68, 1.14, sheen) * uLight.x + envTerm * 0.12;
            colLin *= gain;

            // Soft vignette + subtle non-shimmering film grain
            float distCenter = length(ndc * float2(0.75, 0.62));
            float softEdge = 1.0 - 0.34 * smoothstep(0.35, 1.18, distCenter);
            colLin *= softEdge;

            // Tone-curve soft compression preventing RGB saturation clipping at brightness 1.3+
            colLin = colLin / (1.0 + 0.28 * colLin);
            float3 outSrgb = linToSrgb(colLin);

            float grainSeed = dot(floor(fragCoord * 0.75), float2(12.9898, 78.233));
            float grain = (fract(sin(grainSeed) * 43758.5453) - 0.5) * uLight.y;
            outSrgb = clamp(outSrgb + grain, 0.0, 1.0);

            return half4(outSrgb + float3(baseRef.a * 0.0), 1.0);
        }
    """

    val allShaders: Map<String, String> = mapOf(
        "PLATTER_AGSL" to PLATTER_AGSL,
        "LENS_AGSL" to LENS_AGSL,
        "GLASS_BUTTON_AGSL" to GLASS_BUTTON_AGSL,
        "COVER_AMBIENT_AGSL" to COVER_AMBIENT_AGSL,
        "FEATHER_COVER_AGSL" to FEATHER_COVER_AGSL,
        "HALO_AGSL" to HALO_AGSL,
    )
}
