package com.example.engine3d

import android.opengl.GLES30
import android.util.Log

object ClimbingShaders {
    private const val TAG = "ClimbingShaders"

    // --- 1. Fast Photorealistic 3D Rock Cliff Shader (3-4 texture fetches per pixel!) ---
    // Uses smooth macro vertex normals (physics polygons stay hidden) + real route rock photos
    // (Bilder 2-6) + zero-cost hardware dFdx/dFdy luminance relief bump + coastal wet splash zone.
    const val ROCK_VERTEX = """#version 300 es
        layout(location = 0) in vec3 aPos;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec2 aUv;

        uniform mat4 uMVP;
        uniform mat4 uModel;

        out vec3 vWorldPos;
        out vec3 vWorldNormal;
        out vec2 vUv;

        void main() {
            vec4 world = uModel * vec4(aPos, 1.0);
            vWorldPos = world.xyz;
            vWorldNormal = normalize(mat3(uModel) * aNormal);
            vUv = aUv;
            gl_Position = uMVP * vec4(aPos, 1.0);
        }
    """

    const val ROCK_FRAGMENT = """#version 300 es
        precision mediump float;

        in vec3 vWorldPos;
        in vec3 vWorldNormal;
        in vec2 vUv;

        uniform sampler2D uRockTex;       // Primary route photo rock texture (Bilder 2-6)
        uniform sampler2D uRockMixTex;    // Secondary photo rock texture (coastal splash base)
        uniform sampler2D uGripTex;       // R=grip, G=chalk, B=edge curvature
        uniform vec3 uCamPos;
        uniform vec3 uSunDir;
        uniform vec3 uClimberTorso;
        uniform vec3 uClimberLH;
        uniform vec3 uClimberRH;
        uniform float uHeatmapAlpha;
        uniform float uBrushActive;
        uniform vec3 uBrushPos;
        uniform float uBrushRadius;
        uniform vec3 uBrushColor;
        uniform float uAimActive;
        uniform vec3 uAimPos;
        uniform float uAimGrip;
        uniform float uTexTileScale;
        uniform float uWetBaseHeight;
        uniform float uWetness;
        uniform float uBumpStrength;
        uniform vec3 uRockTint;

        out vec4 fragColor;

        float luma(vec3 c) {
            return dot(c, vec3(0.299, 0.587, 0.114));
        }

        void main() {
            vec3 geomN = normalize(vWorldNormal);
            vec2 uvXY = vWorldPos.xy * uTexTileScale;
            // Fast 1-fetch primary photo sample; only add 1 top-ledge blend fetch on flatter ledges/roofs
            vec3 primaryPhoto = texture(uRockTex, uvXY).rgb;
            if (abs(geomN.y) > 0.45) {
                vec3 topSample = texture(uRockTex, vWorldPos.xz * uTexTileScale).rgb;
                primaryPhoto = mix(primaryPhoto, topSample, clamp((abs(geomN.y) - 0.45) * 1.8, 0.0, 0.85));
            }

            // Coastal splash-zone blend (only executes texture read on coastal routes!)
            float wetZone = 0.0;
            vec3 baseRock = primaryPhoto;
            if (uWetBaseHeight > 0.01) {
                float waveNoise = sin(vWorldPos.x * 1.4) * 0.14;
                wetZone = 1.0 - smoothstep(uWetBaseHeight * 0.45 + waveNoise, uWetBaseHeight + waveNoise, vWorldPos.y);
                if (wetZone > 0.01) {
                    vec3 wetPhoto = texture(uRockMixTex, uvXY * 1.15).rgb;
                    baseRock = mix(primaryPhoto, wetPhoto, wetZone * 0.78);
                }
            }
            baseRock *= uRockTint;

            float rockLum = luma(baseRock);
            float localWet = clamp(max(uWetness, wetZone * 0.90), 0.0, 1.0);
            if (localWet > 0.02) {
                baseRock = mix(vec3(rockLum), baseRock, 1.16) * mix(1.0, 0.64, localWet);
            }

            // Zero-extra-fetch crisp photographic micro-relief bump using screen-space luminance derivatives!
            float bScale = uBumpStrength * 0.14;
            vec3 dPosX = dFdx(vWorldPos);
            vec3 dPosY = dFdy(vWorldPos);
            float dLumX = dFdx(rockLum);
            float dLumY = dFdy(rockLum);
            vec3 bumpGrad = (dPosX * dLumX + dPosY * dLumY);
            float gLen = length(bumpGrad);
            vec3 N = gLen > 1e-5
                ? normalize(geomN - (bumpGrad / max(gLen, 0.015)) * clamp(gLen * bScale * 18.0, 0.0, 0.48))
                : geomN;

            // Live grip / chalk / edge curvature / baked directional cast shadow map
            vec4 gSample = texture(uGripTex, clamp(vUv, 0.0, 1.0));
            float grip = gSample.r;
            float chalk = gSample.g;
            float curv = (gSample.b - 0.5) * 2.0;
            float castShadow = gSample.a;

            vec3 L = normalize(uSunDir);
            vec3 V = normalize(uCamPos - vWorldPos);
            vec3 H = normalize(L + V);

            // Crevice, undercut & overhang AO (sharply defines protruding ledges vs recessed rock!)
            float pocketAO = smoothstep(0.06, 0.58, rockLum) * 0.34 + 0.66;
            float overhangAO = smoothstep(-0.78, 0.42, geomN.y) * 0.44 + 0.56;
            float crackAO = clamp(0.88 + curv * 0.24, 0.66, 1.14);
            float ao = pocketAO * overhangAO * crackAO;

            // Subtle realistic magnesia chalk on grabbed ledges
            float chalkAmt = clamp(chalk * 0.58, 0.0, 0.50) * (1.0 - localWet * 0.65);
            vec3 albedo = mix(baseRock, vec3(0.94, 0.93, 0.90), chalkAmt);

            if (uHeatmapAlpha > 0.005) {
                vec3 lowCol = vec3(0.72, 0.20, 0.18);
                vec3 midCol = vec3(0.88, 0.66, 0.22);
                vec3 highCol = vec3(0.16, 0.74, 0.46);
                vec3 heat = grip < 0.55
                    ? mix(lowCol, midCol, clamp((grip - 0.18) / 0.37, 0.0, 1.0))
                    : mix(midCol, highCol, clamp((grip - 0.55) / 0.35, 0.0, 1.0));
                albedo = mix(albedo, heat, uHeatmapAlpha * 0.58);
            }

            // Climber contact shadow on rock face
            float dTorso = length((vWorldPos.xy - (uClimberTorso.xy + vec2(0.18, -0.16))) * vec2(1.0, 0.72));
            float dLH = length(vWorldPos.xy - (uClimberLH.xy + vec2(0.08, -0.07)));
            float dRH = length(vWorldPos.xy - (uClimberRH.xy + vec2(0.08, -0.07)));
            float shadow = smoothstep(0.18, 0.76, dTorso) * smoothstep(0.06, 0.28, dLH) * smoothstep(0.06, 0.28, dRH);
            float climberShadow = mix(0.56, 1.0, shadow);

            float totalSunShadow = climberShadow * castShadow;
            float NdotL = max(dot(N, L), 0.0);
            float wrapDiff = clamp((dot(N, L) + 0.10) / 1.10, 0.0, 1.0);
            vec3 sunColor = vec3(1.30, 1.18, 0.98);
            vec3 hemiAmb = mix(vec3(0.20, 0.24, 0.32), vec3(0.42, 0.54, 0.72), geomN.y * 0.5 + 0.5);

            // Warm top-rim catchlight along convex grabbable edges & ledges so they read immediately in 3D
            float ledgeMask = smoothstep(0.06, 0.42, geomN.y) * smoothstep(0.04, 0.36, curv + 0.18);
            vec3 edgeCatch = vec3(1.12, 0.98, 0.80) * ledgeMask * 0.22 * totalSunShadow;

            float specPow = mix(18.0, 64.0, localWet);
            float specStr = mix(0.05, 0.36, localWet);
            float spec = pow(max(dot(N, H), 1e-4), specPow) * specStr * NdotL * totalSunShadow;

            vec3 lit = albedo * (hemiAmb * ao + sunColor * mix(NdotL, wrapDiff, 0.22) * 0.96 * totalSunShadow * ao + edgeCatch) + sunColor * spec;

            if (uBrushActive > 0.5) {
                float dB = length(vWorldPos.xy - uBrushPos.xy);
                float ring = smoothstep(uBrushRadius - 0.045, uBrushRadius - 0.01, dB) *
                             (1.0 - smoothstep(uBrushRadius - 0.005, uBrushRadius + 0.025, dB));
                lit = mix(lit, uBrushColor, clamp(ring * 0.95 + (1.0 - smoothstep(0.0, uBrushRadius, dB)) * 0.15, 0.0, 0.92));
            }

            if (uAimActive > 0.5) {
                float dA = length(vWorldPos.xy - uAimPos.xy);
                float ring = smoothstep(0.13, 0.155, dA) * (1.0 - smoothstep(0.155, 0.185, dA));
                float dotC = 1.0 - smoothstep(0.02, 0.04, dA);
                vec3 aimCol = uAimGrip >= 0.72
                    ? vec3(0.22, 0.88, 0.54)
                    : (uAimGrip >= 0.48 ? vec3(0.96, 0.76, 0.24) : vec3(0.94, 0.32, 0.28));
                lit = mix(lit, aimCol, clamp(ring * 0.95 + dotC * 0.85, 0.0, 1.0));
            }

            float dist = length(uCamPos - vWorldPos);
            float fog = smoothstep(18.0, 46.0, dist);
            vec3 finalColor = mix(lit, vec3(0.62, 0.79, 0.94), fog * 0.48);
            finalColor = (finalColor * (2.51 * finalColor + 0.03)) / (finalColor * (2.43 * finalColor + 0.59) + 0.14);
            fragColor = vec4(clamp(finalColor, 0.0, 1.0), 1.0);
        }
    """

