package com.example.video.engine

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.example.editor.model.OpuscarStyle
import kotlin.math.abs
import kotlin.math.max

data class VideoShaderParams(
  val style: OpuscarStyle = OpuscarStyle.NONE,
  val intensity: Float = 0.85f,
  val detail: Float = 0.55f,
  val brightness: Float = 0f,
  val contrast: Float = 0f,
  val saturation: Float = 0f,
)

/**
 * Hardware-accelerated GPU OpenGL ES shader implementation for Video Color Grading +
 * all 12 Lemo Opuscar styles across ExoPlayer real-time preview and Media3 Transformer export.
 *
 * When [liveParamsProvider] is provided (for live ExoPlayer preview), the shader stays mounted in
 * the GL pipeline so style taps and slider drags update at 60fps without tearing down ExoPlayer.
 */
@OptIn(UnstableApi::class)
class OpuscarVideoGlEffect(
  private val snapshotParams: VideoShaderParams,
  private val liveParamsProvider: (() -> VideoShaderParams)? = null,
) : GlEffect {

  override fun toGlShaderProgram(
    context: Context,
    useHighPrecisionColorComponents: Boolean,
  ): GlShaderProgram {
    return OpuscarVideoShaderProgram(
      useHighPrecisionColorComponents = useHighPrecisionColorComponents,
      paramsProvider = liveParamsProvider ?: { snapshotParams },
    )
  }

  override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
    if (liveParamsProvider != null) return false
    val noOpStyle = snapshotParams.style == OpuscarStyle.NONE || snapshotParams.intensity <= 0.02f
    val noOpColor =
      abs(snapshotParams.brightness) < 0.01f &&
        abs(snapshotParams.contrast) < 0.01f &&
        abs(snapshotParams.saturation) < 0.01f
    return noOpStyle && noOpColor
  }

  companion object {
    fun styleToShaderIndex(style: OpuscarStyle): Int =
      when (style) {
        OpuscarStyle.NONE -> 0
        OpuscarStyle.WATERCOLOR -> 1
        OpuscarStyle.OIL_IMPASTO -> 2
        OpuscarStyle.INK_WASH -> 3
        OpuscarStyle.UKIYOE -> 4
        OpuscarStyle.RISOGRAPH -> 5
        OpuscarStyle.WOODCUT -> 6
        OpuscarStyle.CHALKBOARD -> 7
        OpuscarStyle.BLUEPRINT -> 8
        OpuscarStyle.CEL_ANIME -> 9
        OpuscarStyle.PIXEL_RPG -> 10
        OpuscarStyle.STAINED_GLASS -> 11
        OpuscarStyle.NEWSREEL_1920 -> 12
      }
  }
}

