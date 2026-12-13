/*
 * Nitro Lap — 3D Sprint Racing Game
 * Copyright (C) 2026 Tamal Mitra
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.example.racing

import android.opengl.GLES30
import android.util.Log

/**
 * GLSL ES 3.00 shaders for Nitro Lap:
 * - Directional 2048px shadow pass (with optional alpha-cutout for foliage)
 * - Cook-Torrance GGX PBR + Sunset Sky IBL reflections + 4-tap PCF shadows
 * - ACES Filmic tone mapping & sRGB gamma encoding
 */
object RaceShaders {
  private const val TAG = "RaceShaders"

  fun linkProgram(vertSrc: String, fragSrc: String, label: String): Int {
    val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertSrc, "$label.vert")
    val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragSrc, "$label.frag")
    val prog = GLES30.glCreateProgram()
    GLES30.glAttachShader(prog, vs)
    GLES30.glAttachShader(prog, fs)
    GLES30.glLinkProgram(prog)
    val linked = IntArray(1)
    GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, linked, 0)
    if (linked[0] == 0) {
      val log = GLES30.glGetProgramInfoLog(prog)
      Log.e(TAG, "Program link failed ($label): $log")
      GLES30.glDeleteProgram(prog)
      error("GL program link failed ($label): $log")
    }
    GLES30.glDeleteShader(vs)
    GLES30.glDeleteShader(fs)
    return prog
  }

  private fun compileShader(type: Int, src: String, label: String): Int {
    val shader = GLES30.glCreateShader(type)
    GLES30.glShaderSource(shader, src)
    GLES30.glCompileShader(shader)
    val compiled = IntArray(1)
    GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
    if (compiled[0] == 0) {
      val log = GLES30.glGetShaderInfoLog(shader)
      Log.e(TAG, "Shader compile failed ($label): $log")
      GLES30.glDeleteShader(shader)
      error("GL shader compile failed ($label): $log")
    }
    return shader
  }

  private const val GLSL_COMMON_HELPERS = """
    vec3 acesToneMap(vec3 x) {
      const float a = 2.51;
      const float b = 0.03;
      const float c = 2.43;
      const float d = 0.59;
      const float e = 0.14;
      return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
    }

    vec3 sampleSkyEnv(vec3 dir, vec3 sunDir, float roughness) {
      vec3 d = normalize(dir);
      float h = clamp(d.y, -0.25, 1.0);
      vec3 groundBounce = vec3(0.16, 0.14, 0.13);
      vec3 horizon = vec3(1.15, 0.58, 0.28);
      vec3 midSky = vec3(0.20, 0.38, 0.68);
      vec3 zenith = vec3(0.05, 0.12, 0.28);
      vec3 sky = mix(horizon, midSky, smoothstep(0.0, 0.25, max(h, 0.0)));
      sky = mix(sky, zenith, smoothstep(0.22, 0.85, max(h, 0.0)));
      sky = mix(groundBounce, sky, smoothstep(-0.18, 0.06, h));
      float sunCos = max(dot(d, normalize(sunDir)), 0.0);
      float specExp = mix(96.0, 6.0, clamp(roughness, 0.0, 1.0));
      sky += vec3(1.5, 0.98, 0.62) * pow(sunCos, specExp) * (1.1 - 0.65 * roughness);
      return sky;
    }

    vec3 perturbNormal(vec3 N, vec3 pos, vec2 uv, vec3 mapN) {
      vec3 dp1 = dFdx(pos);
      vec3 dp2 = dFdy(pos);
      vec2 duv1 = dFdx(uv);
      vec2 duv2 = dFdy(uv);
      vec3 dp2perp = cross(dp2, N);
      vec3 dp1perp = cross(N, dp1);
      vec3 T = dp2perp * duv1.x + dp1perp * duv2.x;
      vec3 B = dp2perp * duv1.y + dp1perp * duv2.y;
      float invmax = inversesqrt(max(dot(T, T), dot(B, B)) + 1e-6);
      mat3 tbn = mat3(T * invmax, B * invmax, N);
      return normalize(tbn * mapN);
    }
  """

  private const val GLSL_SHADOW_FUNC = """
    float computeShadow(sampler2D shadowMap, vec4 lightSpacePos, vec3 n, vec3 sunDir) {
      vec3 proj = lightSpacePos.xyz / lightSpacePos.w;
      proj = proj * 0.5 + 0.5;
      if (proj.z > 1.0 || proj.x < 0.02 || proj.x > 0.98 || proj.y < 0.02 || proj.y > 0.98) {
        return 1.0;
      }
      float bias = max(0.0018 * (1.0 - max(dot(n, sunDir), 0.0)), 0.00055);
      vec2 texelSize = vec2(1.0 / 2048.0);
      float shadow = 0.0;
      shadow += (proj.z - bias <= texture(shadowMap, proj.xy + vec2(-0.7, -0.7) * texelSize).r) ? 1.0 : 0.0;
      shadow += (proj.z - bias <= texture(shadowMap, proj.xy + vec2( 0.7, -0.7) * texelSize).r) ? 1.0 : 0.0;
      shadow += (proj.z - bias <= texture(shadowMap, proj.xy + vec2(-0.7,  0.7) * texelSize).r) ? 1.0 : 0.0;
      shadow += (proj.z - bias <= texture(shadowMap, proj.xy + vec2( 0.7,  0.7) * texelSize).r) ? 1.0 : 0.0;
      return shadow * 0.25;
    }
  """

  const val SKY_VERT = """#version 300 es
    layout(location = 0) in vec3 aPos;
    uniform mat4 uMvp;
    out vec3 vDir;
    void main() {
      vDir = normalize(aPos);
      gl_Position = uMvp * vec4(aPos, 1.0);
    }
  """

  const val SKY_FRAG = """#version 300 es
    precision highp float;
    in vec3 vDir;
    uniform vec3 uSunDir;
    out vec4 fragColor;
    $GLSL_COMMON_HELPERS
    void main() {
      vec3 d = normalize(vDir);
      vec3 col = sampleSkyEnv(d, uSunDir, 0.15);
      float sunDot = max(dot(d, normalize(uSunDir)), 0.0);
      col += vec3(3.2, 2.5, 1.7) * smoothstep(0.9972, 0.9994, sunDot);
      // Subtle high-altitude cirrus bands
      float cloud = sin(d.x * 9.0 + d.z * 5.0) * sin(d.z * 11.0 - d.x * 4.0);
      float cloudMask = smoothstep(0.08, 0.42, d.y) * (1.0 - smoothstep(0.45, 0.78, d.y));
      col += vec3(0.45, 0.28, 0.22) * max(cloud, 0.0) * cloudMask * 0.32;
      col = pow(acesToneMap(col), vec3(1.0 / 2.2));
      fragColor = vec4(col, 1.0);
    }
  """

  const val SHADOW_VERT = """#version 300 es
    layout(location = 0) in vec3 aPos;
    layout(location = 2) in vec2 aUv;
    uniform mat4 uLightMvp;
    out vec2 vUv;
    void main() {
      vUv = aUv;
      gl_Position = uLightMvp * vec4(aPos, 1.0);
    }
  """

  const val SHADOW_FRAG = """#version 300 es
    precision mediump float;
    in vec2 vUv;
    uniform sampler2D uTex;
    uniform int uAlphaCutout;
    void main() {
      if (uAlphaCutout == 1) {
        if (texture(uTex, vUv).a < 0.35) discard;
      }
    }
  """

  const val WORLD_VERT = """#version 300 es
    layout(location = 0) in vec3 aPos;
    layout(location = 1) in vec3 aNor;
    layout(location = 2) in vec2 aUv;
    uniform mat4 uMvp;
    uniform mat4 uModel;
    uniform mat4 uLightVp;
    out vec3 vWorldPos;
    out vec3 vNormal;
    out vec2 vUv;
    out vec4 vLightSpacePos;
    void main() {
      vec4 wp = uModel * vec4(aPos, 1.0);
      vWorldPos = wp.xyz;
      vNormal = normalize(mat3(uModel) * aNor);
      vUv = aUv;
      vLightSpacePos = uLightVp * wp;
      gl_Position = uMvp * vec4(aPos, 1.0);
    }
  """

  const val WORLD_FRAG = """#version 300 es
    precision highp float;
    in vec3 vWorldPos;
    in vec3 vNormal;
    in vec2 vUv;
    in vec4 vLightSpacePos;

    uniform sampler2D uTex;
    uniform sampler2D uNorTex;
    uniform sampler2D uRoughTex;
    uniform sampler2D uShadowMap;
    uniform vec3 uSunDir;
    uniform vec3 uCamPos;
    uniform int uSurfaceMode; // 0=generic, 1=road, 2=grass, 3=concrete, 4=foliage, 5=mountain
    uniform int uHasShadows;
    out vec4 fragColor;

    $GLSL_COMMON_HELPERS
    $GLSL_SHADOW_FUNC

    void main() {
      vec2 texUv = (uSurfaceMode == 1) ? vec2(vUv.x * 2.4, vUv.y) : vUv;
      vec4 texSample = texture(uTex, texUv);
      if (uSurfaceMode == 4 && texSample.a < 0.32) discard;

      vec3 albedo = pow(texSample.rgb, vec3(2.2));
      vec3 n = normalize(vNormal);
      if (uSurfaceMode == 4 && !gl_FrontFacing) n = -n;

      float roughness = 0.78;
      if (uSurfaceMode == 1) {
        // Road asphalt PBR: normal map + roughness map + tire groove + painted racing stripes
        vec3 nmap = texture(uNorTex, texUv).rgb * 2.0 - 1.0;
        nmap.xy *= 0.65;
        n = perturbNormal(n, vWorldPos, texUv, normalize(nmap));
        float roughTex = texture(uRoughTex, texUv).r;
        roughness = clamp(mix(0.32, 0.72, roughTex), 0.24, 0.80);

        float edgeDist = abs(vUv.x - 0.5) * 2.0;
        float groove = 1.0 - 0.22 * exp(-edgeDist * edgeDist * 5.0);
        float centerDash = step(0.987, 1.0 - edgeDist) * step(0.42, fract(vUv.y * 0.85));
        float edgeLine = smoothstep(0.915, 0.932, edgeDist) * (1.0 - smoothstep(0.958, 0.975, edgeDist));
        albedo *= groove;
        vec3 stripeCol = vec3(0.82, 0.85, 0.90);
        float paintMask = clamp(edgeLine + centerDash * 0.42, 0.0, 1.0);
        albedo = mix(albedo, stripeCol, paintMask);
        roughness = mix(roughness, 0.36, paintMask);
      } else if (uSurfaceMode == 2 || uSurfaceMode == 3) {
        vec3 nmap = texture(uNorTex, texUv).rgb * 2.0 - 1.0;
        nmap.xy *= (uSurfaceMode == 2) ? 0.55 : 0.75;
        n = perturbNormal(n, vWorldPos, texUv, normalize(nmap));
        roughness = (uSurfaceMode == 2) ? 0.88 : 0.76;
        if (uSurfaceMode == 2) albedo *= 0.78;
      } else if (uSurfaceMode == 5) {
        float heightMix = smoothstep(10.0, 85.0, vWorldPos.y);
        albedo = mix(vec3(0.05, 0.07, 0.09), vec3(0.18, 0.20, 0.25), heightMix);
        roughness = 0.94;
      }

      vec3 sun = normalize(uSunDir);
      vec3 V = normalize(uCamPos - vWorldPos);
      vec3 H = normalize(sun + V);
      float ndotl = max(dot(n, sun), 0.0);
      float ndotv = max(dot(n, V), 0.001);
      float ndoth = max(dot(n, H), 0.0);

      float shadow = (uHasShadows == 1) ? computeShadow(uShadowMap, vLightSpacePos, n, sun) : 1.0;

      // GGX specular term for wet-sheen asphalt & curbs
      float a2 = pow(roughness, 4.0);
      float denom = (ndoth * ndoth * (a2 - 1.0) + 1.0);
      float D = a2 / (3.14159 * denom * denom + 1e-5);
      float F0 = (uSurfaceMode == 1) ? 0.05 : 0.04;
      float F = F0 + (1.0 - F0) * pow(1.0 - max(dot(H, V), 0.0), 5.0);
      float k = (roughness + 1.0) * (roughness + 1.0) * 0.125;
      float G = (ndotl / (ndotl * (1.0 - k) + k)) * (ndotv / (ndotv * (1.0 - k) + k));
      vec3 spec = vec3(D * F * G / (4.0 * ndotl * ndotv + 0.001)) * ndotl * shadow;

      vec3 sunRadiance = vec3(2.35, 1.78, 1.28);
      vec3 skyAmbient = mix(vec3(0.11, 0.13, 0.18), vec3(0.22, 0.30, 0.45), 0.5 + 0.5 * n.y);
      vec3 envRefl = sampleSkyEnv(reflect(-V, n), sun, roughness) * mix(0.04, 0.18, pow(1.0 - ndotv, 4.0)) * (1.0 - roughness * 0.7);

      vec3 color = albedo * (skyAmbient + sunRadiance * ndotl * shadow / 3.14159)
                 + spec * sunRadiance
                 + envRefl;

      float dist = length(uCamPos - vWorldPos);
      float fog = 1.0 - exp(-pow(dist * 0.0021, 1.45));
      vec3 fogCol = vec3(0.55, 0.36, 0.28);
      color = mix(color, fogCol, clamp(fog, 0.0, 0.90));
      color = pow(acesToneMap(color), vec3(1.0 / 2.2));
      fragColor = vec4(color, 1.0);
    }
  """

  const val PBR_VERT = """#version 300 es
    layout(location = 0) in vec3 aPos;
    layout(location = 1) in vec3 aNor;
    layout(location = 2) in vec2 aUv;
    uniform mat4 uMvp;
    uniform mat4 uModel;
    uniform mat3 uNormMat;
    uniform mat4 uLightVp;
    out vec3 vWorldPos;
    out vec3 vNormal;
    out vec2 vUv;
    out vec4 vLightSpacePos;
    void main() {
      vec4 wp = uModel * vec4(aPos, 1.0);
      vWorldPos = wp.xyz;
      vNormal = normalize(uNormMat * aNor);
      vUv = aUv;
      vLightSpacePos = uLightVp * wp;
      gl_Position = uMvp * vec4(aPos, 1.0);
    }
  """

  const val PBR_FRAG = """#version 300 es
    precision highp float;
    in vec3 vWorldPos;
    in vec3 vNormal;
    in vec2 vUv;
    in vec4 vLightSpacePos;

    uniform sampler2D uBaseTex;
    uniform sampler2D uMrTex;
    uniform sampler2D uNorTex;
    uniform sampler2D uShadowMap;

    uniform int uHasBaseTex;
    uniform int uHasMrTex;
    uniform int uHasNorTex;
    uniform int uHasShadows;

    uniform vec4 uBaseColor;
    uniform float uMetallic;
    uniform float uRoughness;
    uniform vec3 uEmissive;
    uniform vec3 uSunDir;
    uniform vec3 uCamPos;
    out vec4 fragColor;

    $GLSL_COMMON_HELPERS
    $GLSL_SHADOW_FUNC

    void main() {
      vec3 albedo = uBaseColor.rgb;
      if (uHasBaseTex == 1) {
        vec3 texLin = pow(texture(uBaseTex, vUv).rgb, vec3(2.2));
        albedo *= texLin;
      }

      float metallic = clamp(uMetallic, 0.0, 1.0);
      float roughness = clamp(uRoughness, 0.04, 1.0);
      if (uHasMrTex == 1) {
        vec3 mr = texture(uMrTex, vUv).rgb;
        roughness = clamp(roughness * mr.g, 0.04, 1.0);
        metallic = clamp(metallic * mr.b, 0.0, 1.0);
      }

      vec3 n = normalize(vNormal);
      if (uHasNorTex == 1) {
        vec3 mapN = texture(uNorTex, vUv).rgb * 2.0 - 1.0;
        n = perturbNormal(n, vWorldPos, vUv, normalize(mapN));
      }

      vec3 V = normalize(uCamPos - vWorldPos);
      vec3 L = normalize(uSunDir);
      vec3 H = normalize(V + L);

      float ndotl = max(dot(n, L), 0.0);
      float ndotv = max(dot(n, V), 0.001);
      float ndoth = max(dot(n, H), 0.0);
      float hdotv = max(dot(H, V), 0.0);

      float shadow = (uHasShadows == 1) ? computeShadow(uShadowMap, vLightSpacePos, n, L) : 1.0;

      // Cook-Torrance GGX BRDF
      vec3 F0 = mix(vec3(0.04), albedo, metallic);
      vec3 F = F0 + (1.0 - F0) * pow(1.0 - hdotv, 5.0);
      float a = roughness * roughness;
      float a2 = a * a;
      float denom = ndoth * ndoth * (a2 - 1.0) + 1.0;
      float D = a2 / (3.14159 * denom * denom + 1e-5);
      float k = (roughness + 1.0) * (roughness + 1.0) * 0.125;
      float G = (ndotl / (ndotl * (1.0 - k) + k)) * (ndotv / (ndotv * (1.0 - k) + k));

      vec3 spec = (D * F * G) / (4.0 * ndotl * ndotv + 0.001);
      vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);
      vec3 sunRad = vec3(2.45, 1.85, 1.32);

      vec3 Lo = (kD * albedo / 3.14159 + spec) * sunRad * ndotl * shadow;

      // Procedural Sky IBL + Grazing Fresnel Clearcoat Sheen
      vec3 R = reflect(-V, n);
      vec3 envSpec = sampleSkyEnv(R, L, roughness);
      vec3 fresnelEnv = F0 + (max(vec3(1.0 - roughness), F0) - F0) * pow(1.0 - ndotv, 5.0);
      vec3 hemiDiff = mix(vec3(0.10, 0.11, 0.15), vec3(0.25, 0.34, 0.50), 0.5 + 0.5 * n.y);
      vec3 ambient = kD * albedo * hemiDiff + envSpec * fresnelEnv * mix(0.85, 0.35, roughness);

      vec3 color = ambient + Lo + uEmissive;

      float dist = length(uCamPos - vWorldPos);
      float fog = 1.0 - exp(-pow(dist * 0.0021, 1.45));
      color = mix(color, vec3(0.55, 0.36, 0.28), clamp(fog, 0.0, 0.85));
      color = pow(acesToneMap(color), vec3(1.0 / 2.2));
      fragColor = vec4(color, 1.0);
    }
  """

  const val FX_VERT = """#version 300 es
    layout(location = 0) in vec3 aPos;
    layout(location = 2) in vec2 aUv;
    uniform mat4 uMvp;
    out vec2 vUv;
    void main() {
      vUv = aUv;
      gl_Position = uMvp * vec4(aPos, 1.0);
    }
  """

  const val FX_FRAG = """#version 300 es
    precision mediump float;
    in vec2 vUv;
    uniform sampler2D uTex;
    uniform vec4 uColor;
    out vec4 fragColor;
    void main() {
      fragColor = texture(uTex, vUv) * uColor;
    }
  """
}
