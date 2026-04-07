package com.example.krishisetuapp

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private typealias LatestSoilRecord = SoilRecordSnapshot

class ReportActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        LanguageManager.applySavedLanguage(this)
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                ReportScreen()
            }
        }
    }
}

@Composable
fun ReportScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fusedLocationClient = remember { LocationServices.getFusedLocationProviderClient(context) }
    val weatherHelper = remember { WeatherApiHelper() }

    var isLoading by remember { mutableStateOf(false) }
    var weatherSummary by remember { mutableStateOf<WeatherSnapshot?>(null) }
    var weatherGuidance by remember { mutableStateOf<WeatherFarmGuidance?>(null) }
    var soilRecord by remember { mutableStateOf<LatestSoilRecord?>(null) }
    var recommendationBundle by remember { mutableStateOf<CropRecommendationBundle?>(null) }
    var statusMessage by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (statusMessage.isBlank()) {
            statusMessage = context.getString(R.string.collecting_forecast_and_soil)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(context, context.getString(R.string.location_permission_needed), Toast.LENGTH_LONG).show()
        }
    }

    fun loadInsights() {
        val permissionGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!permissionGranted) {
            permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            return
        }

        fetchLocation(context, fusedLocationClient) { lat, lng ->
            scope.launch {
                try {
                    isLoading = true
                    statusMessage = context.getString(R.string.collecting_forecast_and_soil)
                    val latestSoilRecord = fetchLatestSoilRecord()
                    val weatherResult = withContext(Dispatchers.IO) {
                        weatherHelper.fetchForecastSummary(
                            context = context,
                            latitude = lat,
                            longitude = lng,
                            openWeatherApiKey = BuildConfig.OPEN_WEATHER_API_KEY
                        )
                    }
                    val weather = weatherResult.snapshot
                    val guidance = weather?.let { weatherHelper.buildFarmGuidance(it) }

                    soilRecord = latestSoilRecord
                    weatherSummary = weather
                    weatherGuidance = guidance
                    recommendationBundle = CropRecommendationEngine.build(
                        predictedN = latestSoilRecord?.predictedN,
                        predictedP = latestSoilRecord?.predictedP,
                        predictedK = latestSoilRecord?.predictedK,
                        ph = latestSoilRecord?.phValue,
                        temperature = latestSoilRecord?.temperature,
                        moisture = latestSoilRecord?.moisture,
                        soilType = latestSoilRecord?.soilType,
                        weather = weather
                    )
                    statusMessage = when {
                        weatherResult.issueMessage != null -> weatherResult.issueMessage
                        weather == null -> context.getString(R.string.weather_could_not_be_loaded)
                        latestSoilRecord == null -> context.getString(R.string.weather_loaded_no_soil)
                        else -> context.getString(R.string.guidance_updated)
                    }
                } catch (e: Exception) {
                    soilRecord = null
                    recommendationBundle = null
                    statusMessage = e.localizedMessage ?: context.getString(R.string.failed_to_refresh_soil_record)
                } finally {
                    isLoading = false
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        loadInsights()
    }

    fun generatePdf() {
        val record = soilRecord
        if (record == null) {
            Toast.makeText(context, context.getString(R.string.load_soil_data_first), Toast.LENGTH_LONG).show()
            return
        }

        scope.launch {
            isLoading = true
            try {
                val currentUser = FirebaseAuth.getInstance().currentUser
                if (currentUser == null) {
                    Toast.makeText(context, context.getString(R.string.user_not_logged_in), Toast.LENGTH_LONG).show()
                    isLoading = false
                    return@launch
                }

                val userDoc = FirebaseFirestore.getInstance()
                    .collection("users")
                    .document(currentUser.uid)
                    .get()
                    .await()

                if (!userDoc.exists()) {
                    Toast.makeText(context, context.getString(R.string.user_document_not_found), Toast.LENGTH_LONG).show()
                    isLoading = false
                    return@launch
                }

                fetchLocation(context, fusedLocationClient) { lat, lng ->
                    scope.launch {
                        val cropsForReport = when {
                            record.cropsList.isNotEmpty() -> record.cropsList
                            recommendationBundle != null -> recommendationBundle!!.recommendations.map { it.cropName }
                            else -> emptyList()
                        }

                        val reportData = ReportData(
                            name = userDoc.getString("name") ?: "Unknown",
                            village = userDoc.getString("village") ?: context.getString(R.string.unknown),
                            latitude = lat,
                            longitude = lng,
                            samples = List(5) { index ->
                                SampleData(
                                    sampleNo = index + 1,
                                    n = record.predictedN,
                                    p = record.predictedP,
                                    k = record.predictedK,
                                    ph = record.phValue,
                                    soilType = record.soilType,
                                    moisture = record.moisture,
                                    temperature = record.temperature,
                                    crops = cropsForReport.joinToString(", ")
                                )
                            },
                            avgN = record.predictedN,
                            avgP = record.predictedP,
                            avgK = record.predictedK,
                            avgPh = record.phValue,
                            avgMoisture = record.moisture,
                            avgTemp = record.temperature,
                            predictedCrops = cropsForReport
                        )

                        val success = PdfReportGenerator(context).generateReport(reportData)
                        Toast.makeText(
                            context,
                            if (success) context.getString(R.string.pdf_generated_successfully) else context.getString(R.string.pdf_generation_failed),
                            Toast.LENGTH_LONG
                        ).show()
                        isLoading = false
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(context, e.localizedMessage ?: context.getString(R.string.failed_to_generate_report), Toast.LENGTH_LONG).show()
                isLoading = false
            }
        }
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFFF5F1E8), Color(0xFFE7F4EA), Color(0xFFD8EAD9))
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF16361F))
                ) {
                    Column(modifier = Modifier.padding(22.dp)) {
                        Text(stringResource(R.string.field_report_center), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.field_report_center_desc),
                            color = Color(0xFFDCECD7),
                            fontSize = 15.sp
                        )
                        Spacer(Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = { loadInsights() },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8BCF7A))
                            ) {
                                Text(stringResource(R.string.refresh_guidance), color = Color(0xFF16361F))
                            }
                            Button(
                                onClick = { generatePdf() },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE2C98F))
                            ) {
                                Text(stringResource(R.string.generate_pdf), color = Color(0xFF3B2B12))
                            }
                        }
                    }
                }

                if (isLoading) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.72f))
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.height(26.dp).width(26.dp), strokeWidth = 3.dp)
                            Spacer(Modifier.width(14.dp))
                            Text(statusMessage, color = Color(0xFF28432F))
                        }
                    }
                } else {
                    Text(statusMessage, color = Color(0xFF35513C), fontSize = 14.sp)
                }

                WeatherSummaryCard(weatherSummary)
                WeatherGuidanceCard(weatherGuidance)
                SoilOverviewCard(soilRecord)
                RecommendationSummaryCard(recommendationBundle)
            }
        }
    }
}

