package com.example.krishisetuapp

import kotlin.math.roundToInt

data class CropRecommendation(
    val cropName: String,
    val score: Int,
    val confidence: Int,
    val summary: String,
    val reasons: List<String>
)

data class CropRecommendationBundle(
    val headline: String,
    val weatherSummary: String,
    val fertilizerAdvice: String,
    val recommendations: List<CropRecommendation>
)

private data class CropProfile(
    val name: String,
    val nRange: ClosedFloatingPointRange<Float>,
    val pRange: ClosedFloatingPointRange<Float>,
    val kRange: ClosedFloatingPointRange<Float>,
    val phRange: ClosedFloatingPointRange<Float>,
    val moistureRange: ClosedFloatingPointRange<Float>,
    val temperatureRange: ClosedFloatingPointRange<Float>,
    val soilTypes: Set<String>
)

object CropRecommendationEngine {

    private val cropProfiles = listOf(
        CropProfile(
            name = "Rice",
            nRange = 70f..120f,
            pRange = 30f..60f,
            kRange = 30f..60f,
            phRange = 5.0f..6.8f,
            moistureRange = 60f..100f,
            temperatureRange = 20f..35f,
            soilTypes = setOf("Clay", "Loamy", "Silt")
        ),
        CropProfile(
            name = "Wheat",
            nRange = 55f..95f,
            pRange = 25f..50f,
            kRange = 20f..45f,
            phRange = 6.0f..7.5f,
            moistureRange = 35f..65f,
            temperatureRange = 15f..28f,
            soilTypes = setOf("Loamy", "Clay")
        ),
        CropProfile(
            name = "Maize",
            nRange = 50f..90f,
            pRange = 20f..45f,
            kRange = 20f..45f,
            phRange = 5.5f..7.5f,
            moistureRange = 40f..70f,
            temperatureRange = 20f..34f,
            soilTypes = setOf("Loamy", "Sandy")
        ),
        CropProfile(
            name = "Sugarcane",
            nRange = 90f..140f,
            pRange = 30f..60f,
            kRange = 45f..90f,
            phRange = 6.0f..8.0f,
            moistureRange = 55f..90f,
            temperatureRange = 24f..38f,
            soilTypes = setOf("Loamy", "Clay", "Peaty")
        ),
        CropProfile(
            name = "Cotton",
            nRange = 40f..80f,
            pRange = 20f..40f,
            kRange = 30f..60f,
            phRange = 5.8f..8.0f,
            moistureRange = 35f..65f,
            temperatureRange = 22f..36f,
            soilTypes = setOf("Loamy", "Clay", "Saline")
        ),
        CropProfile(
            name = "Tomato",
            nRange = 40f..80f,
            pRange = 25f..50f,
            kRange = 40f..80f,
            phRange = 6.0f..7.0f,
            moistureRange = 40f..70f,
            temperatureRange = 18f..30f,
            soilTypes = setOf("Loamy", "Sandy")
        ),
        CropProfile(
            name = "Potato",
            nRange = 50f..90f,
            pRange = 35f..60f,
            kRange = 50f..100f,
            phRange = 5.0f..6.5f,
            moistureRange = 45f..75f,
            temperatureRange = 15f..26f,
            soilTypes = setOf("Loamy", "Silt", "Peaty")
        ),
        CropProfile(
            name = "Chickpea",
            nRange = 20f..50f,
            pRange = 20f..45f,
            kRange = 20f..40f,
            phRange = 6.0f..8.0f,
            moistureRange = 20f..50f,
            temperatureRange = 18f..30f,
            soilTypes = setOf("Loamy", "Sandy", "Saline")
        ),
        CropProfile(
            name = "Banana",
            nRange = 80f..140f,
            pRange = 25f..55f,
            kRange = 80f..140f,
            phRange = 5.5f..7.5f,
            moistureRange = 60f..90f,
            temperatureRange = 24f..35f,
            soilTypes = setOf("Loamy", "Peaty")
        ),
        CropProfile(
            name = "Pomegranate",
            nRange = 30f..70f,
            pRange = 20f..40f,
            kRange = 25f..55f,
            phRange = 5.5f..7.5f,
            moistureRange = 25f..55f,
            temperatureRange = 20f..35f,
            soilTypes = setOf("Loamy", "Sandy", "Saline")
        )
    )

