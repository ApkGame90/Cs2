package com.example.game.engine

import android.opengl.GLES30
import android.util.Log

class ShaderProgram(vertexSource: String, fragmentSource: String) {
    val programId: Int

    init {
        val vs = compile(GLES30.GL_VERTEX_SHADER, vertexSource)
        val fs = compile(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
        programId = GLES30.glCreateProgram()
        GLES30.glAttachShader(programId, vs)
        GLES30.glAttachShader(programId, fs)
        GLES30.glLinkProgram(programId)

        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(programId, GLES30.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(programId)
            GLES30.glDeleteProgram(programId)
            throw RuntimeException("Shader link error: $log")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
    }

    fun use() = GLES30.glUseProgram(programId)

    fun uniform(name: String): Int = GLES30.glGetUniformLocation(programId, name)

    fun release() {
        GLES30.glDeleteProgram(programId)
    }

    private fun compile(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            Log.e("ShaderProgram", "Compile error: $log")
            GLES30.glDeleteShader(shader)
            throw RuntimeException("Shader compile error: $log")
        }
        return shader
    }

    companion object {
        const val WORLD_VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aTexCoord;
layout(location = 3) in vec4 aColor;

uniform mat4 uMVP;
uniform mat4 uModel;

out vec3 vWorldPos;
out vec3 vNormal;
out vec2 vTexCoord;
out vec4 vColor;

void main() {
    vec4 worldPos = uModel * vec4(aPos, 1.0);
    vWorldPos = worldPos.xyz;
    vNormal = mat3(uModel) * aNormal;
    vTexCoord = aTexCoord;
    vColor = aColor;
    gl_Position = uMVP * vec4(aPos, 1.0);
}
"""

        const val SKINNED_VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aTexCoord;
layout(location = 3) in vec4 aColor;
layout(location = 4) in vec4 aJoints;
layout(location = 5) in vec4 aWeights;

uniform mat4 uMVP;
uniform mat4 uModel;
uniform mat4 uBones[24];

out vec3 vWorldPos;
out vec3 vNormal;
out vec2 vTexCoord;
out vec4 vColor;

void main() {
    vec4 w = aWeights;
    float wSum = w.x + w.y + w.z + w.w;
    if (wSum > 0.0001) {
        w /= wSum;
    } else {
        w = vec4(1.0, 0.0, 0.0, 0.0);
    }

    int j0 = clamp(int(aJoints.x + 0.5), 0, 23);
    int j1 = clamp(int(aJoints.y + 0.5), 0, 23);
    int j2 = clamp(int(aJoints.z + 0.5), 0, 23);
    int j3 = clamp(int(aJoints.w + 0.5), 0, 23);

    mat4 skinMat = uBones[j0] * w.x + uBones[j1] * w.y + uBones[j2] * w.z + uBones[j3] * w.w;
    vec4 localPos = skinMat * vec4(aPos, 1.0);
    vec3 localNormal = normalize(mat3(skinMat) * aNormal);

    vec4 worldPos = uModel * localPos;
    vWorldPos = worldPos.xyz;
    vNormal = mat3(uModel) * localNormal;
    vTexCoord = aTexCoord;
    vColor = aColor;
    gl_Position = uMVP * localPos;
}
"""

        const val WORLD_FRAGMENT_SHADER = """#version 300 es
precision mediump float;

in vec3 vWorldPos;
in vec3 vNormal;
in vec2 vTexCoord;
in vec4 vColor;

uniform sampler2D uTexture;
uniform float uUseTexture;
uniform vec3 uCamPos;
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform vec3 uTint;
uniform float uMetallic;
uniform float uFogDensity;
uniform vec3 uFogColor;
uniform float uEnableSpec;
uniform float uEnableDynLight;
uniform vec3 uDynLightPos;
uniform vec3 uDynLightColor;
uniform float uDynLightRadius;
uniform float uEmissive;
uniform float uAlphaCutoff;

out vec4 fragColor;

void main() {
    vec3 N = normalize(vNormal);
    vec3 V = normalize(uCamPos - vWorldPos);
    vec3 L = normalize(uSunDir);

    vec4 texCol = mix(vec4(1.0), texture(uTexture, vTexCoord), uUseTexture);
    float outAlpha = vColor.a * texCol.a;
    if (uAlphaCutoff > 0.0 && outAlpha < uAlphaCutoff) discard;
    vec3 baseColor = texCol.rgb * vColor.rgb * uTint;

    // Hemisphere desert lighting (warm sunlit sky + dusty bounce)
    float hemi = N.y * 0.5 + 0.5;
    vec3 ambient = mix(vec3(0.32, 0.25, 0.19), vec3(0.50, 0.54, 0.62), hemi);

    // Directional sun diffuse with subtle wrap for realistic bounce
    float diff = max(dot(N, L), 0.0);
    float wrap = max((dot(N, L) + 0.28) / 1.28, 0.0);
    vec3 diffuse = uSunColor * mix(wrap * 0.35, diff, 0.78);

    // PBR-inspired specular & Fresnel rim
    vec3 spec = vec3(0.0);
    if (uEnableSpec > 0.5) {
        vec3 H = normalize(L + V);
        float shininess = mix(18.0, 96.0, uMetallic);
        float s = pow(max(dot(N, H), 0.0001), shininess) * mix(0.14, 0.75, uMetallic);
        float fresnel = pow(max(1.0 - max(dot(N, V), 0.0), 0.0001), 3.0) * mix(0.06, 0.32, uMetallic);
        spec = uSunColor * s + vec3(0.75, 0.82, 0.95) * fresnel;
    }

    // Dynamic point light (muzzle flash / explosions / bomb glow)
    vec3 dyn = vec3(0.0);
    if (uEnableDynLight > 0.5 && uDynLightRadius > 0.1) {
        vec3 toLight = uDynLightPos - vWorldPos;
        float dist = length(toLight);
        float atten = clamp(1.0 - dist / uDynLightRadius, 0.0, 1.0);
        atten = atten * atten;
        float ndl = max(dot(N, normalize(toLight)), 0.15);
        dyn = uDynLightColor * ndl * atten * 2.2;
    }

    vec3 lit = baseColor * (ambient * 0.78 + diffuse * 0.92 + dyn + vec3(uEmissive)) + spec;

    // Slight warm tonemap/contrast boost
    lit = lit / (lit + vec3(0.85)) * 1.48;

    // Desert atmospheric haze fog
    float fogDist = length(uCamPos - vWorldPos);
    float fogFactor = clamp(1.0 - exp(-uFogDensity * fogDist * fogDist * 0.045), 0.0, 0.88);
    vec3 finalRgb = mix(lit, uFogColor, fogFactor);

    fragColor = vec4(finalRgb, vColor.a * texCol.a);
}
"""

        const val SKY_VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec3 aPos;
uniform mat4 uVP;
out vec3 vDir;
void main() {
    vDir = aPos;
    vec4 pos = uVP * vec4(aPos, 1.0);
    gl_Position = pos.xyww;
}
"""

        const val SKY_FRAGMENT_SHADER = """#version 300 es
precision mediump float;
in vec3 vDir;
uniform vec3 uSunDir;
out vec4 fragColor;
void main() {
    vec3 d = normalize(vDir);
    float h = clamp(d.y, 0.0, 1.0);
    vec3 zenith = vec3(0.18, 0.42, 0.76);
    vec3 midSky = vec3(0.49, 0.67, 0.86);
    vec3 horizon = vec3(0.88, 0.79, 0.66);
    vec3 ground = vec3(0.66, 0.56, 0.43);

    vec3 col = mix(horizon, midSky, smoothstep(0.0, 0.28, h));
    col = mix(col, zenith, smoothstep(0.25, 0.85, h));
    if (d.y < 0.0) {
        col = mix(horizon, ground, clamp(-d.y * 4.0, 0.0, 1.0));
    }

    // Glowing desert sun disk & halo
    float sunAmt = max(dot(d, normalize(uSunDir)), 0.0001);
    col += vec3(1.0, 0.84, 0.52) * pow(sunAmt, 14.0) * 0.45;
    col += vec3(1.0, 0.96, 0.85) * smoothstep(0.996, 0.9992, sunAmt) * 1.4;

    fragColor = vec4(col, 1.0);
}
"""

        const val PARTICLE_VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec4 aColor;
layout(location = 2) in float aSize;

uniform mat4 uVP;
uniform float uScreenScale;

out vec4 vColor;

void main() {
    vColor = aColor;
    vec4 clip = uVP * vec4(aPos, 1.0);
    gl_Position = clip;
    gl_PointSize = clamp((aSize * uScreenScale) / max(clip.w, 0.4), 2.0, 160.0);
}
"""

        const val PARTICLE_FRAGMENT_SHADER = """#version 300 es
precision mediump float;
in vec4 vColor;
out vec4 fragColor;
void main() {
    vec2 c = gl_PointCoord - vec2(0.5);
    float r = length(c) * 2.0;
    if (r > 1.0) discard;
    float alpha = (1.0 - r * r) * vColor.a;
    fragColor = vec4(vColor.rgb, alpha);
}
"""

        const val LINE_VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec4 aColor;
uniform mat4 uVP;
out vec4 vColor;
void main() {
    vColor = aColor;
    gl_Position = uVP * vec4(aPos, 1.0);
}
"""

        const val LINE_FRAGMENT_SHADER = """#version 300 es
precision mediump float;
in vec4 vColor;
out vec4 fragColor;
void main() {
    fragColor = vColor;
}
"""
    }
}
