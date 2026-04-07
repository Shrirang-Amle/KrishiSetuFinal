package com.example.krishisetuapp

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

private const val SOIL_RECORDS_COLLECTION = "soil_records"

data class SoilRecordSnapshot(
    val userId: String,
    val predictedN: Float,
    val predictedP: Float,
    val predictedK: Float,
    val phValue: Float,
    val soilType: String,
    val soilColor: String?,
    val moisture: Float,
    val temperature: Float,
    val cropsList: List<String>,
    val timestamp: Long
)

data class SoilRecordWrite(
    val userId: String,
    val predictedN: Float,
    val predictedP: Float,
    val predictedK: Float,
    val phValue: Float,
    val soilType: String?,
    val soilColor: String?,
    val moisture: Float,
    val temperature: Float,
    val recommendedCrops: List<String>,
    val timestamp: Long = System.currentTimeMillis()
)

suspend fun saveSoilRecord(record: SoilRecordWrite) {
    val payload = hashMapOf(
        "user_id" to record.userId,
        "predicted_N" to record.predictedN.toDouble(),
        "predicted_P" to record.predictedP.toDouble(),
        "predicted_K" to record.predictedK.toDouble(),
        "ph" to record.phValue.toDouble(),
        "soil_type" to (record.soilType ?: "Unknown"),
        "soil_color" to record.soilColor,
        "moisture" to record.moisture.toDouble(),
        "temperature" to record.temperature.toDouble(),
        "recommended_crops" to record.recommendedCrops,
        "timestamp" to record.timestamp,
        "created_at" to record.timestamp,
        "recommendation_source" to "npk_engine"
    )

    FirebaseFirestore.getInstance()
        .collection(SOIL_RECORDS_COLLECTION)
        .add(payload)
        .await()
}

suspend fun fetchLatestSoilRecordForUser(userId: String): SoilRecordSnapshot? {
    val snapshot = FirebaseFirestore.getInstance()
        .collection(SOIL_RECORDS_COLLECTION)
        .whereEqualTo("user_id", userId)
        .get()
        .await()

    val latestDoc = snapshot.documents.maxByOrNull {
        it.getLong("timestamp") ?: it.getLong("created_at") ?: 0L
    } ?: return null

    return SoilRecordSnapshot(
        userId = latestDoc.getString("user_id") ?: userId,
        predictedN = latestDoc.getDouble("predicted_N")?.toFloat() ?: 0f,
        predictedP = latestDoc.getDouble("predicted_P")?.toFloat() ?: 0f,
        predictedK = latestDoc.getDouble("predicted_K")?.toFloat() ?: 0f,
        phValue = latestDoc.getDouble("ph")?.toFloat() ?: 0f,
        soilType = latestDoc.getString("soil_type") ?: "Unknown",
        soilColor = latestDoc.getString("soil_color"),
        moisture = latestDoc.getDouble("moisture")?.toFloat() ?: 0f,
        temperature = latestDoc.getDouble("temperature")?.toFloat() ?: 0f,
        cropsList = (latestDoc.get("recommended_crops") as? List<*>)?.map { it.toString() } ?: emptyList(),
        timestamp = latestDoc.getLong("timestamp") ?: latestDoc.getLong("created_at") ?: 0L
    )
}