    fun build(
        predictedN: Float?,
        predictedP: Float?,
        predictedK: Float?,
        ph: Float?,
        temperature: Float?,
        moisture: Float?,
        soilType: String?,
        weather: WeatherSnapshot?
    ): CropRecommendationBundle? {
        val n = predictedN ?: return null
        val p = predictedP ?: return null
        val k = predictedK ?: return null

        val scored = cropProfiles.map { profile ->
            val nScore = closenessScore(n, profile.nRange, 40f)
            val pScore = closenessScore(p, profile.pRange, 20f)
            val kScore = closenessScore(k, profile.kRange, 30f)
            val phScore = ph?.let { closenessScore(it, profile.phRange, 1.5f) } ?: 0.7f
            val moistureScore = moisture?.let { closenessScore(it, profile.moistureRange, 20f) } ?: 0.7f
            val temperatureScore = temperature?.let { closenessScore(it, profile.temperatureRange, 8f) } ?: 0.7f
            val soilScore = when {
                soilType.isNullOrBlank() -> 0.6f
                profile.soilTypes.contains(soilType) -> 1f
                else -> 0.45f
            }

            var score = (
                nScore * 0.30f +
                    pScore * 0.18f +
                    kScore * 0.22f +
                    phScore * 0.10f +
                    moistureScore * 0.08f +
                    temperatureScore * 0.07f +
                    soilScore * 0.05f
                ) * 100f

            val reasons = mutableListOf<String>()
            reasons += npkReason(profile.name, n, p, k, nScore, pScore, kScore)

            ph?.let {
                reasons += if (phScore >= 0.8f) {
                    "pH is in a workable range for ${profile.name.lowercase()}."
                } else {
                    "pH is not ideal, so nutrient uptake may limit ${profile.name.lowercase()}."
                }
            }

            if (!soilType.isNullOrBlank()) {
                reasons += if (soilScore >= 0.95f) {
                    "$soilType soil is a good fit for ${profile.name.lowercase()}."
                } else {
                    "$soilType soil is not the strongest match for ${profile.name.lowercase()}."
                }
            }

            val weatherNote = weatherAdjustment(profile.name, weather)
            score += weatherNote.scoreDelta
            reasons += weatherNote.reason

            val boundedScore = score.coerceIn(35f, 98f)
            val confidence = (
                boundedScore * 0.72f +
                    nScore * 12f +
                    pScore * 8f +
                    kScore * 8f
                ).roundToInt().coerceIn(45, 98)

            CropRecommendation(
                cropName = profile.name,
                score = boundedScore.roundToInt(),
                confidence = confidence,
                summary = summaryForScore(boundedScore),
                reasons = reasons.distinct().take(4)
            )
        }.sortedByDescending { it.score }

        val topRecommendations = scored.take(3)
        val topNames = topRecommendations.joinToString(", ") { it.cropName }

        return CropRecommendationBundle(
            headline = "$topNames look strongest for this NPK profile.",
            weatherSummary = weatherSummary(weather),
            fertilizerAdvice = fertilizerAdvice(n = n, p = p, k = k, ph = ph, weather = weather),
            recommendations = topRecommendations
        )
    }

    private fun closenessScore(
        value: Float,
        range: ClosedFloatingPointRange<Float>,
        tolerance: Float
    ): Float {
        return when {
            value in range -> 1f
            value < range.start -> (1f - ((range.start - value) / tolerance)).coerceIn(0f, 1f)
            else -> (1f - ((value - range.endInclusive) / tolerance)).coerceIn(0f, 1f)
        }
    }

    private fun npkReason(
        cropName: String,
        n: Float,
        p: Float,
        k: Float,
        nScore: Float,
        pScore: Float,
        kScore: Float
    ): String {
        val strongest = listOf(
            "nitrogen" to nScore,
            "phosphorus" to pScore,
            "potassium" to kScore
        ).maxByOrNull { it.second }?.first ?: "NPK"

        return when {
            nScore >= 0.82f && pScore >= 0.82f && kScore >= 0.82f ->
                "NPK balance is strong for ${cropName.lowercase()} (${n.roundToInt()}-${p.roundToInt()}-${k.roundToInt()})."
            nScore <= 0.45f || pScore <= 0.45f || kScore <= 0.45f ->
                "One or more nutrients sit away from the ideal band for ${cropName.lowercase()}."
            else ->
                "$strongest is the best nutrient match for ${cropName.lowercase()} in this profile."
        }
    }

