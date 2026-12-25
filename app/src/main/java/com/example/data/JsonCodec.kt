package com.example.data

import org.json.JSONArray
import org.json.JSONObject

object JsonCodec {

    fun encodeClips(clips: List<VideoClip>): String {
        val arr = JSONArray()
        for (clip in clips) {
            arr.put(
                JSONObject().apply {
                    put("id", clip.id)
                    put("uri", clip.uriString)
                    put("name", clip.displayName)
                    put("dur", clip.durationMs)
                    put("w", clip.width)
                    put("h", clip.height)
                    put("rot", clip.rotationDegrees)
                    put("sz", clip.fileSizeBytes)
                    put("br", clip.bitrateBps)
                    put("fps", clip.fps)
                    put("ts", clip.trimStartMs)
                    put("te", clip.trimEndMs)
                    put("spd", clip.speed.toDouble())
                    put("vol", clip.volume.toDouble())
                    put("mute", clip.isMuted)
                    put("urot", clip.userRotationDegrees)
                    put("fh", clip.flipHorizontal)
                    put("fv", clip.flipVertical)
                    put("fx", clip.effectPreset.id)
                    put("fxi", clip.effectIntensity.toDouble())
                    put("tr", clip.transitionAfter.id)
                    put("trd", clip.transitionDurationMs)
                    put("cg", JSONObject().apply {
                        put("b", clip.colorGrade.brightness.toDouble())
                        put("c", clip.colorGrade.contrast.toDouble())
                        put("s", clip.colorGrade.saturation.toDouble())
                        put("h", clip.colorGrade.hue.toDouble())
                        put("t", clip.colorGrade.temperature.toDouble())
                        put("z", clip.colorGrade.zoom.toDouble())
                    })
                }
            )
        }
        return arr.toString()
    }

    fun decodeClips(json: String): List<VideoClip> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val cgObj = o.optJSONObject("cg")
                    val dur = o.optLong("dur", 1000L).coerceAtLeast(300L)
                    add(
                        VideoClip(
                            id = o.optString("id"),
                            uriString = o.optString("uri"),
                            displayName = o.optString("name", "ویدیو"),
                            durationMs = dur,
                            width = o.optInt("w", 1080),
                            height = o.optInt("h", 1920),
                            rotationDegrees = o.optInt("rot", 0),
                            fileSizeBytes = o.optLong("sz", 0L).coerceAtLeast(0L),
                            bitrateBps = o.optLong("br", 0L).coerceAtLeast(0L),
                            fps = o.optInt("fps", 30).coerceIn(10, 120),
                            trimStartMs = o.optLong("ts", 0L).coerceIn(0L, dur),
                            trimEndMs = o.optLong("te", dur).coerceIn(0L, dur),
                            speed = o.optDouble("spd", 1.0).toFloat().coerceIn(0.25f, 4f),
                            volume = o.optDouble("vol", 1.0).toFloat().coerceIn(0f, 1.5f),
                            isMuted = o.optBoolean("mute", false),
                            userRotationDegrees = o.optInt("urot", 0),
                            flipHorizontal = o.optBoolean("fh", false),
                            flipVertical = o.optBoolean("fv", false),
                            effectPreset = EffectPreset.fromId(o.optString("fx", "none")),
                            effectIntensity = o.optDouble("fxi", 1.0).toFloat().coerceIn(0f, 1f),
                            transitionAfter = TransitionType.fromId(o.optString("tr", "cut")),
                            transitionDurationMs = o.optLong("trd", 600L).coerceIn(250L, 2000L),
                            colorGrade = if (cgObj != null) {
                                ColorGrade(
                                    brightness = cgObj.optDouble("b", 0.0).toFloat(),
                                    contrast = cgObj.optDouble("c", 0.0).toFloat(),
                                    saturation = cgObj.optDouble("s", 0.0).toFloat(),
                                    hue = cgObj.optDouble("h", 0.0).toFloat(),
                                    temperature = cgObj.optDouble("t", 0.0).toFloat(),
                                    zoom = cgObj.optDouble("z", 1.0).toFloat().coerceIn(1f, 2f)
                                )
                            } else ColorGrade()
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeMeta(project: VideoProject): String {
        return JSONObject().apply {
            put("aspect", project.aspectRatio.id)
            put("fillCrop", project.fillCropFrame)
            put("overlay", JSONObject().apply {
                put("en", project.textOverlay.enabled)
                put("txt", project.textOverlay.text)
                put("col", project.textOverlay.colorHex)
                put("pill", project.textOverlay.showBackgroundPill)
                put("sz", project.textOverlay.fontSizeSp.toDouble())
                put("pos", project.textOverlay.position.id)
            })
            project.backgroundAudio?.let { audio ->
                put("audio", JSONObject().apply {
                    put("uri", audio.uriString)
                    put("name", audio.displayName)
                    put("vol", audio.volume.toDouble())
                    put("loop", audio.loop)
                })
            }
            put("export", JSONObject().apply {
                put("mode", project.exportConfig.mode.id)
                put("res", project.exportConfig.resolution.id)
                put("codec", project.exportConfig.codec.id)
                put("fps", project.exportConfig.fps)
                put("qual", project.exportConfig.quality.id)
            })
        }.toString()
    }

    fun applyMeta(base: VideoProject, metaJson: String): VideoProject {
        if (metaJson.isBlank()) return base
        return runCatching {
            val o = JSONObject(metaJson)
            val ov = o.optJSONObject("overlay")
            val au = o.optJSONObject("audio")
            val ex = o.optJSONObject("export")
            base.copy(
                aspectRatio = AspectRatioPreset.fromId(o.optString("aspect", "original")),
                fillCropFrame = o.optBoolean("fillCrop", true),
                textOverlay = if (ov != null) {
                    TextOverlayConfig(
                        enabled = ov.optBoolean("en", false),
                        text = ov.optString("txt", ""),
                        colorHex = ov.optLong("col", 0xFFFFFFFF),
                        showBackgroundPill = ov.optBoolean("pill", true),
                        fontSizeSp = ov.optDouble("sz", 26.0).toFloat(),
                        position = TextPosition.fromId(ov.optString("pos", "bottom"))
                    )
                } else TextOverlayConfig(),
                backgroundAudio = au?.let {
                    AudioTrackConfig(
                        uriString = it.optString("uri"),
                        displayName = it.optString("name", "موسیقی"),
                        volume = it.optDouble("vol", 0.6).toFloat(),
                        loop = it.optBoolean("loop", true)
                    )
                },
                exportConfig = if (ex != null) {
                    ExportConfig(
                        mode = ExportMode.fromId(ex.optString("mode", "original_fast")),
                        resolution = ExportResolution.fromId(ex.optString("res", "original")),
                        codec = ExportCodec.fromId(ex.optString("codec", "h264")),
                        fps = ex.optInt("fps", 0),
                        quality = ExportQuality.fromId(ex.optString("qual", "source"))
                    )
                } else ExportConfig()
            )
        }.getOrDefault(base)
    }
}
