package com.exul.screenrecorder.codec

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecInfo.CodecCapabilities
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaCodecInfo.EncoderCapabilities
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.provider.Settings
import android.view.Surface
import org.json.JSONObject
import java.io.File
import kotlin.math.roundToInt

/*
 * USO (siempre en un hilo de fondo, el probe tarda de 1 a varios segundos):
 *
 *   val selector = EncoderSelector(context)
 *   val req = CompatRequest(width = 1920, height = 1080, fps = 60)          // automático
 *   val reqApv = CompatRequest(1920, 1080, 30, manualMime = Mime.APV)       // manual APV
 *   val report = selector.select(req)
 *   val choice = report.choice ?: /* ningún encoder pasó: mostrar report.toText() */ return
 *   val codec = MediaCodec.createByCodecName(choice.codecName)
 *   try {
 *       codec.configure(EncoderSelector.buildFormat(choice), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
 *   } catch (e: Exception) {
 *       selector.reportRuntimeFailure(choice, req)   // aprende del fallo
 *       // vuelve a llamar selector.select(req): ya saltará este encoder
 *   }
 */

object Mime {
    const val AVC = "video/avc"
    const val HEVC = "video/hevc"
    const val AV1 = "video/av01"
    const val APV = "video/apv" // Android 16+ (API 36)
}

// ============================================================
// 1) Detección de chip
// ============================================================

enum class ChipFamily { QUALCOMM, MEDIATEK, EXYNOS, TENSOR, UNISOC, KIRIN, XIAOMI_XRING, UNKNOWN }

data class ChipInfo(
    val family: ChipFamily,
    val socManufacturer: String,
    val socModel: String,
    val hardware: String,
    val board: String,
    val brand: String,
    val sdk: Int
) {
    fun describe() =
        "$family | soc=$socManufacturer $socModel | hw=$hardware | board=$board | brand=$brand | api=$sdk"
}

/**
 * Detecta la familia de SoC del dispositivo (Qualcomm, MediaTek, Exynos, Tensor, Unisoc, etc.) a partir de propiedades de build y encoders.
 * Permite clasificar el chipset y aplicar reglas de configuración específicas para garantizar compatibilidad por hardware.
 */
object ChipDetector {

    fun detect(): ChipInfo {
        val socMan = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MANUFACTURER else ""
        val socModel = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else ""
        val hw = Build.HARDWARE.orEmpty()
        val board = Build.BOARD.orEmpty()
        val blob = "$socMan $socModel $hw $board".lowercase()

        val family = when {
            // Chips propios de Xiaomi (XRING). Los Xiaomi con Snapdragon/MediaTek caen en sus familias.
            "xring" in blob || socMan.equals("xiaomi", true) -> ChipFamily.XIAOMI_XRING
            "qualcomm" in blob || "qcom" in blob || "snapdragon" in blob ||
                Regex("\\b(sm|sdm|sdx|qcm|sxr|msm|apq)\\d{3,4}").containsMatchIn(blob) -> ChipFamily.QUALCOMM
            "mediatek" in blob || Regex("\\bmt\\d{4}").containsMatchIn(blob) -> ChipFamily.MEDIATEK
            // Tensor antes que Exynos: Google los fabrica con Samsung.
            socMan.equals("google", true) || "tensor" in blob ||
                hw.lowercase() in setOf("gs101", "gs201", "zuma", "zumapro") -> ChipFamily.TENSOR
            "exynos" in blob || Regex("\\bs5e\\d{4}").containsMatchIn(blob) ||
                socMan.equals("samsung", true) -> ChipFamily.EXYNOS
            "unisoc" in blob || "spreadtrum" in blob || "sprd" in blob ||
                Regex("\\bums\\d{3,4}").containsMatchIn(blob) ||
                Regex("\\bsc\\d{4}").containsMatchIn(blob) -> ChipFamily.UNISOC
            "kirin" in blob || "hisilicon" in blob ||
                Regex("\\bhi\\d{4}").containsMatchIn(blob) -> ChipFamily.KIRIN
            else -> ChipFamily.UNKNOWN
        }
        return ChipInfo(family, socMan, socModel, hw, board, Build.BRAND.orEmpty(), Build.VERSION.SDK_INT)
    }

    /** Si el chip no se reconoció por propiedades de build, intenta deducirlo por los nombres de los encoders. */
    fun refine(chip: ChipInfo, hwEncoderNames: List<String>): ChipInfo {
        if (chip.family != ChipFamily.UNKNOWN) return chip
        val n = hwEncoderNames.joinToString(" ").lowercase()
        val fam = when {
            "c2.qti" in n || "omx.qcom" in n -> ChipFamily.QUALCOMM
            "c2.mtk" in n || "omx.mtk" in n -> ChipFamily.MEDIATEK
            "c2.exynos" in n || "omx.exynos" in n -> ChipFamily.EXYNOS
            "c2.sprd" in n || "omx.sprd" in n || "c2.unisoc" in n -> ChipFamily.UNISOC
            "c2.hisi" in n || "omx.hisi" in n -> ChipFamily.KIRIN
            else -> ChipFamily.UNKNOWN
        }
        return chip.copy(family = fam)
    }

    /**
     * Prefijos de encoder del fabricante, SOLO para ordenar preferencias.
     * Tensor y XRING quedan sin supuestos a propósito: se confía en isHardwareAccelerated + probe.
     */
    fun vendorPrefixes(f: ChipFamily): List<String> = when (f) {
        ChipFamily.QUALCOMM -> listOf("c2.qti.", "omx.qcom.")
        ChipFamily.MEDIATEK -> listOf("c2.mtk.", "omx.mtk.")
        ChipFamily.EXYNOS -> listOf("c2.exynos.", "omx.exynos.")
        ChipFamily.UNISOC -> listOf("c2.sprd.", "omx.sprd.", "c2.unisoc.")
        ChipFamily.KIRIN -> listOf("c2.hisi.", "omx.hisi.")
        else -> emptyList()
    }
}

// ============================================================
// 2) Modelos de datos
// ============================================================

data class CompatRequest(
    val width: Int,
    val height: Int,
    val fps: Int,
    val bitrate: Int? = null,             // null = automático según resolución y códec
    val manualMime: String? = null,       // null = automático (HEVC > AVC > AV1); Mime.APV = modo manual
    val preferredBitrateMode: Int? = null,
    val preferredProfile: Int? = null,
    val iframeIntervalSec: Int = 2,
    val variableFps: Boolean = false,
    val maxProbes: Int = 10,
    val useCache: Boolean = true
)

data class EncoderChoice(
    val codecName: String,
    val mime: String,
    val width: Int,
    val height: Int,
    val fps: Int,
    val profile: Int,
    val bitrateMode: Int,
    val bitrate: Int,
    val optionalKeys: Boolean = true, // false = formato "relajado" sin claves opcionales
    val iframeIntervalSec: Int = 2,
    val variableFps: Boolean = false
) {
    fun key() = "$codecName|$mime|${width}x$height@$fps|p$profile|m$bitrateMode|o$optionalKeys"

    fun toJson(): String = JSONObject()
        .put("n", codecName).put("m", mime).put("w", width).put("h", height).put("f", fps)
        .put("p", profile).put("bm", bitrateMode).put("b", bitrate).put("o", optionalKeys)
        .put("i", iframeIntervalSec).put("vf", variableFps)
        .toString()

    companion object {
        fun fromJson(s: String): EncoderChoice = JSONObject(s).let {
            EncoderChoice(
                it.getString("n"), it.getString("m"), it.getInt("w"), it.getInt("h"), it.getInt("f"),
                it.getInt("p"), it.getInt("bm"), it.getInt("b"), it.getBoolean("o"),
                it.optInt("i", 2), it.optBoolean("vf", false)
            )
        }
    }
}

data class Rejection(val codec: String, val mime: String, val reason: String)

data class CompatReport(
    val chip: ChipInfo,
    val choice: EncoderChoice?,
    val rejections: List<Rejection>,
    val probesRun: Int,
    val fromCache: Boolean
) {
    fun toText(): String = buildString {
        appendLine("Chip: ${chip.describe()}")
        appendLine(
            if (choice != null) "Elegido: ${choice.codecName} (${choice.mime}) ${choice.width}x${choice.height}@${choice.fps} " +
                "perfil=${choice.profile} modo=${choice.bitrateMode} bitrate=${choice.bitrate}"
            else "Ningún encoder pasó la verificación"
        )
        appendLine("Probes: $probesRun, caché: $fromCache")
        rejections.forEach { appendLine("✗ ${it.codec} [${it.mime}] ${it.reason}") }
    }
}

data class ProbeResult(
    val ok: Boolean,
    val reason: String,
    val persistent: Boolean // true = el fallo es determinista y se recuerda; false = pudo ser transitorio
)

// ============================================================
// 3) Persistencia: caché y lista de fallos (se invalida con otra build del sistema o de la app)
// ============================================================

private class CompatStore(private val ctx: Context) {
    private val sp = ctx.getSharedPreferences("codec_compat", Context.MODE_PRIVATE)

    init {
        val env = "${Build.FINGERPRINT}|${appVersion(ctx)}"
        if (sp.getString("env", null) != env) sp.edit().clear().putString("env", env).apply()
    }

    private fun appVersion(ctx: Context): Long = runCatching {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
    }.getOrDefault(0L)

    fun failed(key: String): Boolean = (sp.getStringSet("fails", emptySet()) ?: emptySet()).contains(key)

    fun addFail(key: String) {
        val s = HashSet(sp.getStringSet("fails", emptySet()) ?: emptySet())
        s.add(key)
        sp.edit().putStringSet("fails", s).apply()
    }

    fun cached(reqKey: String): EncoderChoice? =
        sp.getString("choice:$reqKey", null)?.let { runCatching { EncoderChoice.fromJson(it) }.getOrNull() }
            ?.takeIf { !failed(it.key()) }

    fun cache(reqKey: String, c: EncoderChoice) = sp.edit().putString("choice:$reqKey", c.toJson()).apply()
    fun clearCache(reqKey: String) = sp.edit().remove("choice:$reqKey").apply()

    fun saveLastReport(text: String) {
        runCatching {
            File(ctx.filesDir, "last_compat_report.txt").writeText(text)
            val intent = Intent(EncoderSelector.ACTION_COMPAT_REPORT_UPDATED).apply {
                setPackage(ctx.packageName)
            }
            ctx.sendBroadcast(intent)
        }
    }

    fun readLastReport(): String? =
        runCatching { File(ctx.filesDir, "last_compat_report.txt").takeIf { it.exists() }?.readText() }.getOrNull()
}

// ============================================================
// 4) Selector: capacidades (estático) + probe real (dinámico)
// ============================================================

/**
 * Selecciona y valida el codificador de video de hardware óptimo ejecutando pruebas dinámicas (*probe*) en segundo plano.
 * Ajusta escalones de resolución, FPS (hasta 120) y bitrates sin fallar ni corromper el flujo multimedia.
 */
class EncoderSelector(private val ctx: Context) {

    private val store = CompatStore(ctx)
    private val paint = Paint()

    val chip: ChipInfo = ChipDetector.refine(ChipDetector.detect(), allHwEncoderNames())

    private data class Variant(val profile: Int, val mode: Int, val optional: Boolean)

    fun select(req: CompatRequest): CompatReport {
        var rep = runSelect(req)
        if (rep.choice == null && req.manualMime != null) {
            val fallbackReq = req.copy(manualMime = null)
            val fallbackRep = runSelect(fallbackReq)
            if (fallbackRep.choice != null) {
                return fallbackRep
            }
        }
        return rep
    }

    private fun runSelect(req: CompatRequest): CompatReport {
        check(Looper.myLooper() != Looper.getMainLooper()) { "Llamar fuera del hilo principal" }
        val rejections = mutableListOf<Rejection>()
        val rk = reqKey(req)

        if (req.useCache) store.cached(rk)?.let { cached ->
            val adjusted = cached.copy(
                iframeIntervalSec = req.iframeIntervalSec,
                variableFps = req.variableFps,
            )
            val rep = CompatReport(chip, adjusted, rejections, 0, true)
            runCatching { store.saveLastReport(rep.toText()) }
            return rep
        }

        val mimes: List<String> = if (req.manualMime != null) {
            if (req.manualMime == Mime.APV && Build.VERSION.SDK_INT < 36) {
                rejections += Rejection("-", Mime.APV, "APV requiere Android 16 (API 36)")
                val rep = CompatReport(chip, null, rejections, 0, false)
                runCatching { store.saveLastReport(rep.toText()) }
                return rep
            }
            listOf(req.manualMime)
        } else listOf(Mime.HEVC, Mime.AVC, Mime.AV1)

        // Escalones: primero lo pedido, después se baja fps y por último resolución.
        val tiers = buildList {
            add(1.0 to req.fps)
            if (req.fps > 60) add(1.0 to 60)
            if (req.fps > 45) add(1.0 to 45)
            if (req.fps > 30) add(1.0 to 30)
            add(0.75 to minOf(req.fps, 60))
            add(0.75 to 30)
            add(0.5 to 30)
        }.distinct()

        val candidates = sequence {
            for ((scale, fps) in tiers) {
                for (mime in mimes) {
                    for (info in hwEncoders(mime)) {
                        val caps = runCatching { info.getCapabilitiesForType(mime) }.getOrNull() ?: continue
                        val vc = caps.videoCapabilities ?: continue
                        val align = maxOf(vc.widthAlignment, vc.heightAlignment, 2)
                        val w = alignDown((req.width * scale).roundToInt(), align)
                        val h = alignDown((req.height * scale).roundToInt(), align)

                        val baseErr = baseCheck(caps, w, h, fps)
                        if (baseErr != null) {
                            rejections += Rejection(info.name, mime, "${w}x$h@$fps: $baseErr")
                            continue
                        }
                        val profiles = profilesFor(mime, caps, req.preferredProfile).take(2)
                        if (profiles.isEmpty()) {
                            rejections += Rejection(info.name, mime, "sin perfil usable"); continue
                        }
                        val bitrate = vc.bitrateRange.clamp(req.bitrate ?: defaultBitrate(mime, w, h, fps))
                        val vbr = EncoderCapabilities.BITRATE_MODE_VBR
                        val cbr = EncoderCapabilities.BITRATE_MODE_CBR
                        val modes = listOfNotNull(req.preferredBitrateMode, vbr, cbr).distinct()
                        val variants = buildList {
                            for (m in modes) {
                                add(Variant(profiles[0], m, true))
                                add(Variant(profiles[0], m, false))
                            }
                            if (profiles.size > 1) add(Variant(profiles[1], modes[0], false))
                        }.distinct()
                        for (v in variants) {
                            val c = EncoderChoice(
                                info.name, mime, w, h, fps, v.profile, v.mode, bitrate, v.optional,
                                req.iframeIntervalSec, req.variableFps
                            )
                            val varErr = variantCheck(caps, c)
                            if (varErr != null) {
                                rejections += Rejection(info.name, mime, "${w}x$h@$fps modo=${v.mode}: $varErr")
                                continue
                            }
                            yield(c)
                        }
                    }
                }
            }
        }

        var probes = 0
        for (c in candidates) {
            if (store.failed(c.key())) {
                rejections += Rejection(c.codecName, c.mime, "descartado: falló antes en este sistema"); continue
            }
            if (probes >= req.maxProbes) {
                rejections += Rejection("-", "-", "límite de probes (${req.maxProbes}) alcanzado"); break
            }
            probes++
            val r = probe(c)
            if (r.ok) {
                store.cache(rk, c)
                val rep = CompatReport(chip, c, rejections, probes, false)
                runCatching { store.saveLastReport(rep.toText()) }
                return rep
            }
            rejections += Rejection(c.codecName, c.mime, "probe ${c.width}x${c.height}@${c.fps}: ${r.reason}")
            if (r.persistent) store.addFail(c.key())
        }
        val rep = CompatReport(chip, null, rejections, probes, false)
        runCatching { store.saveLastReport(rep.toText()) }
        return rep
    }

    /** Llamar si configure()/start() falla al grabar de verdad con esta elección. */
    fun reportRuntimeFailure(choice: EncoderChoice, req: CompatRequest) {
        store.addFail(choice.key())
        store.clearCache(reqKey(req))
    }

    // ---------- Verificación estática ----------

    private fun baseCheck(caps: CodecCapabilities, w: Int, h: Int, fps: Int): String? {
        val vc = caps.videoCapabilities ?: return "sin videoCapabilities"
        if (caps.encoderCapabilities == null) return "sin encoderCapabilities"
        if (CodecCapabilities.COLOR_FormatSurface !in caps.colorFormats) return "sin entrada por Surface"
        if (!vc.isSizeSupported(w, h)) return "tamaño no soportado (anchos ${vc.supportedWidths}, altos ${vc.supportedHeights})"
        if (!vc.areSizeAndRateSupported(w, h, fps.toDouble())) return "tamaño+fps no soportado"
        runCatching { vc.getAchievableFrameRatesFor(w, h) }.getOrNull()?.let {
            if (it.upper < fps * 0.9) return "fps alcanzables ${it.upper} < $fps"
        }
        return null
    }

    private fun variantCheck(caps: CodecCapabilities, c: EncoderChoice): String? {
        val ec = caps.encoderCapabilities ?: return "sin encoderCapabilities"
        if (caps.profileLevels.none { it.profile == c.profile }) return "perfil ${c.profile} no soportado"
        if (!ec.isBitrateModeSupported(c.bitrateMode)) return "modo de bitrate no soportado"
        val supported = runCatching { caps.isFormatSupported(buildFormat(c)) }.getOrDefault(true)
        if (!supported && c.optionalKeys) {
            val relaxedSupported = runCatching { caps.isFormatSupported(buildFormat(c.copy(optionalKeys = false))) }.getOrDefault(true)
            if (!relaxedSupported) return "isFormatSupported=false"
        }
        return null
    }

    // ---------- Probe real ----------

    private fun probe(c: EncoderChoice, frames: Int = 40): ProbeResult {
        var codec: MediaCodec? = null
        var surface: Surface? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var muxerStopped = false
        var stage = "crear"
        val tmp = File(ctx.cacheDir, "probe_${System.nanoTime()}.mp4")

        try {
            val cd = MediaCodec.createByCodecName(c.codecName)
            codec = cd
            stage = "configure"
            cd.configure(buildFormat(c), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            surface = cd.createInputSurface()
            stage = "start"
            cd.start()
            stage = "encode"

            val bi = MediaCodec.BufferInfo()
            var track = -1
            var out = 0
            var key = false
            var eos = false
            var latSum = 0.0
            val frameNs = 1_000_000_000L / c.fps
            val deadline = System.nanoTime() + 6_000_000_000L

            fun drain(timeoutUs: Long) {
                while (true) {
                    val idx = cd.dequeueOutputBuffer(bi, timeoutUs)
                    when {
                        idx == MediaCodec.INFO_TRY_AGAIN_LATER -> return
                        idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            stage = "muxer"
                            val m = MediaMuxer(tmp.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                            muxer = m
                            track = m.addTrack(cd.outputFormat)
                            m.start()
                            muxerStarted = true
                            stage = "encode"
                        }
                        idx >= 0 -> {
                            val buf = cd.getOutputBuffer(idx)
                            val isConfig = bi.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                            if (!isConfig && bi.size > 0 && muxerStarted && buf != null) {
                                buf.position(bi.offset)
                                buf.limit(bi.offset + bi.size)
                                muxer!!.writeSampleData(track, buf, bi)
                                out++
                                if (bi.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0) key = true
                            }
                            if (bi.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) eos = true
                            cd.releaseOutputBuffer(idx, false)
                            if (eos) return
                        }
                    }
                }
            }

            for (i in 0 until frames) {
                val t0 = System.nanoTime()
                drawFrame(surface, i, c.width, c.height)
                drain(0)
                val spent = System.nanoTime() - t0
                latSum += spent / 1e6
                val rest = frameNs - spent
                if (rest > 0) Thread.sleep(rest / 1_000_000, (rest % 1_000_000).toInt())
                if (System.nanoTime() > deadline) return ProbeResult(false, "timeout enviando frames", false)
            }
            cd.signalEndOfInputStream()
            while (!eos && System.nanoTime() < deadline) drain(10_000)

            if (!eos) return ProbeResult(false, "el encoder no terminó (sin EOS)", false)
            if (!muxerStarted) return ProbeResult(false, "el encoder no emitió formato de salida", true)
            if (!key) return ProbeResult(false, "sin keyframe en la salida", true)
            if (out < frames * 0.7) return ProbeResult(false, "frames de salida $out/$frames", false)
            val avgMs = latSum / frames
            if (avgMs > frameNs / 1e6 * 1.5) {
                return ProbeResult(false, "demasiado lento: %.1f ms/frame".format(avgMs), false)
            }
            stage = "muxer"
            muxer!!.stop()
            muxerStopped = true
            return ProbeResult(true, "ok (%.1f ms/frame, $out frames)".format(avgMs), false)
        } catch (t: Throwable) {
            val deterministic = stage in setOf("crear", "configure", "start", "muxer")
            return ProbeResult(false, "[$stage] ${t.javaClass.simpleName}: ${t.message}", deterministic)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { surface?.release() }
            runCatching { if (muxerStarted && !muxerStopped) muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { tmp.delete() }
        }
    }

    private fun drawFrame(s: Surface, i: Int, w: Int, h: Int) {
        val canvas: Canvas = try {
            if (Build.VERSION.SDK_INT >= 23) s.lockHardwareCanvas() else s.lockCanvas(null)
        } catch (e: Exception) {
            s.lockCanvas(null)
        }
        try {
            canvas.drawColor(Color.HSVToColor(floatArrayOf((i * 9f) % 360f, 0.7f, 0.9f)))
            paint.color = Color.WHITE
            val x = (i * 17f) % w
            canvas.drawRect(x, h * 0.25f, x + w * 0.1f, h * 0.75f, paint)
        } finally {
            s.unlockCanvasAndPost(canvas)
        }
    }

    // ---------- Utilidades ----------

    private fun reqKey(r: CompatRequest) =
        "${r.width}x${r.height}@${r.fps}|${r.manualMime ?: "auto"}|${r.bitrate ?: 0}|m${r.preferredBitrateMode ?: -1}|p${r.preferredProfile ?: -1}"

    private fun alignDown(v: Int, a: Int) = maxOf(a, (v / a) * a)

    private fun defaultBitrate(mime: String, w: Int, h: Int, fps: Int): Int {
        val bpp = when (mime) {
            Mime.AVC -> 0.13; Mime.HEVC -> 0.08; Mime.AV1 -> 0.07; Mime.APV -> 1.5; else -> 0.12
        }
        val fpsFactor = if (fps > 30) 0.75 else 1.0
        return (w.toLong() * h * fps * bpp * fpsFactor).coerceAtMost(Int.MAX_VALUE.toDouble()).toInt()
    }

    private fun profilesFor(mime: String, caps: CodecCapabilities, preferredProfile: Int?): List<Int> {
        val supported = caps.profileLevels.map { it.profile }.toSet()
        val basePreferred = when (mime) {
            Mime.AVC -> listOf(
                CodecProfileLevel.AVCProfileHigh10,
                CodecProfileLevel.AVCProfileHigh,
                CodecProfileLevel.AVCProfileMain,
                CodecProfileLevel.AVCProfileBaseline,
                CodecProfileLevel.AVCProfileHigh422,
                CodecProfileLevel.AVCProfileHigh444,
                524288, // Constrained High
                65536,  // Constrained Baseline
            )
            Mime.HEVC -> listOf(
                CodecProfileLevel.HEVCProfileMain10,
                CodecProfileLevel.HEVCProfileMain,
                4,    // Main Still
                4096, // Main 10 HDR10
                8192, // Main 10 HDR10+
            )
            Mime.AV1 -> listOf(
                1,    // Main 8
                2,    // Main 10
                4096, // Main 10 HDR10
                8192, // Main 10 HDR10+
            )
            Mime.APV -> listOf(
                1,    // 422-10
                2,    // 444-10
                4,    // 422-12
                4096, // 422-10 HDR10
                8192, // 422-10 HDR10+
            )
            else -> supported.sorted()
        }
        val ordered = if (preferredProfile != null && preferredProfile > 0) {
            listOf(preferredProfile) + basePreferred.filter { it != preferredProfile }
        } else basePreferred
        return ordered.filter { it in supported }
    }

    fun isSoftware(info: MediaCodecInfo): Boolean {
        if (Build.VERSION.SDK_INT >= 29) {
            return info.isSoftwareOnly
        }
        val n = info.name.lowercase()
        return n.startsWith("omx.google.") || ".sw." in n
    }

    private fun rank(info: MediaCodecInfo): Int {
        val n = info.name.lowercase()
        val vendor = ChipDetector.vendorPrefixes(chip.family).any { n.startsWith(it) }
        return (if (vendor) 0 else 10) + (if (n.startsWith("c2.")) 0 else 1)
    }

    private fun hwEncoders(mime: String): List<MediaCodecInfo> =
        MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
            .filter { it.isEncoder && it.supportedTypes.any { t -> t.equals(mime, true) } }
            .filter { Build.VERSION.SDK_INT < 29 || !it.isAlias }
            .filter { !isSoftware(it) }
            .sortedBy { rank(it) }

    private fun allHwEncoderNames(): List<String> =
        MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
            .filter { it.isEncoder && !isSoftware(it) }
            .map { it.name }

    companion object {
        const val ACTION_COMPAT_REPORT_UPDATED = "com.exul.screenrecorder.ACTION_COMPAT_REPORT_UPDATED"

        fun isSoftware(info: MediaCodecInfo): Boolean {
            if (Build.VERSION.SDK_INT >= 29) {
                return info.isSoftwareOnly
            }
            val n = info.name.lowercase()
            return n.startsWith("omx.google.") || ".sw." in n
        }

        fun getLastReportText(ctx: Context): String? =
            runCatching { File(ctx.filesDir, "last_compat_report.txt").takeIf { it.exists() }?.readText() }.getOrNull()

        /** Formato final. optionalKeys=false genera una versión mínima para encoders quisquillosos. */
        fun buildFormat(c: EncoderChoice): MediaFormat =
            MediaFormat.createVideoFormat(c.mime, c.width, c.height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, c.bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, c.fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, c.iframeIntervalSec)
                setInteger(MediaFormat.KEY_BITRATE_MODE, c.bitrateMode)
                if (c.profile > 0) setInteger(MediaFormat.KEY_PROFILE, c.profile)
                if (c.optionalKeys) {
                    if (Build.VERSION.SDK_INT >= 23) {
                        setInteger(MediaFormat.KEY_PRIORITY, 0)
                        setInteger(MediaFormat.KEY_OPERATING_RATE, c.fps)
                    }
                    if (Build.VERSION.SDK_INT >= 24) {
                        setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
                        setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
                    }
                    // OJO: esta clave es LONG (microsegundos), no Int.
                    if (!c.variableFps) {
                        setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 100_000L)
                    }
                    if (Build.VERSION.SDK_INT >= 29 && (c.mime == Mime.AVC || c.mime == Mime.HEVC)) {
                        setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
                    }
                }
            }
    }
}

// ============================================================
// 5) Volcado completo de capacidades (pantalla "Compatibilidad" de la app)
// ============================================================

data class EncoderCaps(
    val name: String,
    val mime: String,
    val hardware: Boolean,
    val vendor: Boolean,
    val surfaceInput: Boolean,
    val profiles: List<String>,
    val bitrateModes: List<String>,
    val bitrateRange: String,
    val maxSize: String,
    val alignment: String,
    val maxInstances: Int,
    val achievableFps1080: String
)

object CapabilityDump {

    fun dump(): List<EncoderCaps> {
        val result = mutableListOf<EncoderCaps>()
        for (info in MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos) {
            if (!info.isEncoder) continue
            for (mime in info.supportedTypes.filter { it.startsWith("video/") }) {
                val caps = runCatching { info.getCapabilitiesForType(mime) }.getOrNull() ?: continue
                val vc = caps.videoCapabilities ?: continue
                val ec = caps.encoderCapabilities
                val hw = !EncoderSelector.isSoftware(info)
                val modes = buildList {
                    if (ec != null) {
                        if (ec.isBitrateModeSupported(EncoderCapabilities.BITRATE_MODE_VBR)) add("VBR")
                        if (ec.isBitrateModeSupported(EncoderCapabilities.BITRATE_MODE_CBR)) add("CBR")
                        if (ec.isBitrateModeSupported(EncoderCapabilities.BITRATE_MODE_CQ)) add("CQ")
                    }
                }
                val fps1080 = runCatching { vc.getAchievableFrameRatesFor(1920, 1080)?.toString() }.getOrNull() ?: "n/d"
                result += EncoderCaps(
                    name = info.name,
                    mime = mime,
                    hardware = hw,
                    vendor = Build.VERSION.SDK_INT >= 29 && info.isVendor,
                    surfaceInput = CodecCapabilities.COLOR_FormatSurface in caps.colorFormats,
                    profiles = caps.profileLevels.map { it.profile }.distinct().map { profileName(mime, it) },
                    bitrateModes = modes,
                    bitrateRange = vc.bitrateRange.toString(),
                    maxSize = "${vc.supportedWidths.upper}x${vc.supportedHeights.upper}",
                    alignment = "${vc.widthAlignment}x${vc.heightAlignment}",
                    maxInstances = caps.maxSupportedInstances,
                    achievableFps1080 = fps1080
                )
            }
        }
        return result
    }

    fun profileName(mime: String, p: Int): String = when (mime) {
        Mime.AVC -> when (p) {
            CodecProfileLevel.AVCProfileBaseline -> "Baseline"
            CodecProfileLevel.AVCProfileMain -> "Main"
            CodecProfileLevel.AVCProfileExtended -> "Extended"
            CodecProfileLevel.AVCProfileHigh -> "High"
            CodecProfileLevel.AVCProfileHigh10 -> "High 10"
            CodecProfileLevel.AVCProfileHigh422 -> "High 4:2:2"
            CodecProfileLevel.AVCProfileHigh444 -> "High 4:4:4"
            65536 -> "Constrained Baseline"
            524288 -> "Constrained High"
            else -> "AVC($p)"
        }
        Mime.HEVC -> when (p) {
            CodecProfileLevel.HEVCProfileMain -> "Main"
            CodecProfileLevel.HEVCProfileMain10 -> "Main 10"
            4 -> "Main Still"
            4096 -> "Main 10 HDR10"
            8192 -> "Main 10 HDR10+"
            else -> "HEVC($p)"
        }
        Mime.AV1 -> when (p) {
            1 -> "Main 8"
            2 -> "Main 10"
            4096 -> "Main 10 HDR10"
            8192 -> "Main 10 HDR10+"
            else -> "AV1($p)"
        }
        else -> "perfil($p)"
    }
}

// ============================================================
// 6) Xiaomi / HyperOS / MIUI: el chip es solo una parte, el sistema también mata servicios
// ============================================================

object XiaomiCompat {

    fun isXiaomiDevice(): Boolean =
        Build.MANUFACTURER.equals("xiaomi", true) ||
            Build.BRAND.lowercase() in setOf("xiaomi", "redmi", "poco")

    fun openAutostartSettings(ctx: Context): Boolean = tryStart(
        ctx,
        Intent().setComponent(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
        )
    )

    fun openBatterySettings(ctx: Context): Boolean = tryStart(
        ctx,
        Intent().setComponent(
            ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
        ).putExtra("package_name", ctx.packageName)
            .putExtra("package_label", ctx.applicationInfo.loadLabel(ctx.packageManager).toString())
    )

    fun openAppDetails(ctx: Context): Boolean = tryStart(
        ctx,
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
    )

    fun openBestAvailable(ctx: Context): Boolean =
        openBatterySettings(ctx) || openAutostartSettings(ctx) || openAppDetails(ctx)

    private fun tryStart(ctx: Context, intent: Intent): Boolean = try {
        ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) {
        false
    }
}
