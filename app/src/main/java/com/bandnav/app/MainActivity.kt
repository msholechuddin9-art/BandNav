package com.bandnav.app

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.bandnav.app.core.BandDisplayMode
import com.bandnav.app.core.GeoMath
import com.bandnav.app.core.LatLng
import com.bandnav.app.core.NavStatus
import com.bandnav.app.core.PoiCategory
import com.bandnav.app.core.TravelMode
import com.bandnav.app.service.BandNotificationDispatcher
import com.bandnav.app.service.NavigationListenerService
import com.bandnav.app.ui.BandColors
import com.bandnav.app.ui.BandNavTheme
import com.bandnav.app.ui.BandPreviewCard
import com.bandnav.app.ui.OsmMapView

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingGeoIntent(intent)

        setContent {
            BandNavTheme {
                BandNavApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingGeoIntent(intent)
    }

    private fun handleIncomingGeoIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme != "geo") return
        val raw = data.schemeSpecificPart.substringBefore("?")
        val parts = raw.split(",")
        if (parts.size >= 2) {
            val lat = parts[0].toDoubleOrNull()
            val lon = parts[1].toDoubleOrNull()
            if (lat != null && lon != null) {
                val queryLabel = data.getQueryParameter("q")?.substringAfter("(")?.substringBefore(")")
                    ?: "Tujuan dari Peta"
                viewModel.selectMapPoint(LatLng(lat, lon), queryLabel)
            }
        }
    }
}