    // --- 2. Fast Smooth Lit Mesh Shader (Characters, Holds, Hardware, Scenery) ---
    const val SOLID_VERTEX = """#version 300 es
        layout(location = 0) in vec3 aPos;
        layout(location = 1) in vec3 aNormal;
        layout(location = 2) in vec2 aUv;

        uniform mat4 uMVP;
        uniform mat4 uModel;

        out vec3 vWorldPos;
        out vec3 vWorldNormal;
        out vec2 vUv;

        void main() {
            vec4 w = uModel * vec4(aPos, 1.0);
            vWorldPos = w.xyz;
            vWorldNormal = normalize(mat3(uModel) * aNormal);
            vUv = aUv;
            gl_Position = uMVP * vec4(aPos, 1.0);
        }
    """

    const val SOLID_FRAGMENT = """#version 300 es
        precision mediump float;

        in vec3 vWorldPos;
        in vec3 vWorldNormal;
        in vec2 vUv;

        uniform vec3 uColor;
        uniform vec3 uCamPos;
        uniform vec3 uSunDir;
        uniform float uRoughness;
        uniform float uAlpha;
        uniform sampler2D uTex;
        uniform float uUseTex;      // 0 = untextured, 1 = triplanar world-space, 2 = mesh UV
        uniform float uTexScale;
        uniform float uTexStrength;

        out vec4 fragColor;

        void main() {
            vec3 N = normalize(vWorldNormal);
            vec3 V = normalize(uCamPos - vWorldPos);
            vec3 L = normalize(uSunDir);
            vec3 H = normalize(L + V);

            vec3 albedo = uColor;
            if (uUseTex > 0.5) {
                vec3 texCol;
                if (uUseTex > 1.5) {
                    texCol = texture(uTex, vUv * uTexScale).rgb;
                    albedo = mix(uColor, texCol, uTexStrength);
                } else {
                    vec3 an = abs(N);
                    vec2 uvProj = an.y > 0.65
                        ? vWorldPos.xz
                        : (an.x > 0.65 ? vWorldPos.zy : vWorldPos.xy);
                    texCol = texture(uTex, uvProj * uTexScale).rgb;
                    albedo = mix(uColor, uColor * (0.48 + texCol * 0.85), uTexStrength);
                }
            }

            float rawNdotL = dot(N, L);
            float NdotL = max(rawNdotL, 0.0);
            float wrapDiff = clamp((rawNdotL + 0.16) / 1.16, 0.0, 1.0);
            vec3 hemi = mix(vec3(0.32, 0.29, 0.26), vec3(0.46, 0.56, 0.68), N.y * 0.5 + 0.5);
            vec3 sun = vec3(1.14, 1.06, 0.96);

            float specPow = mix(84.0, 8.0, clamp(uRoughness, 0.0, 1.0));
            float specStr = mix(0.72, 0.02, clamp(uRoughness, 0.0, 1.0));
            float spec = pow(max(dot(N, H), 1e-4), specPow) * specStr * NdotL;
            float rim = pow(max(1.0 - max(dot(N, V), 0.0), 1e-4), 3.4) * mix(0.28, 0.08, clamp(uRoughness, 0.0, 1.0));

            vec3 col = albedo * (hemi * 0.94 + sun * mix(NdotL, wrapDiff, 0.28) * 0.88)
                + sun * spec
                + vec3(0.84, 0.91, 0.98) * rim;

            float dist = length(uCamPos - vWorldPos);
            float fog = smoothstep(20.0, 56.0, dist);
            col = mix(col, vec3(0.62, 0.79, 0.94), fog * 0.52);

            col = (col * (2.51 * col + 0.03)) / (col * (2.43 * col + 0.59) + 0.14);
            fragColor = vec4(clamp(col, 0.0, 1.0), uAlpha);
        }
    """

