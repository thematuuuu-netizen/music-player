package com.spike.glass.design.glass

/**
 * AGSL 1.0 source strings for Android API 33+ `RuntimeShader`; construction and hardware gating
 * are centralized in the app's `HardwareShaderHost`.
 *
 * Interactive glass material uses real `QWEA0/Liquid-Glass-Android` (`GlassMaterial.REGULAR` /
 * `GlassMaterial.CLEAR`), and artwork backgrounds use static cover-palette gradients. App-owned
 * shaders here are the animated coverless/lyrics Halo and the interaction-only press ripple overlay.
 */
object AgslShaders {

    /** Exact PrismalAGSL `press_ripple.agsl` shader, pinned at master commit `8f9d116`. */
    const val PRESS_RIPPLE_AGSL: String = """
        uniform float2 size;
        layout(color) uniform half4 color;
        uniform float radius;
        uniform float2 position;

        half4 main(float2 coord) {
            float dist = distance(coord, position);
            float intensity = smoothstep(radius, radius * 0.5, dist);
            return color * intensity;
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
            float tanHalfFov = tan(uView.y * 0.5);

            float2 viewRay = float2(ndc.x * aspect, ndc.y) * tanHalfFov * (uView.x * 0.65);
            float2 shifted = viewRay - float2(uView.z * 0.38, 0.0);
            float cz = cos(uView.w);
            float sz = sin(uView.w);
            float2 planeCoord = float2(
                shifted.x * cz - shifted.y * sz,
                (shifted.x * sz + shifted.y * cz) * cos(0.1745)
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

            float bandVal = clamp((h0 / max(strengthVal, 0.1)) * 0.85 + 0.18 * (planeCoord.x - planeCoord.y * 0.5), 0.0, 1.0);
            float w1 = smoothstep(0.10, 0.62, bandVal);
            float w2 = smoothstep(0.46, 0.94, bandVal);

            float3 lab0 = linToOklab(srgbToLin(uColor0.rgb));
            float3 lab1 = linToOklab(srgbToLin(uColor1.rgb));
            float3 lab2 = linToOklab(srgbToLin(uColor2.rgb));
            float3 mixLab = mix(mix(lab0, lab1, w1), lab2, w2);
            float3 colLin = max(oklabToLin(mixLab), float3(0.0));

            float envTerm = uLight.z * (0.45 + 0.55 * sheen);
            float gain = mix(0.68, 1.14, sheen) * uLight.x + envTerm * 0.12;
            colLin *= gain;

            float distCenter = length(ndc * float2(0.75, 0.62));
            float softEdge = 1.0 - 0.34 * smoothstep(0.35, 1.18, distCenter);
            colLin *= softEdge;

            colLin = colLin / (1.0 + 0.28 * colLin);
            float3 outSrgb = linToSrgb(colLin);

            float grainSeed = dot(floor(fragCoord * 0.75), float2(12.9898, 78.233));
            float grain = (fract(sin(grainSeed) * 43758.5453) - 0.5) * uLight.y;
            outSrgb = clamp(outSrgb + grain, 0.0, 1.0);

            return half4(outSrgb + float3(baseRef.a * 0.0), 1.0);
        }
    """

    val allShaders: Map<String, String> = mapOf(
        "HALO_AGSL" to HALO_AGSL,
        "PRESS_RIPPLE_AGSL" to PRESS_RIPPLE_AGSL,
    )
}
