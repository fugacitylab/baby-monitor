package com.babymonitor.app.model

import org.json.JSONObject

enum class AppRole {
    HOME,
    BABY_UNIT,
    PARENT_UNIT
}

enum class NightVisionMode(val label: String, val shortLabel: String) {
    OFF("Standard Color", "Day"),
    IR_MONO("IR Monochrome", "IR B&W"),
    GREEN_NVG("Green Night Vision", "NVG");

    fun next(): NightVisionMode = when (this) {
        OFF -> IR_MONO
        IR_MONO -> GREEN_NVG
        GREEN_NVG -> OFF
    }

    companion object {
        fun fromName(name: String?): NightVisionMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: OFF
    }
}

enum class LullabyType(val label: String, val subtitle: String) {
    NONE("Off", "Silent"),
    WHITE_NOISE("White Noise", "Steady soft static"),
    PINK_RAIN("Gentle Rain", "Warm soothing rainfall"),
    OCEAN_WAVES("Ocean Shush", "Rhythmic waves & shushing"),
    WOMB_HEARTBEAT("Womb Heartbeat", "Soft rhythmic heartbeat"),
    TWINKLE("Twinkle Star", "Gentle music-box melody"),
    BRAHMS("Brahms' Lullaby", "Classic bedtime cradle song");

    companion object {
        fun fromName(name: String?): LullabyType =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NONE
    }
}

enum class SensitivityLevel(val label: String, val soundThresholdDb: Float, val motionThreshold: Float) {
    OFF("Off", 999f, 999f),
    LOW("Low", 68f, 26f),
    MEDIUM("Medium", 56f, 15f),
    HIGH("High", 46f, 8f);

    companion object {
        fun fromName(name: String?): SensitivityLevel =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: MEDIUM
    }
}

enum class AlertType(val label: String) {
    SOUND("Cry / Sound"),
    MOTION("Motion"),
    LOW_BATTERY("Low Battery"),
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

data class TelemetryData(
    val deviceName: String = "Baby Nursery",
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val temperatureCelsius: Float = 22.0f,
    val isAmbientTempSensor: Boolean = false,
    val soundLevelDb: Float = 25f,
    val motionScore: Float = 0f,
    val ambientLuminance: Int = 128,
    val nightVisionMode: NightVisionMode = NightVisionMode.OFF,
    val autoNightVision: Boolean = true,
    val nightVisionGain: Float = 2.2f,
    val torchEnabled: Boolean = false,
    val screenNightlightEnabled: Boolean = false,
    val useFrontCamera: Boolean = false,
    val activeLullaby: LullabyType = LullabyType.NONE,
    val lullabyVolume: Float = 0.55f,
    val lullabyTimerMinutes: Int = 0,
    val soundSensitivity: SensitivityLevel = SensitivityLevel.MEDIUM,
    val motionSensitivity: SensitivityLevel = SensitivityLevel.MEDIUM,
    val connectedParents: Int = 0,
    val fps: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("deviceName", deviceName)
        put("batteryPercent", batteryPercent)
        put("isCharging", isCharging)
        put("temperatureCelsius", temperatureCelsius.toDouble())
        put("isAmbientTempSensor", isAmbientTempSensor)
        put("soundLevelDb", soundLevelDb.toDouble())
        put("motionScore", motionScore.toDouble())
        put("ambientLuminance", ambientLuminance)
        put("nightVisionMode", nightVisionMode.name)
        put("autoNightVision", autoNightVision)
        put("nightVisionGain", nightVisionGain.toDouble())
        put("torchEnabled", torchEnabled)
        put("screenNightlightEnabled", screenNightlightEnabled)
        put("useFrontCamera", useFrontCamera)
        put("activeLullaby", activeLullaby.name)
        put("lullabyVolume", lullabyVolume.toDouble())
        put("lullabyTimerMinutes", lullabyTimerMinutes)
        put("soundSensitivity", soundSensitivity.name)
        put("motionSensitivity", motionSensitivity.name)
        put("connectedParents", connectedParents)
        put("fps", fps)
    }

    companion object {
        fun fromJson(json: JSONObject): TelemetryData = TelemetryData(
            deviceName = json.optString("deviceName", "Baby Nursery"),
            batteryPercent = json.optInt("batteryPercent", 100),
            isCharging = json.optBoolean("isCharging", false),
            temperatureCelsius = json.optDouble("temperatureCelsius", 22.0).toFloat(),
            isAmbientTempSensor = json.optBoolean("isAmbientTempSensor", false),
            soundLevelDb = json.optDouble("soundLevelDb", 25.0).toFloat(),
            motionScore = json.optDouble("motionScore", 0.0).toFloat(),
            ambientLuminance = json.optInt("ambientLuminance", 128),
            nightVisionMode = NightVisionMode.fromName(json.optString("nightVisionMode")),
            autoNightVision = json.optBoolean("autoNightVision", true),
            nightVisionGain = json.optDouble("nightVisionGain", 2.2).toFloat(),
            torchEnabled = json.optBoolean("torchEnabled", false),
            screenNightlightEnabled = json.optBoolean("screenNightlightEnabled", false),
            useFrontCamera = json.optBoolean("useFrontCamera", false),
            activeLullaby = LullabyType.fromName(json.optString("activeLullaby")),
            lullabyVolume = json.optDouble("lullabyVolume", 0.55).toFloat(),
            lullabyTimerMinutes = json.optInt("lullabyTimerMinutes", 0),
            soundSensitivity = SensitivityLevel.fromName(json.optString("soundSensitivity")),
            motionSensitivity = SensitivityLevel.fromName(json.optString("motionSensitivity")),
            connectedParents = json.optInt("connectedParents", 0),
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
        const val TOGGLE_TORCH = "toggle_torch"
        const val TOGGLE_NIGHTLIGHT = "toggle_nightlight"
        const val FLIP_CAMERA = "flip_camera"
        const val PLAY_LULLABY = "play_lullaby"
        const val SET_LULLABY_VOLUME = "set_lullaby_volume"
        const val SET_SOUND_SENSITIVITY = "set_sound_sensitivity"
        const val SET_MOTION_SENSITIVITY = "set_motion_sensitivity"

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