@OptIn(UnstableApi::class)
private class OpuscarVideoShaderProgram(
  useHighPrecisionColorComponents: Boolean,
  private val paramsProvider: () -> VideoShaderParams,
) : BaseGlShaderProgram(useHighPrecisionColorComponents, /* texturePoolCapacity= */ 1) {

  private var glProgram: GlProgram? = null
  private var widthPx: Int = 1280
  private var heightPx: Int = 720

  init {
    try {
      glProgram = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
    } catch (e: Exception) {
      throw VideoFrameProcessingException("Failed to compile Lemo Opuscar shader", e)
    }
  }

  override fun configure(inputWidth: Int, inputHeight: Int): Size {
    widthPx = max(1, inputWidth)
    heightPx = max(1, inputHeight)
    return Size(widthPx, heightPx)
  }

  override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
    val program = glProgram ?: return
    val p = paramsProvider()
    val styleIdx =
      if (p.intensity <= 0.02f) 0 else OpuscarVideoGlEffect.styleToShaderIndex(p.style)
    try {
      program.use()
      program.setSamplerTexIdUniform("uTexSampler", inputTexId, /* texUnitIndex= */ 0)
      program.setBufferAttribute(
        "aFramePosition",
        GlUtil.getNormalizedCoordinateBounds(),
        GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
      )
      program.setFloatUniform("uStyleId", styleIdx.toFloat())
      program.setFloatUniform("uIntensity", p.intensity.coerceIn(0f, 1f))
      program.setFloatUniform("uDetail", p.detail.coerceIn(0f, 1f))
      program.setFloatUniform("uBrightness", p.brightness.coerceIn(-0.6f, 0.6f))
      program.setFloatUniform("uContrast", 1f + p.contrast.coerceIn(-0.6f, 0.8f))
      program.setFloatUniform("uSaturation", 1f + p.saturation.coerceIn(-1f, 1f))
      program.setFloatUniform("uTimeSec", (presentationTimeUs / 1_000_000.0).toFloat())
      program.setFloatsUniform(
        "uResolution",
        floatArrayOf(widthPx.toFloat(), heightPx.toFloat()),
      )
      program.setFloatsUniform(
        "uTexelSize",
        floatArrayOf(1f / widthPx.toFloat(), 1f / heightPx.toFloat()),
      )
      program.bindAttributesAndUniforms()
      GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
      GlUtil.checkGlError()
    } catch (e: GlUtil.GlException) {
      throw VideoFrameProcessingException("Error drawing Lemo Opuscar video frame", e)
    }
  }

  override fun release() {
    super.release()
    try {
      glProgram?.delete()
    } catch (_: Exception) {
    }
    glProgram = null
  }

  companion object {
    private const val VERTEX_SHADER =
      """
      #version 100
      attribute vec4 aFramePosition;
      varying vec2 vTexCoord;
      void main() {
        gl_Position = aFramePosition;
        vTexCoord = aFramePosition.xy * 0.5 + 0.5;
      }
      """

    private const val FRAGMENT_SHADER =
      """
      #version 100
      precision mediump float;

      uniform sampler2D uTexSampler;
      uniform float uStyleId;
      uniform float uIntensity;
      uniform float uDetail;
      uniform float uBrightness;
      uniform float uContrast;
      uniform float uSaturation;
      uniform float uTimeSec;
      uniform vec2 uResolution;
      uniform vec2 uTexelSize;

      varying vec2 vTexCoord;

      float luma(vec3 c) {
        return dot(c, vec3(0.299, 0.587, 0.114));
      }

      vec3 gradeColor(vec3 c) {
        vec3 graded = (c - 0.5) * uContrast + 0.5 + vec3(uBrightness);
        float l = luma(graded);
        graded = mix(vec3(l), graded, uSaturation);
        return clamp(graded, 0.0, 1.0);
      }

      float hash21(vec2 p) {
        p = fract(p * vec2(123.34, 456.21));
        p += dot(p, p + 45.32);
        return fract(p.x * p.y);
      }

      vec2 hash22(vec2 p) {
        vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
        p3 += dot(p3, p3.yzx + 33.33);
        return fract((p3.xx + p3.yz) * p3.zy);
      }

      vec3 quantizeVec3(vec3 c, float levels) {
        float stepVal = max(1.0, levels - 1.0);
        return floor(c * stepVal + 0.5) / stepVal;
      }

      float sobelEdge(vec2 uv, vec2 stepUv) {
        float tl = luma(texture2D(uTexSampler, clamp(uv + vec2(-stepUv.x, -stepUv.y), 0.0, 1.0)).rgb);
        float tc = luma(texture2D(uTexSampler, clamp(uv + vec2(0.0, -stepUv.y), 0.0, 1.0)).rgb);
        float tr = luma(texture2D(uTexSampler, clamp(uv + vec2(stepUv.x, -stepUv.y), 0.0, 1.0)).rgb);
        float ml = luma(texture2D(uTexSampler, clamp(uv + vec2(-stepUv.x, 0.0), 0.0, 1.0)).rgb);
        float mr = luma(texture2D(uTexSampler, clamp(uv + vec2(stepUv.x, 0.0), 0.0, 1.0)).rgb);
        float bl = luma(texture2D(uTexSampler, clamp(uv + vec2(-stepUv.x, stepUv.y), 0.0, 1.0)).rgb);
        float bc = luma(texture2D(uTexSampler, clamp(uv + vec2(0.0, stepUv.y), 0.0, 1.0)).rgb);
        float br = luma(texture2D(uTexSampler, clamp(uv + vec2(stepUv.x, stepUv.y), 0.0, 1.0)).rgb);
        float gx = -tl + tr - 2.0 * ml + 2.0 * mr - bl + br;
        float gy = -tl - 2.0 * tc - tr + bl + 2.0 * bc + br;
        return clamp((abs(gx) + abs(gy)) * 0.5, 0.0, 1.0);
      }

      vec3 softBlur9(vec2 uv, float spread) {
        vec2 s = uTexelSize * spread;
        vec3 acc = gradeColor(texture2D(uTexSampler, uv).rgb) * 4.0;
        acc += gradeColor(texture2D(uTexSampler, clamp(uv + vec2(-s.x, 0.0), 0.0, 1.0)).rgb) * 2.0;
        acc += gradeColor(texture2D(uTexSampler, clamp(uv + vec2(s.x, 0.0), 0.0, 1.0)).rgb) * 2.0;
        acc += gradeColor(texture2D(uTexSampler, clamp(uv + vec2(0.0, -s.y), 0.0, 1.0)).rgb) * 2.0;
        acc += gradeColor(texture2D(uTexSampler, clamp(uv + vec2(0.0, s.y), 0.0, 1.0)).rgb) * 2.0;
        acc += gradeColor(texture2D(uTexSampler, clamp(uv + vec2(-s.x, -s.y), 0.0, 1.0)).rgb);
        acc += gradeColor(texture2D(uTexSampler, clamp(uv + vec2(s.x, -s.y), 0.0, 1.0)).rgb);
        acc += gradeColor(texture2D(uTexSampler, clamp(uv + vec2(-s.x, s.y), 0.0, 1.0)).rgb);
        acc += gradeColor(texture2D(uTexSampler, clamp(uv + vec2(s.x, s.y), 0.0, 1.0)).rgb);
        return acc / 16.0;
      }

      vec3 applyOilImpasto(vec2 uv, vec3 orig) {
        float spread = mix(3.2, 1.5, uDetail);
        vec2 stepUv = uTexelSize * spread;
        vec3 bestMean = orig;
        float bestVar = 999.0;

        for (int q = 0; q < 4; q++) {
          float qx = (q == 0 || q == 2) ? -1.0 : 1.0;
          float qy = (q < 2) ? -1.0 : 1.0;
          vec3 sumC = vec3(0.0);
          float sumL = 0.0;
          float sumL2 = 0.0;
          for (int jy = 0; jy <= 1; jy++) {
            for (int ix = 0; ix <= 1; ix++) {
              vec2 off = vec2(float(ix) * qx, float(jy) * qy) * stepUv;
              vec3 c = gradeColor(texture2D(uTexSampler, clamp(uv + off, 0.0, 1.0)).rgb);
              float l = luma(c);
              sumC += c;
              sumL += l;
              sumL2 += l * l;
            }
          }
          vec3 meanC = sumC * 0.25;
          float meanL = sumL * 0.25;
          float variance = (sumL2 * 0.25) - (meanL * meanL);
          if (variance < bestVar) {
            bestVar = variance;
            bestMean = meanC;
          }
        }
        float l1 = luma(gradeColor(texture2D(uTexSampler, clamp(uv - uTexelSize * 2.0, 0.0, 1.0)).rgb));
        float relief = (luma(orig) - l1) * mix(0.25, 0.70, uDetail);
        float weave = (sin(uv.x * uResolution.x * 1.4) * sin(uv.y * uResolution.y * 1.4)) * 0.025;
        return clamp(bestMean + vec3(relief + weave), 0.0, 1.0);
      }

      vec3 applyStainedGlass(vec2 uv) {
        float minDim = min(uResolution.x, uResolution.y);
        float cellPx = max(10.0, minDim * mix(0.055, 0.024, uDetail));
        vec2 px = uv * uResolution;
        vec2 grid = floor(px / cellPx);

        float d1 = 1e6;
        float d2 = 1e6;
        vec2 bestSeed = px;

        for (int j = -1; j <= 1; j++) {
          for (int i = -1; i <= 1; i++) {
            vec2 g = grid + vec2(float(i), float(j));
            vec2 rnd = hash22(g) * 0.72 + 0.14;
            vec2 seedPx = (g + rnd) * cellPx;
            float dist = length(px - seedPx);
            if (dist < d1) {
              d2 = d1;
              d1 = dist;
              bestSeed = seedPx;
            } else if (dist < d2) {
              d2 = dist;
            }
          }
        }

        vec2 cellUv = clamp(bestSeed / uResolution, 0.0, 1.0);
        vec3 col = gradeColor(texture2D(uTexSampler, cellUv).rgb);
        float avg = (col.r + col.g + col.b) / 3.0;
        col = clamp(vec3(avg) + (col - vec3(avg)) * 1.35, 0.0, 1.0);

        float border = d2 - d1;
        float grout = max(1.5, cellPx * 0.11);
        float isGrout = 1.0 - smoothstep(grout * 0.6, grout * 1.15, border);
        return mix(col, vec3(0.09, 0.08, 0.11), isGrout);
      }

      void main() {
        vec4 src = texture2D(uTexSampler, vTexCoord);
        vec3 orig = gradeColor(src.rgb);
        vec3 styled = orig;

        if (uStyleId < 0.5) {
          gl_FragColor = vec4(orig, src.a);
          return;
        } else if (uStyleId < 1.5) {
          // 1. Watercolor
          vec3 smoothed = softBlur9(vTexCoord, mix(3.8, 1.8, uDetail));
          float levels = mix(6.0, 12.0, uDetail);
          vec3 q = quantizeVec3(smoothed, levels);
          vec3 paperWash = mix(q, vec3(0.97, 0.955, 0.925), 0.14);
          float edge = sobelEdge(vTexCoord, uTexelSize * 1.4);
          float tooth = (hash21(floor(vTexCoord * uResolution)) - 0.5) * 0.05;
          styled = clamp(paperWash * (1.0 - edge * mix(0.28, 0.55, uDetail)) + tooth, 0.0, 1.0);
        } else if (uStyleId < 2.5) {
          // 2. Oil Impasto
          styled = applyOilImpasto(vTexCoord, orig);
        } else if (uStyleId < 3.5) {
          // 3. Ink Wash (Sumi-e)
          vec3 soft = softBlur9(vTexCoord, 2.2);
          float l = clamp(luma(soft) * 1.16, 0.0, 1.0);
          float q = floor(l * 5.0 + 0.5) / 5.0;
          float edge = sobelEdge(vTexCoord, uTexelSize * 1.2);
          float thresh = mix(0.24, 0.09, uDetail);
          float ink = smoothstep(thresh, thresh + 0.25, edge) * 0.85;
          float tone = clamp(q - ink, 0.07, 0.96);
          float grain = (hash21(floor(vTexCoord * uResolution)) - 0.5) * 0.04;
          styled = clamp(vec3(tone * 0.99, tone * 0.96, tone * 0.90) + grain, 0.05, 0.97);
        } else if (uStyleId < 4.5) {
          // 4. Ukiyo-e Woodblock
          vec3 flatCol = quantizeVec3(softBlur9(vTexCoord, 1.6), 5.0);
          float l = luma(flatCol);
          if (l < 0.34) {
            flatCol = flatCol * vec3(0.72, 0.80, 0.95) + vec3(0.08, 0.13, 0.22);
          } else if (l > 0.70) {
            flatCol = mix(flatCol, vec3(0.96, 0.91, 0.81), 0.18);
          }
          float edge = sobelEdge(vTexCoord, uTexelSize * 1.3);
          float lineT = mix(0.28, 0.11, uDetail);
          float keyline = smoothstep(lineT, lineT + 0.22, edge);
          styled = mix(flatCol, vec3(0.10, 0.09, 0.09), keyline);
        } else if (uStyleId < 5.5) {
          // 5. Risograph 2-ink screenprint
          float minDim = min(uResolution.x, uResolution.y);
          float period = clamp(minDim * mix(0.016, 0.007, uDetail), 3.5, 14.0);
          vec2 px = vTexCoord * uResolution;
          vec2 shiftPx = vec2(period * 0.35, -period * 0.25);
          vec3 c2 = gradeColor(texture2D(uTexSampler, clamp((px + shiftPx) / uResolution, 0.0, 1.0)).rgb);

          float warmth = (orig.r * 0.65 + (1.0 - orig.b) * 0.35);
          vec2 rot1 = vec2(px.x * 0.7071 - px.y * 0.7071, px.x * 0.7071 + px.y * 0.7071) / period;
          float d1 = length(fract(rot1) - 0.5);
          float inkPink = d1 < (1.0 - warmth) * 0.66 ? 0.78 : 0.12 * (1.0 - warmth);

          float l2 = luma(c2);
          vec2 rot2 = vec2(px.x * 0.9659 - px.y * 0.2588, px.x * 0.2588 + px.y * 0.9659) / period;
          float d2 = length(fract(rot2) - 0.5);
          float inkBlue = d2 < (1.0 - l2) * 0.64 ? 0.84 : 0.10 * (1.0 - l2);

          vec3 paper = vec3(0.985, 0.965, 0.918);
          vec3 pinkMult = mix(vec3(1.0), vec3(0.96, 0.22, 0.62), inkPink);
          vec3 blueMult = mix(vec3(1.0), vec3(0.10, 0.36, 0.82), inkBlue);
          styled = paper * pinkMult * blueMult;
        } else if (uStyleId < 6.5) {
          // 6. Woodcut Relief Print
          float l = luma(orig);
          float edge = sobelEdge(vTexCoord, uTexelSize * 1.2);
          vec2 px = vTexCoord * uResolution;
          float pitch = max(3.0, min(uResolution.x, uResolution.y) * mix(0.011, 0.005, uDetail));
          float hatch = step(0.68, fract((px.x + px.y) / pitch));
          float isInk = max(
            step(mix(0.28, 0.14, uDetail), edge),
            max(1.0 - smoothstep(0.24, 0.29, l), (1.0 - smoothstep(0.54, 0.60, l)) * hatch)
          );
          float paperGrain = (hash21(floor(px)) - 0.5) * 0.04;
          vec3 parchment = vec3(0.95, 0.90, 0.80) + paperGrain;
          vec3 woodInk = vec3(0.10, 0.08, 0.075);
          styled = mix(parchment, woodInk, clamp(isInk, 0.0, 1.0));
        } else if (uStyleId < 7.5) {
          // 7. Chalkboard
          float edge = sobelEdge(vTexCoord, uTexelSize * 1.25);
          vec3 chalkCol = clamp(orig * 0.55 + vec3(0.45), 0.50, 1.0);
          float l = luma(orig);
          float fillW = l > 0.58 ? (l - 0.58) * 0.65 : 0.0;
          float strokeW = clamp(edge * mix(1.2, 2.3, uDetail), 0.0, 1.0);
          float wChalk = max(strokeW, fillW);
          float dust = (hash21(floor(vTexCoord * uResolution)) - 0.5) * 0.045;
          vec3 board = vec3(0.10, 0.14, 0.125) + dust;
          styled = mix(board, chalkCol, wChalk);
        } else if (uStyleId < 8.5) {
          // 8. Architectural Blueprint
          float edge = sobelEdge(vTexCoord, uTexelSize * 1.2);
          vec2 px = vTexCoord * uResolution;
          float gridStep = max(18.0, min(uResolution.x, uResolution.y) * 0.06);
          vec2 gridDist = mod(px, gridStep);
          float isGrid = (gridDist.x < 1.3 || gridDist.y < 1.3) ? 0.16 : 0.0;
          float tonal = luma(orig) * 0.34;
          float lineW = clamp(edge * mix(1.2, 2.3, uDetail), 0.0, 1.0);
          float whiteMix = max(lineW, max(tonal, isGrid));
          vec3 prussian = vec3(0.04, 0.21, 0.44);
          vec3 techWhite = vec3(0.94, 0.97, 1.0);
          styled = mix(prussian, techWhite, whiteMix);
        } else if (uStyleId < 9.5) {
          // 9. Cel Anime
          vec3 smoothCol = softBlur9(vTexCoord, 1.4);
          vec3 q = quantizeVec3(smoothCol, mix(4.0, 7.0, uDetail));
          float avg = (q.r + q.g + q.b) / 3.0;
          q = clamp(vec3(avg) + (q - vec3(avg)) * 1.26, 0.0, 1.0);
          float edge = sobelEdge(vTexCoord, uTexelSize * 1.25);
          float lineT = mix(0.29, 0.14, uDetail);
          float ink = smoothstep(lineT, lineT + 0.18, edge);
          styled = mix(q, vec3(0.085, 0.07, 0.11), ink);
        } else if (uStyleId < 10.5) {
          // 10. Pixel RPG (16-bit grid + ordered dither)
          float minDim = min(uResolution.x, uResolution.y);
          float blockPx = clamp(minDim * mix(0.024, 0.009, uDetail), 4.0, 42.0);
          vec2 px = vTexCoord * uResolution;
          vec2 cell = floor(px / blockPx);
          vec2 sampleUv = clamp(((cell + 0.5) * blockPx) / uResolution, 0.0, 1.0);
          vec3 c = gradeColor(texture2D(uTexSampler, sampleUv).rgb);
          float dither = (hash21(cell) - 0.5) * 0.07;
          vec3 q = quantizeVec3(clamp(c + dither, 0.0, 1.0), 6.0);
          vec2 inCell = fract(px / blockPx);
          float bevel = (blockPx >= 6.0 && (inCell.x > 0.88 || inCell.y > 0.88)) ? 0.86 : 1.0;
          styled = q * bevel;
        } else if (uStyleId < 11.5) {
          // 11. Stained Glass Voronoi Mosaic
          styled = applyStainedGlass(vTexCoord);
        } else {
          // 12. 1920s Silent Newsreel (animated scratches & silver-nitrate flicker)
          float l = luma(orig);
          float contrast = clamp((l - 0.5) * 1.28 + 0.5, 0.06, 0.96);
          vec2 centered = (vTexCoord - 0.5) * 2.0;
          float vig = clamp(1.0 - dot(centered, centered) * 0.28, 0.40, 1.0);
          float frameStep = floor(uTimeSec * 16.0);
          float flicker = 0.94 + 0.10 * hash21(vec2(frameStep, 7.0));
          float grain = (hash21(floor(vTexCoord * uResolution) + frameStep) - 0.5) * mix(0.08, 0.16, uDetail);
          float colSeed = hash21(vec2(floor(vTexCoord.x * uResolution.x * 0.65), frameStep));
          float scratchThresh = 1.0 - mix(0.008, 0.022, uDetail);
          float scratch = colSeed > scratchThresh ? (colSeed > (scratchThresh + 0.008) ? 0.20 : -0.18) : 0.0;
          float baseTone = clamp(contrast * vig * flicker + grain + scratch, 0.0, 1.0);
          styled = clamp(vec3(baseTone * 1.04, baseTone * 0.96, baseTone * 0.80), 0.0, 1.0);
        }

        gl_FragColor = vec4(mix(orig, styled, uIntensity), src.a);
      }
      """
  }
}