    // --- 3. Blazing-Fast Analytical Daylight Sky Dome (zero heavy per-pixel FBM loops!) ---
    const val SKY_VERTEX = """#version 300 es
        const vec2 VERTS[3] = vec2[3](
            vec2(-1.0, -1.0),
            vec2( 3.0, -1.0),
            vec2(-1.0,  3.0)
        );
        out vec2 vScreen;
        void main() {
            vec2 p = VERTS[gl_VertexID];
            vScreen = p * 0.5 + 0.5;
            gl_Position = vec4(p, 0.999, 1.0);
        }
    """

    const val SKY_FRAGMENT = """#version 300 es
        precision mediump float;
        in vec2 vScreen;
        out vec4 fragColor;

        void main() {
            vec3 zenith = vec3(0.16, 0.45, 0.82);
            vec3 mid = vec3(0.36, 0.65, 0.92);
            vec3 horizon = vec3(0.76, 0.88, 0.96);
            float y = clamp(vScreen.y, 0.0, 1.0);
            vec3 sky = y > 0.46
                ? mix(mid, zenith, (y - 0.46) / 0.54)
                : mix(horizon, mid, y / 0.46);

            // Fast soft sunlit cirrus bands (2 sin waves instead of 4-octave FBM -> 10x faster!)
            float w1 = sin(vScreen.x * 7.2 + sin(y * 14.0) * 0.6) * sin((y - 0.58) * 9.0);
            float w2 = sin(vScreen.x * 13.5 - 1.4) * sin((y - 0.70) * 14.0);
            float cloudMask = smoothstep(0.28, 0.86, w1 * 0.65 + w2 * 0.42) * smoothstep(0.40, 0.58, y);
            sky = mix(sky, vec3(0.97, 0.97, 0.95), cloudMask * 0.36);

            float sunDist = length(vScreen - vec2(0.80, 0.82));
            sky += vec3(1.0, 0.95, 0.84) * exp(-sunDist * sunDist * 24.0) * 0.30;
            sky += vec3(1.0, 0.98, 0.92) * smoothstep(0.055, 0.014, sunDist) * 0.40;
            fragColor = vec4(sky, 1.0);
        }
    """

    fun linkProgram(vertSrc: String, fragSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Program link error: ${GLES30.glGetProgramInfoLog(prog)}")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type)
        GLES30.glShaderSource(s, src)
        GLES30.glCompileShader(s)
        val status = IntArray(1)
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Shader compile error: ${GLES30.glGetShaderInfoLog(s)}")
        }
        return s
    }
}
