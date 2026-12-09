package com.velocockpit.pro

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.location.Location
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.location.*
import com.velocockpit.pro.data.FitnessRepository
import com.velocockpit.pro.service.MediaBridgeService
import kotlinx.coroutines.delay
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay

class MainActivity : ComponentActivity() {

    private lateinit var fusedLocationClient: FusedLocationProviderClient

    @SuppressLint("MissingPermission")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().userAgentValue = packageName
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        val fitnessRepo = FitnessRepository(this)

        setContent {
            var hasLocationPermission by remember { mutableStateOf(false) }
            var speedKmh by remember { mutableFloatStateOf(0f) }
            var totalDistanceMeters by remember { mutableFloatStateOf(0f) }
            var currentGeoPoint by remember { mutableStateOf(GeoPoint(23.0225, 72.5714)) }
            var lastLocation by remember { mutableStateOf<Location?>(null) }
            var heartRate by remember { mutableLongStateOf(0L) }
            var calories by remember { mutableIntStateOf(0) }
            val mediaState by MediaBridgeService.mediaState.collectAsState()

            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { perms ->
                hasLocationPermission = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true
            }

            LaunchedEffect(Unit) {
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }

            DisposableEffect(hasLocationPermission) {
                if (!hasLocationPermission) return@DisposableEffect onDispose {}
                val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L).build()
                val callback = object : LocationCallback() {
                    override fun onLocationResult(result: LocationResult) {
                        val loc = result.lastLocation ?: return
                        speedKmh = loc.speed * 3.6f
                        lastLocation?.let { prev ->
                            if (loc.accuracy < 20f) {
                                totalDistanceMeters += prev.distanceTo(loc)
                            }
                        }
                        lastLocation = loc
                        currentGeoPoint = GeoPoint(loc.latitude, loc.longitude)
                    }
                }
                fusedLocationClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
                onDispose { fusedLocationClient.removeLocationUpdates(callback) }
            }

            LaunchedEffect(Unit) {
                while (true) {
                    heartRate = fitnessRepo.getLatestHeartRate()
                    calories = fitnessRepo.getTodayCalories()
                    delay(10_000L)
                }
            }

            CockpitDashboard(
                speed = speedKmh,
                distanceKm = totalDistanceMeters / 1000f,
                heartRate = heartRate,
                calories = calories,
                geoPoint = currentGeoPoint,
                mediaTitle = mediaState.title,
                mediaArtist = mediaState.artist,
                isPlaying = mediaState.isPlaying,
                onResetRide = {
                    totalDistanceMeters = 0f
                    lastLocation = null
                },
                onGrantMediaAccess = {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
            )
        }
    }
}

@Composable
fun CockpitDashboard(
    speed: Float,
    distanceKm: Float,
    heartRate: Long,
    calories: Int,
    geoPoint: GeoPoint,
    mediaTitle: String,
    mediaArtist: String,
    isPlaying: Boolean,
    onResetRide: () -> Unit,
    onGrantMediaAccess: () -> Unit
) {
    val bgDark = Color(0xFF090A0F)
    val cardBg = Color(0xFF141722)
    val neonCyan = Color(0xFF00F5D4)
    val heartRed = Color(0xFFFF4B33)
    val context = LocalContext.current

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(bgDark)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1.1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = cardBg),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1.4f).fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("SPEED", color = Color.Gray, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = String.format("%.1f", speed),
                            color = neonCyan,
                            fontSize = 64.sp,
                            fontWeight = FontWeight.Black
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("KM/H", color = Color.LightGray, fontSize = 16.sp, modifier = Modifier.padding(bottom = 12.dp))
                    }
                }
            }

            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricBox("DISTANCE", String.format("%.2f km", distanceKm), Color.White, cardBg, Modifier.weight(1f))
                MetricBox("HEART RATE", if (heartRate > 0) "$heartRate BPM" else "-- BPM", heartRed, cardBg, Modifier.weight(1f))
                MetricBox("CALORIES", "$calories kcal", Color(0xFFFFB703), cardBg, Modifier.weight(1f))
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.weight(1.3f).fillMaxHeight()
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = {
                    MapView(context).apply {
                        setTileSource(TileSourceFactory.MAPNIK)
                        setMultiTouchControls(true)
                        controller.setZoom(16.5)
                        controller.setCenter(geoPoint)
                        val locationOverlay = MyLocationNewOverlay(GpsMyLocationProvider(context), this)
                        locationOverlay.enableMyLocation()
                        locationOverlay.enableFollowLocation()
                        overlays.add(locationOverlay)
                    }
                },
                update = { mapView ->
                    mapView.controller.animateTo(geoPoint)
                }
            )
        }

        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = cardBg),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1.2f).fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("NOW PLAYING", color = neonCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(mediaTitle, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(mediaArtist, color = Color.Gray, fontSize = 13.sp, maxLines = 1)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Button(onClick = { MediaBridgeService.skipPrevious() }) { Text("⏮") }
                        Button(onClick = { MediaBridgeService.playPause() }) {
                            Text(if (isPlaying) "⏸" else "▶")
                        }
                        Button(onClick = { MediaBridgeService.skipNext() }) { Text("⏭") }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onGrantMediaAccess,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F2433)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(54.dp)
                ) {
                    Text("Link Audio", color = Color.White, fontSize = 13.sp)
                }
                Button(
                    onClick = onResetRide,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2B1920)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(54.dp)
                ) {
                    Text("Reset Trip", color = heartRed, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun MetricBox(label: String, value: String, valueColor: Color, bg: Color, modifier: Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = bg),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxHeight()
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(label, color = Color.Gray, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(value, color = valueColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}
