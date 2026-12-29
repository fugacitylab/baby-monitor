package com.babymonitor.app.model

import org.json.JSONArray
import org.json.JSONObject

enum class AppRole {
    HOME,
    BABY_UNIT,
    PARENT_UNIT
}

enum class NightVisionMode(val label: String, val shortLabel: String) {
    OFF("Standard Day Color", "Day"),
    IR_MONO("Pro IR Monochrome", "IR B&W"),
    COLOR_NIGHT("Starlight Color Night", "Starlight"),
    GREEN_NVG("Green Night Vision", "NVG");

    fun next(): NightVisionMode = when (this) {
        OFF -> IR_MONO
        IR_MONO -> COLOR_NIGHT
        COLOR_NIGHT -> GREEN_NVG
        GREEN_NVG -> OFF
    }

    companion object {
        fun fromName(name: String?): NightVisionMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: OFF
    }
}

enum class PowerProfile(
    val label: String,
    val subtitle: String,
    val targetFps: Int,
    val jpegQuality: Int,
    val maxWidth: Int,
    val maxHeight: Int
) {
    ECO("Eco Overnight", "Max battery • 7 FPS • cool operation", 7, 58, 480, 360),
    BALANCED("Balanced", "All-night sweet spot • 12 FPS", 12, 70, 640, 480),
    HD_PRO("HD Pro", "Sharpest detail • 16 FPS", 16, 82, 640, 480);

    companion object {
        fun fromName(name: String?): PowerProfile =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: BALANCED
    }
}

enum class AudioMonitorMode(val label: String, val subtitle: String) {
    ALWAYS_ON("Always On", "Continuous live nursery audio"),
    VOX("VOX Smart", "Silent until baby stirs or cries (saves battery)"),
    MUTED("Muted", "Visual & alert notifications only");

    fun next(): AudioMonitorMode = when (this) {
        ALWAYS_ON -> VOX
        VOX -> MUTED
        MUTED -> ALWAYS_ON
    }
}

enum class SleepState(val label: String) {
    ASLEEP("Sleeping Peacefully"),
    STIRRING("Stirring"),
    AWAKE("Awake / Active");

    companion object {
        fun fromName(name: String?): SleepState =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: ASLEEP
    }
}

enum class LullabyType(val label: String, val subtitle: String) {
    NONE("Off", "Silent"),
    WHITE_NOISE("White Noise", "Steady soft static"),
    PINK_RAIN("Gentle Rain", "Warm soothing rainfall"),
    OCEAN_WAVES("Ocean Shush", "Rhythmic waves & shushing"),
    WOMB_HEARTBEAT("Womb Heartbeat", "Soft rhythmic 68 BPM heartbeat"),
    TWINKLE("Twinkle Star", "Gentle music-box melody"),
    BRAHMS("Brahms' Lullaby", "Classic bedtime cradle song");

    companion object {
        fun fromName(name: String?): LullabyType =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NONE
    }
}

enum class SensitivityLevel(val label: String, val soundThresholdDb: Float, val motionThreshold: Float) {
    OFF("Off", 999f, 999f),
    LOW("Low", 68f, 25f),
    MEDIUM("Medium", 56f, 14f),
    HIGH("High", 46f, 7f);

    companion object {
        fun fromName(name: String?): SensitivityLevel =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: MEDIUM
    }
}

enum class AlertType(val label: String) {
    CRY("Baby Crying"),
    SOUND("Sound Detected"),
    MOTION("Motion Detected"),
    TEMPERATURE("Room Temperature"),
    LOW_BATTERY("Low Battery"),
    THERMAL("Device Warm"),
    DISCONNECTED("Connection Lost")
}

data class AlertEvent(
    val id: Long = System.currentTimeMillis(),
    val timestampMs: Long = System.currentTimeMillis(),
    val type: AlertType,
    val message: String,
    val intensity: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("timestampMs", timestampMs)
        put("type", type.name)
        put("message", message)
        put("intensity", intensity)
    }

    companion object {
        fun fromJson(json: JSONObject): AlertEvent = AlertEvent(
            id = json.optLong("id", System.currentTimeMillis()),
            timestampMs = json.optLong("timestampMs", System.currentTimeMillis()),
            type = runCatching { AlertType.valueOf(json.optString("type")) }.getOrDefault(AlertType.SOUND),
            message = json.optString("message", "Alert detected"),
            intensity = json.optInt("intensity", 0)
        )
    }
}

enum class CareLogType(val label: String) {
    FEED("Feeding"),
    DIAPER("Diaper"),
    NAP("Nap"),
    MEDS("Medicine / Vitamins")
}

