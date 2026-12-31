package com.leemcut.app.gl

import android.content.Context
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.leemcut.app.data.ColorAdjustment
import com.leemcut.app.data.FilterPreset
import com.leemcut.app.data.VideoEffectType

/**
 * Lightweight native OpenGL ES 2.0 shader effect for Media3 Transformer & Preview.
 * Supports full color grading (brightness, contrast, saturation, exposure,
 * highlights, shadows, temperature, vignette, sharpen, hue, fade) plus
 * filter presets and video effects with zero heavy external native libraries.
 */
@UnstableApi
class ColorGradeGlEffect(
    private val adjustment: ColorAdjustment,
    private val filter: FilterPreset,
    private val filterIntensity: Float,
    private val videoEffect: VideoEffectType,
    private val effectIntensity: Float
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return ColorGradeShaderProgram(
            useHdr = useHdr,
            adjustment = adjustment,
            filter = filter,
            filterIntensity = filterIntensity,
            videoEffect = videoEffect,
            effectIntensity = effectIntensity
        )
    }
}

@UnstableApi
private class ColorGradeShaderProgram(
    useHdr: Boolean,
    private val adjustment: ColorAdjustment,
    private val filter: FilterPreset,
    private val filterIntensity: Float,
    private val videoEffect: VideoEffectType,
    private val effectIntensity: Float
) : BaseGlShaderProgram(useHdr, /* inputTexturePoolCapacity= */ 1) {

    private var glProgram: GlProgram? = null
    private var lastWidth = 1
    private var lastHeight = 1

    init {
        glProgram = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER).apply {
            setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            val identity = GlUtil.create4x4IdentityMatrix()
            setFloatsUniform("uTransformationMatrix", identity)
            setFloatsUniform("uTexTransformationMatrix", identity)
        }
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        lastWidth = inputWidth.coerceAtLeast(1)
        lastHeight = inputHeight.coerceAtLeast(1)
        return Size(lastWidth, lastHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: return
        program.use()
        program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
        program.setFloatUniform("uBrightness", adjustment.brightness)
        program.setFloatUniform("uContrast", 1f + adjustment.contrast * 0.8f)
        program.setFloatUniform("uSaturation", 1f + adjustment.saturation)
        program.setFloatUniform("uExposure", adjustment.exposure)
        program.setFloatUniform("uHighlights", adjustment.highlights)
        program.setFloatUniform("uShadows", adjustment.shadows)
        program.setFloatUniform("uTemperature", adjustment.temperature)
        program.setFloatUniform("uVignette", adjustment.vignette)
        program.setFloatUniform("uSharpen", adjustment.sharpen)
        program.setFloatUniform("uFade", adjustment.fade)
        program.setFloatUniform("uHue", adjustment.hue * (Math.PI.toFloat() / 180f))
        program.setIntUniform("uFilterId", filter.ordinal)
        program.setFloatUniform("uFilterIntensity", filterIntensity.coerceIn(0f, 1f))
        program.setIntUniform("uEffectId", videoEffect.ordinal)
        program.setFloatUniform("uEffectIntensity", effectIntensity.coerceIn(0f, 1f))
        program.setFloatUniform("uTime", presentationTimeUs / 1_000_000f)
        program.setFloatsUniform("uTexelSize", floatArrayOf(1f / lastWidth, 1f / lastHeight))
        program.bindAttributesAndUniforms()
        android.opengl.GLES20.glDrawArrays(android.opengl.GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    override fun release() {
        super.release()
        glProgram?.delete()
        glProgram = null
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            uniform mat4 uTransformationMatrix;
            uniform mat4 uTexTransformationMatrix;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = uTransformationMatrix * aFramePosition;
                vec4 texCoord = vec4(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5, 0.0, 1.0);
                vTexSamplingCoord = (uTexTransformationMatrix * texCoord).xy;
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform float uBrightness;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uExposure;
            uniform float uHighlights;
            uniform float uShadows;
            uniform float uTemperature;
            uniform float uVignette;
            uniform float uSharpen;
            uniform float uFade;
            uniform float uHue;
            uniform int uFilterId;
            uniform float uFilterIntensity;
            uniform int uEffectId;
            uniform float uEffectIntensity;
            uniform float uTime;
            uniform vec2 uTexelSize;
            varying vec2 vTexSamplingCoord;

            vec3 applyHue(vec3 color, float angle) {
                const vec3 k = vec3(0.57735, 0.57735, 0.57735);
                float cosAngle = cos(angle);
                return color * cosAngle + cross(k, color) * sin(angle) + k * dot(k, color) * (1.0 - cosAngle);
            }

            vec3 applyFilterPreset(vec3 c, int id) {
                float luma = dot(c, vec3(0.299, 0.587, 0.114));
                if (id == 1) { // CINEMATIC
                    return vec3(c.r * 1.04, c.g * 0.99, c.b * 0.92);
                } else if (id == 2) { // TEAL_ORANGE
                    return vec3(c.r * 1.12, c.g * 0.98, c.b * 0.88 + (1.0 - luma) * 0.14);
                } else if (id == 3) { // MOODY
                    return mix(vec3(luma), c, 0.65) * 0.88;
                } else if (id == 4) { // WARM_SUNSET
                    return vec3(c.r * 1.15, c.g * 1.02, c.b * 0.82);
                } else if (id == 5) { // COOL_WINTER
                    return vec3(c.r * 0.88, c.g * 0.98, c.b * 1.14);
                } else if (id == 6) { // VINTAGE_90S
                    return vec3(c.r * 1.08 + 0.04, c.g * 1.02 + 0.02, c.b * 0.84 + 0.05);
                } else if (id == 7) { // KODAK
                    return vec3(c.r * 1.12, c.g * 1.05, c.b * 0.86);
                } else if (id == 8) { // NOIR
                    float bw = smoothstep(0.08, 0.92, luma);
                    return vec3(bw);
                } else if (id == 9) { // HIGH_CONTRAST_BW
                    float bw = clamp((luma - 0.5) * 1.35 + 0.5, 0.0, 1.0);
                    return vec3(bw);
                } else if (id == 10) { // CYBERPUNK
                    return vec3(c.r * 1.15 + 0.05, c.g * 0.85, c.b * 1.2 + 0.08);
                } else if (id == 11) { // DREAMY
                    return mix(c, vec3(1.0, 0.95, 0.98), 0.18);
                } else if (id == 12) { // FOOD_POP
                    return mix(vec3(luma), c, 1.25) * 1.04;
                } else if (id == 13) { // FOREST
                    return vec3(c.r * 0.9, c.g * 1.08, c.b * 0.92);
                }
                return c;
            }

            float rand(vec2 co) {
                return fract(sin(dot(co.xy, vec2(12.9898, 78.233))) * 43758.5453);
            }

            void main() {
                vec2 uv = vTexSamplingCoord;
                vec4 src = texture2D(uTexSampler, uv);
                vec3 color = src.rgb;

                // Exposure & brightness
                color *= pow(2.0, uExposure);
                color += vec3(uBrightness * 0.35);

                // Highlights & Shadows
                float luma = dot(color, vec3(0.299, 0.587, 0.114));
                float shadowMask = 1.0 - smoothstep(0.0, 0.55, luma);
                float highlightMask = smoothstep(0.45, 1.0, luma);
                color += shadowMask * uShadows * 0.25;
                color += highlightMask * uHighlights * 0.25;

                // Contrast
                color = (color - 0.5) * uContrast + 0.5;

                // Temperature
                color.r += uTemperature * 0.14;
                color.b -= uTemperature * 0.14;

                // Saturation
                float gray = dot(color, vec3(0.299, 0.587, 0.114));
                color = mix(vec3(gray), color, uSaturation);

                // Hue
                if (abs(uHue) > 0.001) {
                    color = applyHue(color, uHue);
                }

                // Fade (lift blacks)
                color = mix(color, vec3(0.12), uFade * 0.65);

                // Filter preset
                if (uFilterId > 0) {
                    vec3 filtered = applyFilterPreset(color, uFilterId);
                    color = mix(color, filtered, uFilterIntensity);
                }

                // Video Effects
                if (uEffectId == 1) { // VHS_GLITCH
                    float shift = sin(uv.y * 80.0 + uTime * 20.0) * 0.008 * uEffectIntensity;
                    float r = texture2D(uTexSampler, uv + vec2(shift, 0.0)).r;
                    float b = texture2D(uTexSampler, uv - vec2(shift, 0.0)).b;
                    color = mix(color, vec3(r, color.g, b), uEffectIntensity);
                } else if (uEffectId == 2) { // CHROMATIC
                    float off = 0.008 * uEffectIntensity;
                    float r = texture2D(uTexSampler, uv + vec2(off, 0.0)).r;
                    float b = texture2D(uTexSampler, uv - vec2(off, 0.0)).b;
                    color = vec3(r, color.g, b);
                } else if (uEffectId == 5) { // FILM_GRAIN
                    float n = (rand(uv + fract(uTime)) - 0.5) * 0.18 * uEffectIntensity;
                    color += vec3(n);
                } else if (uEffectId == 6) { // FLASH_WHITE
                    color = mix(color, vec3(1.0), 0.35 * uEffectIntensity * abs(sin(uTime * 8.0)));
                } else if (uEffectId == 8) { // SEPIA_OLD
                    vec3 sepia = vec3(
                        dot(color, vec3(0.393, 0.769, 0.189)),
                        dot(color, vec3(0.349, 0.686, 0.168)),
                        dot(color, vec3(0.272, 0.534, 0.131))
                    );
                    color = mix(color, sepia, uEffectIntensity);
                } else if (uEffectId == 9) { // NIGHT_VISION
                    float g = dot(color, vec3(0.299, 0.587, 0.114));
                    color = mix(color, vec3(g * 0.2, g * 1.25, g * 0.25), uEffectIntensity);
                } else if (uEffectId == 3) { // BLUR_DREAM (gaussian-ish blur + soft glow)
                    float rad = 0.004 + 0.012 * uEffectIntensity;
                    vec3 acc = vec3(0.0);
                    acc += texture2D(uTexSampler, uv + vec2(-rad, -rad)).rgb;
                    acc += texture2D(uTexSampler, uv + vec2(0.0, -rad)).rgb;
                    acc += texture2D(uTexSampler, uv + vec2(rad, -rad)).rgb;
                    acc += texture2D(uTexSampler, uv + vec2(-rad, 0.0)).rgb;
                    acc += texture2D(uTexSampler, uv).rgb;
                    acc += texture2D(uTexSampler, uv + vec2(rad, 0.0)).rgb;
                    acc += texture2D(uTexSampler, uv + vec2(-rad, rad)).rgb;
                    acc += texture2D(uTexSampler, uv + vec2(0.0, rad)).rgb;
                    acc += texture2D(uTexSampler, uv + vec2(rad, rad)).rgb;
                    vec3 dreamy = (acc / 9.0) * 0.5 + color * 0.5 + 0.03;
                    color = mix(color, dreamy, uEffectIntensity);
                } else if (uEffectId == 4) { // SHARPEN_PRO (unsharp mask)
                    vec3 c0 = texture2D(uTexSampler, uv).rgb;
                    vec3 blur4 = (
                        texture2D(uTexSampler, uv + vec2(-uTexelSize.x, 0.0)).rgb +
                        texture2D(uTexSampler, uv + vec2(uTexelSize.x, 0.0)).rgb +
                        texture2D(uTexSampler, uv + vec2(0.0, -uTexelSize.y)).rgb +
                        texture2D(uTexSampler, uv + vec2(0.0, uTexelSize.y)).rgb
                    ) * 0.25;
                    vec3 sharp = c0 + (c0 - blur4) * (1.5 + 2.5 * uEffectIntensity);
                    color = mix(color, clamp(sharp, 0.0, 1.0), uEffectIntensity);
                } else if (uEffectId == 10) { // PIXELATE (mosaic)
                    float blocks = mix(400.0, 24.0, clamp(uEffectIntensity, 0.0, 1.0));
                    vec2 grid = floor(uv * blocks) / blocks;
                    vec3 pixel = texture2D(uTexSampler, grid + 0.5 / blocks).rgb;
                    color = mix(color, pixel, uEffectIntensity);
                }

                // Vignette
                if (uVignette > 0.001 || uEffectId == 7) {
                    float vigStrength = max(uVignette, uEffectId == 7 ? uEffectIntensity : 0.0);
                    float dist = distance(uv, vec2(0.5, 0.5));
                    float vig = smoothstep(0.85, 0.25, dist * (0.8 + vigStrength * 0.75));
                    color *= vig;
                }

                gl_FragColor = vec4(clamp(color, 0.0, 1.0), src.a);
            }
        """
    }
}