    private data class WeatherNote(val scoreDelta: Float, val reason: String)

    private fun weatherAdjustment(cropName: String, weather: WeatherSnapshot?): WeatherNote {
        if (weather == null) {
            return WeatherNote(
                scoreDelta = 0f,
                reason = "No live weather adjustment was applied."
            )
        }

        val rainyCrops = setOf("Rice", "Sugarcane", "Banana")
        val dryStableCrops = setOf("Chickpea", "Cotton", "Pomegranate")
        val coolCrops = setOf("Wheat", "Potato", "Tomato")

        return when {
            weather.rainExpectedSoon && cropName in rainyCrops -> WeatherNote(
                scoreDelta = 7f,
                reason = "Upcoming wet weather supports ${cropName.lowercase()}."
            )
            weather.rainExpectedSoon && cropName !in rainyCrops -> WeatherNote(
                scoreDelta = if (cropName in setOf("Tomato", "Potato", "Cotton")) -7f else -3f,
                reason = "Rain risk may reduce field suitability for ${cropName.lowercase()}."
            )
            weather.temperatureC <= 24f && cropName in coolCrops -> WeatherNote(
                scoreDelta = 6f,
                reason = "Current temperature pattern is friendly for ${cropName.lowercase()}."
            )
            weather.temperatureC >= 32f && cropName in setOf("Maize", "Sugarcane", "Banana") -> WeatherNote(
                scoreDelta = 5f,
                reason = "Warm conditions still support ${cropName.lowercase()}."
            )
            weather.temperatureC >= 32f && cropName in coolCrops -> WeatherNote(
                scoreDelta = -5f,
                reason = "Heat may stress ${cropName.lowercase()} in this window."
            )
            !weather.rainExpectedSoon && cropName in dryStableCrops -> WeatherNote(
                scoreDelta = 4f,
                reason = "A drier weather window helps ${cropName.lowercase()} management."
            )
            else -> WeatherNote(
                scoreDelta = 0f,
                reason = "Weather is neutral for ${cropName.lowercase()} right now."
            )
        }
    }

    private fun weatherSummary(weather: WeatherSnapshot?): String {
        return if (weather == null) {
            "Ranked from stored NPK, pH, soil type, moisture, and temperature."
        } else {
            "Adjusted for ${weather.conditionLabel.lowercase()} weather, ${weather.temperatureC.roundToInt()}°C temperature, and ${weather.totalRainMmNext48h.roundToInt()} mm rain outlook."
        }
    }

    private fun fertilizerAdvice(
        n: Float,
        p: Float,
        k: Float,
        ph: Float?,
        weather: WeatherSnapshot?
    ): String {
        val advice = mutableListOf<String>()

        when {
            n < 40f -> advice += "Nitrogen is on the lower side, so use split nitrogen feeding instead of one heavy dose."
            n > 110f -> advice += "Nitrogen is already high, so avoid extra urea unless crop symptoms clearly show need."
        }

        when {
            p < 20f -> advice += "Phosphorus looks low, so basal phosphorus or compost-enriched input can help root growth."
            p > 60f -> advice += "Phosphorus is already elevated, so avoid over-applying DAP or similar fertilizer."
        }

        when {
            k < 25f -> advice += "Potassium is low, so add potash-rich input to support stress tolerance and fruiting."
            k > 90f -> advice += "Potassium is already strong, so keep future potash applications moderate."
        }

        ph?.let {
            when {
                it < 5.5f -> advice += "The soil is acidic, so liming or organic matter can improve nutrient availability."
                it > 7.8f -> advice += "The soil is alkaline, so micronutrient lockout is possible and fertilizer timing matters."
            }
        }

        if (weather?.rainExpectedSoon == true) {
            advice += "Rain is likely soon, so avoid one-shot fertilizer application and prefer smaller split doses."
        }

        return if (advice.isEmpty()) {
            "NPK looks reasonably balanced. Stay with moderate split fertilizer use and continue monitoring the next reading."
        } else {
            advice.joinToString(" ")
        }
    }

    private fun summaryForScore(score: Float): String {
        return when {
            score >= 88f -> "Strong overall fit"
            score >= 76f -> "Good field match"
            score >= 64f -> "Usable with care"
            else -> "Lower-priority option"
        }
    }
}