@Composable
private fun BandNavApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val ui by viewModel.uiState.collectAsState()
    val nav by viewModel.navSnapshot.collectAsState()
    var activeTab by remember { mutableIntStateOf(0) }
    var permRefreshKey by remember { mutableIntStateOf(0) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permRefreshKey++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permRefreshKey++
        val locGranted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (locGranted) {
            viewModel.refreshLastKnownLocation(true)
        }
    }

    LaunchedEffect(Unit) {
        val perms = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()

        val hasLoc = hasLocationPermission(context)
        if (hasLoc) {
            viewModel.refreshLastKnownLocation(true)
        } else {
            permLauncher.launch(perms)
        }
    }

    Scaffold(
        containerColor = BandColors.Background,
        bottomBar = {
            NavigationBar(containerColor = BandColors.Surface) {
                NavigationBarItem(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    icon = { Icon(Icons.Default.Map, contentDescription = "Peta") },
                    label = { Text("Peta") }
                )
                NavigationBarItem(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    icon = { Icon(Icons.Default.Watch, contentDescription = "Band 8/9") },
                    label = { Text("Band 8/9") }
                )
                NavigationBarItem(
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Pengaturan") },
                    label = { Text("Pengaturan") }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (activeTab) {
                0 -> MapTab(
                    viewModel = viewModel,
                    ui = ui,
                    nav = nav,
                    onOpenBandTab = { activeTab = 1 }
                )
                1 -> BandPreviewTab(
                    viewModel = viewModel,
                    ui = ui,
                    nav = nav,
                    permRefreshKey = permRefreshKey,
                    onRequestNotifications = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                        } else {
                            openAppNotificationSettings(context)
                        }
                    }
                )
                2 -> SettingsTab(
                    viewModel = viewModel,
                    ui = ui,
                    permRefreshKey = permRefreshKey,
                    onRequestLocation = {
                        permLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    },
                    onRequestNotifications = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                        } else {
                            openAppNotificationSettings(context)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun MapTab(
    viewModel: MainViewModel,
    ui: MainUiState,
    nav: com.bandnav.app.core.NavigationSnapshot,
    onOpenBandTab: () -> Unit
) {
    val activeRoute = nav.route ?: ui.previewRoute
    val isGuiding = nav.status == NavStatus.NAVIGATING ||
        nav.status == NavStatus.SIMULATING ||
        nav.status == NavStatus.REROUTING

    Box(modifier = Modifier.fillMaxSize()) {
        OsmMapView(
            center = nav.currentLocation ?: ui.mapCenter,
            currentLocation = nav.currentLocation ?: ui.userLocation,
            destination = activeRoute?.destination ?: ui.selectedPlace?.location,
            route = activeRoute,
            nightMode = ui.settings.nightMapMode,
            followTrigger = ui.followTrigger,
            onMapLongPress = { latLng -> viewModel.selectMapPoint(latLng) },
            modifier = Modifier.fillMaxSize()
        )

        // Top search bar or active turn banner
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(12.dp)
        ) {
            if (isGuiding && nav.latestBandPayload != null) {
                val payload = nav.latestBandPayload
                Card(
                    colors = CardDefaults.cardColors(containerColor = BandColors.Surface.copy(alpha = 0.96f)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenBandTab() }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF0C4A6E)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = payload.arrow,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = payload.title,
                                color = BandColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = payload.body.replace("\n", " • "),
                                color = BandColors.TextSecondary,
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (nav.status == NavStatus.SIMULATING) {
                                    "Simulasi aktif → Ketuk untuk lihat layar Band 8/9"
                                } else {
                                    "Sisa ${GeoMath.formatDistance(nav.remainingDistanceMeters)} • Tiba ${nav.etaClockText}"
                                },
                                color = BandColors.Cyan,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = ui.searchQuery,
                    onValueChange = viewModel::onSearchQueryChange,
                    placeholder = { Text("Cari tujuan (atau tekan lama di peta)") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (ui.isLoadingSearch) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else if (ui.searchQuery.isNotBlank()) {
                            IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Hapus")
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { viewModel.searchPlaces() }),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = BandColors.Surface.copy(alpha = 0.96f),
                        unfocusedContainerColor = BandColors.Surface.copy(alpha = 0.94f),
                        focusedBorderColor = BandColors.Cyan,
                        unfocusedBorderColor = BandColors.Border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Quick nearby POI chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PoiCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.searchNearbyPoi(cat) },
                            label = { Text("${cat.symbol} ${cat.label}", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = BandColors.Surface.copy(alpha = 0.94f),
                                labelColor = BandColors.TextPrimary
                            )
                        )
                    }
                }

                // Search results dropdown
                if (ui.searchResults.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = BandColors.Surface),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                    ) {
                        LazyColumn {
                            items(ui.searchResults) { place ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.selectDestination(place) }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            place.name,
                                            color = BandColors.TextPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            place.subtitle,
                                            color = BandColors.TextSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    val isSaved = ui.savedPlaces.any { it.name == place.name }
                                    IconButton(onClick = { viewModel.toggleSavedPlace(place) }) {
                                        Icon(
                                            if (isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                            contentDescription = "Simpan",
                                            tint = if (isSaved) BandColors.Amber else BandColors.TextSecondary
                                        )
                                    }
                                }
                                HorizontalDivider(color = BandColors.Border)
                            }
                        }
                    }
                }
            }

            if (!ui.message.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = BandColors.SurfaceElevated.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = ui.message,
                            color = BandColors.TextPrimary,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = viewModel::dismissMessage, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Right-side map utility FABs
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = if (activeRoute != null || isGuiding) 215.dp else 90.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FloatingActionButton(
                onClick = { viewModel.updateSettings { it.copy(nightMapMode = !it.nightMapMode) } },
                containerColor = BandColors.Surface,
                contentColor = BandColors.Amber,
                shape = CircleShape,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    if (ui.settings.nightMapMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                    contentDescription = "Mode peta"
                )
            }
            FloatingActionButton(
                onClick = { viewModel.recenter() },
                containerColor = BandColors.Surface,
                contentColor = BandColors.Cyan,
                shape = CircleShape,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = "Pusatkan")
            }
        }

        // Bottom Route Card or Quick Start Card
        Card(
            colors = CardDefaults.cardColors(containerColor = BandColors.Surface.copy(alpha = 0.98f)),
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                if (isGuiding) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = nav.route?.destinationName ?: "Menuju tujuan",
                                color = BandColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${GeoMath.formatDistance(nav.remainingDistanceMeters)} • ${GeoMath.formatDuration(nav.remainingDurationSeconds)} • Tiba ${nav.etaClockText}",
                                color = BandColors.Emerald,
                                fontSize = 13.sp
                            )
                        }
                        Button(
                            onClick = { viewModel.stopNavigation() },
                            colors = ButtonDefaults.buttonColors(containerColor = BandColors.Rose)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Stop")
                        }
                    }
                } else if (ui.isLoadingRoute) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Menghitung rute terbaik...", color = BandColors.TextSecondary)
                    }
                } else if (activeRoute != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeRoute.destinationName,
                                color = BandColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${GeoMath.formatDistance(activeRoute.totalDistanceMeters)} • ${GeoMath.formatDuration(activeRoute.totalDurationSeconds)} • ${activeRoute.steps.size} instruksi",
                                color = BandColors.Cyan,
                                fontSize = 13.sp
                            )
                        }
                        IconButton(onClick = { viewModel.clearPreviewRoute() }) {
                            Icon(Icons.Default.Close, contentDescription = "Tutup rute")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TravelModeRow(
                        selected = ui.selectedMode,
                        onSelect = viewModel::selectTravelMode
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { viewModel.startNavigation() },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = BandColors.Cyan)
                        ) {
                            Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Mulai", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { viewModel.startSimulation() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Simulasi")
                        }
                    }
                } else {
                    Text(
                        text = "BandNav • Huawei Band 8 & 9",
                        color = BandColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Cari tujuan atau tekan lama pada peta. Arah belokan akan dikirim otomatis ke Band 8/9 via Huawei Health.",
                        color = BandColors.TextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { viewModel.startSimulation() },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = BandColors.Cyan)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Simulasi Jakarta", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { viewModel.sendTestNotificationToBand() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Tes Band")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TravelModeRow(selected: TravelMode, onSelect: (TravelMode) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TravelMode.entries.forEach { mode ->
            FilterChip(
                selected = selected == mode,
                onClick = { onSelect(mode) },
                label = { Text("${mode.iconSymbol} ${mode.label}", fontSize = 12.sp) }
            )
        }
    }
}

