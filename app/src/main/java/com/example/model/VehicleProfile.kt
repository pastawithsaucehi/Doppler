package com.example.model

import androidx.annotation.StringRes
import com.example.R

enum class TerrainType {
    CITY_AVENUE,
    HIGHWAY_VALLEY,
    MOUNTAIN_PASS,
    CANYON_CORRIDOR,
    CIRCUIT_TRACK,
    RIDGE_SURVEY,
}

enum class VehicleProfile(
    val id: String,
    @StringRes val labelRes: Int,
    val baseFreqHz: Float,
    val secondarySirenHz: Float,
    val sirenRateHz: Float,
    val harmonicMultipliers: FloatArray,
    val harmonicWeights: FloatArray,
    val noiseWeight: Float,
    val defaultSpeedMs: Float,
    val defaultDistanceM: Float,
    val maxSpecFreqHz: Float,
    val terrainType: TerrainType,
    val accentHex: Long,
) {
    AMBULANCE(
        id = "ambulance",
        labelRes = R.string.vehicle_ambulance,
        baseFreqHz = 660f,
        secondarySirenHz = 880f,
        sirenRateHz = 1.5f,
        harmonicMultipliers = floatArrayOf(1.0f, 2.0f),
        harmonicWeights = floatArrayOf(1.0f, 0.28f),
        noiseWeight = 0.08f,
        defaultSpeedMs = 32f,
        defaultDistanceM = 18f,
        maxSpecFreqHz = 2200f,
        terrainType = TerrainType.CITY_AVENUE,
        accentHex = 0xFFFB7185,
    ),
    NORMAL_CAR(
        id = "normal_car",
        labelRes = R.string.vehicle_car,
        baseFreqHz = 140f,
        secondarySirenHz = 140f,
        sirenRateHz = 0f,
        harmonicMultipliers = floatArrayOf(1.0f, 2.0f, 3.0f),
        harmonicWeights = floatArrayOf(1.0f, 0.52f, 0.24f),
        noiseWeight = 0.25f,
        defaultSpeedMs = 30f,
        defaultDistanceM = 15f,
        maxSpecFreqHz = 1400f,
        terrainType = TerrainType.HIGHWAY_VALLEY,
        accentHex = 0xFF38BDF8,
    ),
    AIRPLANE(
        id = "airplane",
        labelRes = R.string.vehicle_airplane,
        baseFreqHz = 125f,
        secondarySirenHz = 125f,
        sirenRateHz = 0f,
        harmonicMultipliers = floatArrayOf(1.0f, 2.0f, 3.0f, 4.0f),
        harmonicWeights = floatArrayOf(1.0f, 0.55f, 0.30f, 0.16f),
        noiseWeight = 0.30f,
        defaultSpeedMs = 75f,
        defaultDistanceM = 45f,
        maxSpecFreqHz = 1600f,
        terrainType = TerrainType.MOUNTAIN_PASS,
        accentHex = 0xFF34D399,
    ),
    JET(
        id = "jet",
        labelRes = R.string.vehicle_jet,
        baseFreqHz = 420f,
        secondarySirenHz = 420f,
        sirenRateHz = 0f,
        harmonicMultipliers = floatArrayOf(1.0f, 2.0f),
        harmonicWeights = floatArrayOf(1.0f, 0.36f),
        noiseWeight = 0.52f,
        defaultSpeedMs = 240f,
        defaultDistanceM = 55f,
        maxSpecFreqHz = 2600f,
        terrainType = TerrainType.CANYON_CORRIDOR,
        accentHex = 0xFFFB923C,
    ),
    F1_CAR(
        id = "f1_car",
        labelRes = R.string.vehicle_f1,
        baseFreqHz = 360f,
        secondarySirenHz = 360f,
        sirenRateHz = 0f,
        harmonicMultipliers = floatArrayOf(1.0f, 2.0f, 3.0f),
        harmonicWeights = floatArrayOf(1.0f, 0.55f, 0.26f),
        noiseWeight = 0.16f,
        defaultSpeedMs = 90f,
        defaultDistanceM = 12f,
        maxSpecFreqHz = 2200f,
        terrainType = TerrainType.CIRCUIT_TRACK,
        accentHex = 0xFFF43F5E,
    ),
    DRONE(
        id = "drone",
        labelRes = R.string.vehicle_drone,
        baseFreqHz = 240f,
        secondarySirenHz = 240f,
        sirenRateHz = 0f,
        harmonicMultipliers = floatArrayOf(1.0f, 2.0f, 3.0f),
        harmonicWeights = floatArrayOf(1.0f, 0.48f, 0.22f),
        noiseWeight = 0.12f,
        defaultSpeedMs = 24f,
        defaultDistanceM = 14f,
        maxSpecFreqHz = 1600f,
        terrainType = TerrainType.RIDGE_SURVEY,
        accentHex = 0xFFA78BFA,
    );

    fun currentEmittedFreq(timeSeconds: Float): Float {
        if (this == AMBULANCE) {
            val cycle = (timeSeconds * sirenRateHz) % 1.0f
            val blend = if (cycle < 0.44f) {
                0f
            } else if (cycle < 0.50f) {
                (cycle - 0.44f) / 0.06f
            } else if (cycle < 0.94f) {
                1f
            } else {
                1f - (cycle - 0.94f) / 0.06f
            }
            return baseFreqHz + (secondarySirenHz - baseFreqHz) * blend
        }
        return baseFreqHz
    }
}