data class CareLogEntry(
    val id: Long = System.currentTimeMillis(),
    val timestampMs: Long = System.currentTimeMillis(),
    val type: CareLogType,
    val note: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("timestampMs", timestampMs)
        put("type", type.name)
        put("note", note)
    }

    companion object {
        fun fromJson(json: JSONObject): CareLogEntry = CareLogEntry(
            id = json.optLong("id", System.currentTimeMillis()),
            timestampMs = json.optLong("timestampMs", System.currentTimeMillis()),
            type = runCatching { CareLogType.valueOf(json.optString("type")) }.getOrDefault(CareLogType.FEED),
            note = json.optString("note", "")
        )

        fun listToJson(list: List<CareLogEntry>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        fun listFromJson(raw: String?): List<CareLogEntry> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        add(fromJson(arr.getJSONObject(i)))
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}

data class TelemetryData(
    val deviceName: String = "Baby Nursery",
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val temperatureCelsius: Float = 22.0f,
    val isAmbientTempSensor: Boolean = false,
    val batteryTempCelsius: Float = 28.0f,
    val thermalThrottled: Boolean = false,
    val soundLevelDb: Float = 24f,
    val isCrying: Boolean = false,
    val motionScore: Float = 0f,
    val ambientLuminance: Int = 128,
    val nightVisionMode: NightVisionMode = NightVisionMode.OFF,
    val autoNightVision: Boolean = true,
    val nightVisionGain: Float = 2.2f,
    val temporalDenoise: Boolean = true,
    val powerProfile: PowerProfile = PowerProfile.BALANCED,
    val torchEnabled: Boolean = false,
    val screenNightlightEnabled: Boolean = false,
    val useFrontCamera: Boolean = false,
    val activeLullaby: LullabyType = LullabyType.NONE,
    val lullabyVolume: Float = 0.55f,
    val lullabyTimerMinutes: Int = 0,
    val autoSootheOnCry: Boolean = false,
    val autoSootheLullaby: LullabyType = LullabyType.WOMB_HEARTBEAT,
    val soundSensitivity: SensitivityLevel = SensitivityLevel.MEDIUM,
    val motionSensitivity: SensitivityLevel = SensitivityLevel.MEDIUM,
    val minSafeTempC: Float = 18.0f,
    val maxSafeTempC: Float = 25.0f,
    val sleepState: SleepState = SleepState.ASLEEP,
    val sleepStateDurationSec: Long = 0L,
    val totalSleepSec: Long = 0L,
    val wakeupCount: Int = 0,
    val connectedParents: Int = 0,
    val connectedWebViewers: Int = 0,
    val fps: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("deviceName", deviceName)
        put("batteryPercent", batteryPercent)
        put("isCharging", isCharging)
        put("temperatureCelsius", temperatureCelsius.toDouble())
        put("isAmbientTempSensor", isAmbientTempSensor)
        put("batteryTempCelsius", batteryTempCelsius.toDouble())
        put("thermalThrottled", thermalThrottled)
        put("soundLevelDb", soundLevelDb.toDouble())
        put("isCrying", isCrying)
        put("motionScore", motionScore.toDouble())
        put("ambientLuminance", ambientLuminance)
        put("nightVisionMode", nightVisionMode.name)
        put("autoNightVision", autoNightVision)
        put("nightVisionGain", nightVisionGain.toDouble())
        put("temporalDenoise", temporalDenoise)
        put("powerProfile", powerProfile.name)
        put("torchEnabled", torchEnabled)
        put("screenNightlightEnabled", screenNightlightEnabled)
        put("useFrontCamera", useFrontCamera)
        put("activeLullaby", activeLullaby.name)
        put("lullabyVolume", lullabyVolume.toDouble())
        put("lullabyTimerMinutes", lullabyTimerMinutes)
        put("autoSootheOnCry", autoSootheOnCry)
        put("autoSootheLullaby", autoSootheLullaby.name)
        put("soundSensitivity", soundSensitivity.name)
        put("motionSensitivity", motionSensitivity.name)
        put("minSafeTempC", minSafeTempC.toDouble())
        put("maxSafeTempC", maxSafeTempC.toDouble())
        put("sleepState", sleepState.name)
        put("sleepStateDurationSec", sleepStateDurationSec)
        put("totalSleepSec", totalSleepSec)
        put("wakeupCount", wakeupCount)
        put("connectedParents", connectedParents)
        put("connectedWebViewers", connectedWebViewers)
        put("fps", fps)
    }

    companion object {
        fun fromJson(json: JSONObject): TelemetryData = TelemetryData(
            deviceName = json.optString("deviceName", "Baby Nursery"),
            batteryPercent = json.optInt("batteryPercent", 100),
            isCharging = json.optBoolean("isCharging", false),
            temperatureCelsius = json.optDouble("temperatureCelsius", 22.0).toFloat(),
            isAmbientTempSensor = json.optBoolean("isAmbientTempSensor", false),
            batteryTempCelsius = json.optDouble("batteryTempCelsius", 28.0).toFloat(),
            thermalThrottled = json.optBoolean("thermalThrottled", false),
            soundLevelDb = json.optDouble("soundLevelDb", 24.0).toFloat(),
            isCrying = json.optBoolean("isCrying", false),
            motionScore = json.optDouble("motionScore", 0.0).toFloat(),
            ambientLuminance = json.optInt("ambientLuminance", 128),
            nightVisionMode = NightVisionMode.fromName(json.optString("nightVisionMode")),
            autoNightVision = json.optBoolean("autoNightVision", true),
            nightVisionGain = json.optDouble("nightVisionGain", 2.2).toFloat(),
            temporalDenoise = json.optBoolean("temporalDenoise", true),
            powerProfile = PowerProfile.fromName(json.optString("powerProfile")),
            torchEnabled = json.optBoolean("torchEnabled", false),
            screenNightlightEnabled = json.optBoolean("screenNightlightEnabled", false),
            useFrontCamera = json.optBoolean("useFrontCamera", false),
            activeLullaby = LullabyType.fromName(json.optString("activeLullaby")),
            lullabyVolume = json.optDouble("lullabyVolume", 0.55).toFloat(),
            lullabyTimerMinutes = json.optInt("lullabyTimerMinutes", 0),
            autoSootheOnCry = json.optBoolean("autoSootheOnCry", false),
            autoSootheLullaby = LullabyType.fromName(json.optString("autoSootheLullaby")),
            soundSensitivity = SensitivityLevel.fromName(json.optString("soundSensitivity")),
            motionSensitivity = SensitivityLevel.fromName(json.optString("motionSensitivity")),
            minSafeTempC = json.optDouble("minSafeTempC", 18.0).toFloat(),
            maxSafeTempC = json.optDouble("maxSafeTempC", 25.0).toFloat(),
            sleepState = SleepState.fromName(json.optString("sleepState")),
            sleepStateDurationSec = json.optLong("sleepStateDurationSec", 0L),
            totalSleepSec = json.optLong("totalSleepSec", 0L),
            wakeupCount = json.optInt("wakeupCount", 0),
            connectedParents = json.optInt("connectedParents", 0),
            connectedWebViewers = json.optInt("connectedWebViewers", 0),
            fps = json.optInt("fps", 0)
        )
    }
}