@Composable
private fun WeatherSummaryCard(weather: WeatherSnapshot?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.82f))
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.weather_outlook_48h), fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF183B24))
            if (weather == null) {
                Text(stringResource(R.string.no_weather_snapshot), color = Color(0xFF5D6F62))
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    WeatherMetric(stringResource(R.string.condition), weather.conditionLabel)
                    WeatherMetric("Temp", "${weather.temperatureC.roundToInt()}°C")
                    WeatherMetric(stringResource(R.string.humidity), "${weather.humidityPercent.roundToInt()}%")
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    WeatherMetric(stringResource(R.string.rain), "${weather.totalRainMmNext48h.roundToInt()} mm")
                    WeatherMetric(stringResource(R.string.rain_chance), "${weather.maxPrecipitationProbability}%")
                    WeatherMetric(stringResource(R.string.wind), "${weather.peakWindSpeedKmh.roundToInt()} km/h")
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    WeatherMetric("24h Range", "${weather.minTempCNext24h.roundToInt()}-${weather.maxTempCNext24h.roundToInt()}°C")
                    WeatherMetric(stringResource(R.string.risk), weather.riskLevel)
                    WeatherMetric(stringResource(R.string.window), if (weather.rainExpectedSoon) stringResource(R.string.wet) else stringResource(R.string.stable))
                }
                Text(weather.conditionDescription, color = Color(0xFF506357), fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun WeatherGuidanceCard(guidance: WeatherFarmGuidance?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF23432A))
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.weather_based_crop_guidance), fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            if (guidance == null) {
                Text(stringResource(R.string.refresh_weather_prompt), color = Color(0xFFD7E7D9))
            } else {
                Text(guidance.headline, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                Text("${guidance.fieldWindow} • ${guidance.summary}", color = Color(0xFFD7E7D9), fontSize = 13.sp)
                GuidanceLine(stringResource(R.string.best_fit_crops), guidance.suitedCrops.joinToString(", "))
                GuidanceLine(stringResource(R.string.use_caution_with), guidance.cautionCrops.joinToString(", "))
                guidance.fieldActions.forEachIndexed { index, item ->
                    Text("${index + 1}. $item", color = Color(0xFFF3F7F1), fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun GuidanceLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = Color(0xFFB6CBB8), fontSize = 12.sp)
        Text(value, color = Color.White, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun WeatherMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(label, color = Color(0xFF6A7C70), fontSize = 12.sp)
        Text(value, color = Color(0xFF183B24), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }
}

@Composable
private fun SoilOverviewCard(record: LatestSoilRecord?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFEEF6ED))
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.latest_soil_snapshot), fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF16361F))
            if (record == null) {
                Text(stringResource(R.string.no_soil_record_found), color = Color(0xFF5C6D60))
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    WeatherMetric(stringResource(R.string.ph_short), String.format("%.1f", record.phValue))
                    WeatherMetric(stringResource(R.string.moisture_short), "${record.moisture.roundToInt()}%")
                    WeatherMetric("Temp", "${record.temperature.roundToInt()}°C")
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    WeatherMetric("N", String.format("%.1f", record.predictedN))
                    WeatherMetric("P", String.format("%.1f", record.predictedP))
                    WeatherMetric("K", String.format("%.1f", record.predictedK))
                }
                Text(stringResource(R.string.soil_type_value, record.soilType), color = Color(0xFF36523D))
            }
        }
    }
}