@Composable
private fun BandPreviewTab(
    viewModel: MainViewModel,
    ui: MainUiState,
    nav: com.bandnav.app.core.NavigationSnapshot,
    permRefreshKey: Int,
    onRequestNotifications: () -> Unit
) {
    val context = LocalContext.current
    val notifEnabled = remember(permRefreshKey) {
        BandNotificationDispatcher.canPostNotifications(context)
    }
    val huaweiInstalled = remember(permRefreshKey) {
        isPackageInstalled(context, "com.huawei.health")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Pratinjau Layar Huawei Band 8 / 9",
            color = BandColors.TextPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Tampilan kartu notifikasi di layar AMOLED 1,47\" (194×368 px)",
            color = BandColors.TextSecondary,
            fontSize = 12.sp
        )

        Spacer(modifier = Modifier.height(18.dp))

        BandPreviewCard(
            payload = nav.latestBandPayload,
            displayMode = ui.settings.bandDisplayMode
        )

        Spacer(modifier = Modifier.height(18.dp))

        // Display mode selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BandDisplayMode.entries.forEach { mode ->
                FilterChip(
                    selected = ui.settings.bandDisplayMode == mode,
                    onClick = { viewModel.setBandDisplayMode(mode) },
                    label = { Text(mode.label, fontSize = 12.sp) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                if (!notifEnabled) onRequestNotifications()
                viewModel.sendTestNotificationToBand()
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = BandColors.Cyan)
        ) {
            Icon(Icons.Default.NotificationsActive, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Kirim Notifikasi Tes ke Band 8/9", fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (nav.status == NavStatus.SIMULATING || nav.status == NavStatus.NAVIGATING) {
            OutlinedButton(
                onClick = { viewModel.stopNavigation() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Stop, contentDescription = null, tint = BandColors.Rose)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Hentikan Navigasi / Simulasi", color = BandColors.Rose)
            }
        } else {
            OutlinedButton(
                onClick = { viewModel.startSimulation() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Jalankan Simulasi Rute (Monas → Bundaran HI)")
            }
        }

        if (!ui.message.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = ui.message,
                color = BandColors.Emerald,
                fontSize = 13.sp
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = BandColors.Surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    "Status Koneksi Huawei Health",
                    color = BandColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (huaweiInstalled) {
                        "• Huawei Health terpasang. Buka Huawei Health → Perangkat → Band 8/9 → Notifikasi → aktifkan BandNav."
                    } else {
                        "• Huawei Health belum terdeteksi di HP ini. Pasang Huawei Health agar notifikasi diteruskan ke Band 8/9."
                    },
                    color = BandColors.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { openHuaweiHealth(context) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (huaweiInstalled) "Buka Huawei Health" else "Cari Huawei Health")
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Catatan teknis: Huawei Band 8 & 9 tidak mendukung aplikasi pihak ketiga atau peta mini berputar (dibatasi firmware Huawei). BandNav menggunakan kartu notifikasi pintar dengan jeda anti-spam agar tetap akurat & hemat baterai.",
            color = BandColors.TextSecondary,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )
    }
}

@Composable
private fun SettingsTab(
    viewModel: MainViewModel,
    ui: MainUiState,
    permRefreshKey: Int,
    onRequestLocation: () -> Unit,
    onRequestNotifications: () -> Unit
) {
    val context = LocalContext.current
    val locOk = remember(permRefreshKey) { hasLocationPermission(context) }
    val notifOk = remember(permRefreshKey) { BandNotificationDispatcher.canPostNotifications(context) }
    val listenerOk = remember(permRefreshKey) { isNotificationListenerEnabled(context) }
    val batteryOk = remember(permRefreshKey) { isIgnoringBatteryOptimizations(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Checklist Kesiapan Band 8/9",
            color = BandColors.TextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )

        PermissionItem(
            title = "Izin Lokasi GPS",
            desc = "Untuk menentukan posisi & menghitung belokan",
            granted = locOk,
            actionLabel = "Izinkan",
            onClick = onRequestLocation
        )
        PermissionItem(
            title = "Izin Notifikasi",
            desc = "Wajib agar Huawei Health menerima arah belokan",
            granted = notifOk,
            actionLabel = "Aktifkan",
            onClick = onRequestNotifications
        )
        PermissionItem(
            title = "Bebas Pembatasan Baterai",
            desc = "Agar navigasi tetap hidup saat layar HP mati",
            granted = batteryOk,
            actionLabel = "Atur",
            onClick = { requestIgnoreBatteryOptimization(context) }
        )
        PermissionItem(
            title = "Akses Notifikasi (Opsional)",
            desc = "Untuk meneruskan arah dari Google Maps / Petal Maps & panggilan",
            granted = listenerOk,
            actionLabel = "Buka",
            onClick = {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        )

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            "Pengaturan Navigasi & Band",
            color = BandColors.TextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = BandColors.Surface),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                ToggleRow(
                    title = "Panduan Suara (TTS Bahasa Indonesia)",
                    subtitle = "Bacakan instruksi saat mendekati belokan",
                    checked = ui.settings.voiceGuidanceEnabled,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(voiceGuidanceEnabled = v) } }
                )
                HorizontalDivider(color = BandColors.Border)
                ToggleRow(
                    title = "Ganti Kartu Lama Otomatis",
                    subtitle = "Agar belokan terbaru selalu paling atas di Band 8/9",
                    checked = ui.settings.autoDismissPreviousCard,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoDismissPreviousCard = v) } }
                )
                HorizontalDivider(color = BandColors.Border)
                ToggleRow(
                    title = "Bridge Google Maps / Petal Maps / Waze",
                    subtitle = "Teruskan arah dari aplikasi peta lain ke Band 8/9",
                    checked = ui.settings.forwardExternalMaps,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(forwardExternalMaps = v) } }
                )
                HorizontalDivider(color = BandColors.Border)
                ToggleRow(
                    title = "Teruskan Panggilan Masuk (Opsional)",
                    subtitle = "WhatsApp, Telegram, Messenger, Viber, Zalo (tanpa rekam)",
                    checked = ui.settings.forwardIncomingCalls,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(forwardIncomingCalls = v) } }
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = BandColors.Surface),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    "Getar Pengingat Sebelum Belok",
                    color = BandColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                ToggleRow(
                    title = "500 meter sebelum belok",
                    subtitle = "Peringatan awal saat melaju cepat",
                    checked = ui.settings.alertAt500m,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(alertAt500m = v) } }
                )
                ToggleRow(
                    title = "200 meter sebelum belok",
                    subtitle = "Persiapan pindah jalur",
                    checked = ui.settings.alertAt200m,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(alertAt200m = v) } }
                )
                ToggleRow(
                    title = "50 meter sebelum belok",
                    subtitle = "Bersiap belok segera",
                    checked = ui.settings.alertAt50m,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(alertAt50m = v) } }
                )
            }
        }

        if (ui.savedPlaces.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = BandColors.Surface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        "Tempat Tersimpan (${ui.savedPlaces.size})",
                        color = BandColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    ui.savedPlaces.take(5).forEach { place ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.selectDestination(place) }
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(place.name, color = BandColors.Cyan, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Rute", color = BandColors.TextSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        TextButton(
            onClick = { viewModel.clearRecentSearches() },
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text("Bersihkan Riwayat Pencarian", color = BandColors.TextSecondary)
        }
    }
}