data class MonitorCommand(
    val action: String,
    val value: String = "",
    val floatValue: Float = 0f,
    val intValue: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("action", action)
        put("value", value)
        put("floatValue", floatValue.toDouble())
        put("intValue", intValue)
    }

    companion object {
        const val SET_NIGHT_VISION = "set_night_vision"
        const val SET_AUTO_NIGHT = "set_auto_night"
        const val SET_NV_GAIN = "set_nv_gain"
        const val SET_TEMPORAL_DENOISE = "set_temporal_denoise"
        const val SET_POWER_PROFILE = "set_power_profile"
        const val TOGGLE_TORCH = "toggle_torch"
        const val TOGGLE_NIGHTLIGHT = "toggle_nightlight"
        const val FLIP_CAMERA = "flip_camera"
        const val PLAY_LULLABY = "play_lullaby"
        const val SET_LULLABY_VOLUME = "set_lullaby_volume"
        const val SET_AUTO_SOOTHE = "set_auto_soothe"
        const val SET_SOUND_SENSITIVITY = "set_sound_sensitivity"
        const val SET_MOTION_SENSITIVITY = "set_motion_sensitivity"
        const val SET_SAFE_TEMP_RANGE = "set_safe_temp_range"

        fun fromJson(json: JSONObject): MonitorCommand = MonitorCommand(
            action = json.optString("action", ""),
            value = json.optString("value", ""),
            floatValue = json.optDouble("floatValue", 0.0).toFloat(),
            intValue = json.optInt("intValue", 0)
        )
    }
}

data class DiscoveredUnit(
    val name: String,
    val host: String,
    val streamPort: Int,
    val webPort: Int
)

data class PairingInfo(
    val host: String,
    val streamPort: Int,
    val pin: String,
    val name: String = "Baby Nursery"
)