@Composable
private fun RecommendationSummaryCard(bundle: CropRecommendationBundle?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF16361F))
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.crop_and_fertilizer_guidance), fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            if (bundle == null) {
                Text(stringResource(R.string.refresh_guidance_for_recommendations), color = Color(0xFFD7E7D9))
            } else {
                Text(bundle.headline, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                Text(bundle.weatherSummary, color = Color(0xFFD7E7D9))
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.12f))
                ) {
                    Text(
                        bundle.fertilizerAdvice,
                        modifier = Modifier.padding(14.dp),
                        color = Color(0xFFF5F2E8)
                    )
                }
                bundle.recommendations.take(3).forEach { item ->
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.1f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${item.cropName} • ${item.score}%", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("${item.summary} • ML confidence ${item.confidence}%", color = Color(0xFFD7E7D9), fontSize = 13.sp)
                            Text(item.reasons.joinToString(" "), color = Color(0xFFF3F7F1), fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

private suspend fun fetchLatestSoilRecord(): LatestSoilRecord? {
    val currentUser = FirebaseAuth.getInstance().currentUser ?: return null
    return fetchLatestSoilRecordForUser(currentUser.uid)
}

@Suppress("MissingPermission")
private fun fetchLocation(
    context: Context,
    fusedLocationClient: FusedLocationProviderClient,
    onLocationReady: (Double, Double) -> Unit
) {
    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    if (!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        return
    }

    fusedLocationClient.lastLocation
        .addOnSuccessListener { location ->
            if (location != null) {
                onLocationReady(location.latitude, location.longitude)
            } else {
                Toast.makeText(context, "Location unavailable", Toast.LENGTH_LONG).show()
            }
        }
}