@Composable
private fun PermissionItem(
    title: String,
    desc: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = BandColors.Surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (granted) BandColors.Emerald else BandColors.Amber,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = BandColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(desc, color = BandColors.TextSecondary, fontSize = 11.sp)
            }
            if (!granted) {
                TextButton(onClick = onClick) {
                    Text(actionLabel, color = BandColors.Cyan, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = BandColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = BandColors.TextSecondary, fontSize = 11.sp)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun hasLocationPermission(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
}

private fun isNotificationListenerEnabled(context: Context): Boolean {
    val expected = ComponentName(context, NavigationListenerService::class.java).flattenToString()
    val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
    return flat.split(":").any { it.equals(expected, ignoreCase = true) }
}

private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

private fun requestIgnoreBatteryOptimization(context: Context) {
    runCatching {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        context.startActivity(intent)
    }.onFailure {
        runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    runCatching { context.startActivity(intent) }
}

private fun isPackageInstalled(context: Context, pkg: String): Boolean {
    return runCatching {
        context.packageManager.getPackageInfo(pkg, 0)
        true
    }.getOrDefault(false)
}

private fun openHuaweiHealth(context: Context) {
    val launch = context.packageManager.getLaunchIntentForPackage("com.huawei.health")
    if (launch != null) {
        context.startActivity(launch)
    } else {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://consumer.huawei.com/en/mobileservices/health/"))
            )
        }
    }
}
