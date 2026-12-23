package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Grid4x4
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ClientEntity
import com.example.data.local.InvoiceEntity
import com.example.ui.components.Formatters
import com.example.ui.components.SpatialCubeFaceMetric
import com.example.ui.components.SpatialFinancialPrism
import com.example.ui.spatial.LocalSpatialState
import com.example.ui.spatial.SpatialBackdropMesh
import com.example.ui.spatial.SpatialMath
import com.example.ui.spatial.SpatialSensorSource
import com.example.ui.spatial.spatialDepthLayer
import com.example.ui.spatial.spatialTilt3D
import com.example.ui.theme.IngIndigo
import com.example.ui.theme.IngIndigoElevated
import com.example.ui.theme.IngOrange
import com.example.ui.theme.IngSlateIndigo
import com.example.ui.theme.IngTeal
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusPaid
import com.example.ui.theme.StatusPending
import com.example.ui.viewmodel.FinancialMetrics
import com.example.util.VatSummaryCalculator
import com.oistars.billings.R
import java.util.Calendar
import java.util.Locale

private data class SpatialLayerPlane(
    val title: String,
    val metric: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val tag: String,
    val onOpen: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpatialOverviewScreen(
    metrics: FinancialMetrics,
    invoices: List<InvoiceEntity>,
    clients: List<ClientEntity>,
    ownerAvailableBalance: Double,
    activeSecurityAlertsCount: Int,
    spatialEnabled: Boolean,
    spatialIntensity: Float,
    spatialAmbientGrid: Boolean,
    onToggleSpatialEnabled: (Boolean) -> Unit,
    onChangeSpatialIntensity: (Float) -> Unit,
    onToggleAmbientGrid: (Boolean) -> Unit,
    onNavigateToInvoices: () -> Unit,
    onNavigateToClients: () -> Unit,
    onNavigateToSecurityCenter: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val spatial = LocalSpatialState.current
    val density = LocalDensity.current

    var orbitPitch by remember { mutableFloatStateOf(-18f) }
    var orbitYaw by remember { mutableFloatStateOf(30f) }
    var autoOrbit by remember { mutableStateOf(true) }
    var layerSpread by remember { mutableFloatStateOf(0.55f) }

    LaunchedEffect(autoOrbit, spatialEnabled) {
        if (!autoOrbit || !spatialEnabled) return@LaunchedEffect
        var lastNanos = 0L
        while (autoOrbit && spatialEnabled) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = (frameNanos - lastNanos) / 1_000_000_000f
                    orbitYaw = (orbitYaw + dt * 16f) % 360f
                }
                lastNanos = frameNanos
            }
        }
    }

    val currentQuarterVat = remember(invoices) {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val quarter = (cal.get(Calendar.MONTH) / 3) + 1
        VatSummaryCalculator.computeQuarterSummary(invoices, year, quarter).vatTotal
    }

    val faceRevenueTitle = stringResource(R.string.spatial_face_revenue)
    val faceOutstandingTitle = stringResource(R.string.spatial_face_outstanding)
    val faceVatTitle = stringResource(R.string.spatial_face_vat)
    val facePayoutTitle = stringResource(R.string.spatial_face_payout)
    val faceClientsTitle = stringResource(R.string.spatial_face_clients)
    val faceQuotesTitle = stringResource(R.string.spatial_face_quotes)

    val cubeFaces = remember(
        metrics,
        currentQuarterVat,
        ownerAvailableBalance,
        clients.size,
        faceRevenueTitle,
        faceOutstandingTitle,
        faceVatTitle,
        facePayoutTitle,
        faceClientsTitle,
        faceQuotesTitle
    ) {
        listOf(
            SpatialCubeFaceMetric(
                title = faceRevenueTitle,
                value = Formatters.formatCurrency(metrics.totalInvoiced),
                sublabel = "${metrics.collectionRatePercent}% collected",
                baseColor = IngIndigoElevated
            ),
            SpatialCubeFaceMetric(
                title = faceClientsTitle,
                value = "${clients.size}",
                sublabel = "${metrics.activeSubscriptionsCount} retainers",
                baseColor = IngSlateIndigo
            ),
            SpatialCubeFaceMetric(
                title = faceOutstandingTitle,
                value = Formatters.formatCurrency(metrics.totalOutstanding),
                sublabel = "${metrics.pendingInvoicesCount + metrics.overdueInvoicesCount} open",
                baseColor = IngOrange
            ),
            SpatialCubeFaceMetric(
                title = faceVatTitle,
                value = Formatters.formatCurrency(currentQuarterVat),
                sublabel = "Quarterly VAT",
                baseColor = IngTeal
            ),
            SpatialCubeFaceMetric(
                title = facePayoutTitle,
                value = Formatters.formatCurrency(ownerAvailableBalance),
                sublabel = "Wero / SEPA",
                baseColor = StatusPaid
            ),
            SpatialCubeFaceMetric(
                title = faceQuotesTitle,
                value = Formatters.formatCurrency(metrics.totalQuotes),
                sublabel = "${metrics.quotesCount} quotes",
                baseColor = StatusPending
            )
        )
    }

    val sensorLabel = when (spatial.sensorSource) {
        SpatialSensorSource.ROTATION_VECTOR -> stringResource(R.string.spatial_sensor_rotation_vector)
        SpatialSensorSource.GRAVITY -> stringResource(R.string.spatial_sensor_gravity)
        SpatialSensorSource.ACCELEROMETER -> stringResource(R.string.spatial_sensor_accelerometer)
        SpatialSensorSource.TOUCH_ONLY -> stringResource(R.string.spatial_sensor_touch)
    }

    val layers = listOf(
        SpatialLayerPlane(
            title = stringResource(R.string.spatial_layer_revenue),
            metric = Formatters.formatCurrency(metrics.totalInvoiced),
            subtitle = "${metrics.paidInvoicesCount} paid • ${metrics.collectionRatePercent}%",
            icon = Icons.Default.TrendingUp,
            accent = StatusPaid,
            tag = "spatial_layer_revenue",
            onOpen = onBack
        ),
        SpatialLayerPlane(
            title = stringResource(R.string.spatial_layer_invoices),
            metric = "${metrics.totalInvoicesCount}",
            subtitle = "${metrics.quotesCount} quotes • ${metrics.overdueInvoicesCount} overdue",
            icon = Icons.Default.Receipt,
            accent = IngOrange,
            tag = "spatial_layer_invoices",
            onOpen = onNavigateToInvoices
        ),
        SpatialLayerPlane(
            title = stringResource(R.string.spatial_layer_clients),
            metric = "${clients.size}",
            subtitle = "${metrics.activeSubscriptionsCount} active retainers",
            icon = Icons.Default.Business,
            accent = IngTeal,
            tag = "spatial_layer_clients",
            onOpen = onNavigateToClients
        ),
        SpatialLayerPlane(
            title = stringResource(R.string.spatial_layer_security),
            metric = if (activeSecurityAlertsCount == 0) "SECURE" else "$activeSecurityAlertsCount alerts",
            subtitle = "Aegis Merkle Identity Grid",
            icon = Icons.Default.Shield,
            accent = IngSlateIndigo,
            tag = "spatial_layer_security",
            onOpen = onNavigateToSecurityCenter
        )
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.ViewInAr,
                            contentDescription = null,
                            tint = OceanBlue,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.spatial_studio_title),
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("spatial_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_close)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { spatial.onCalibrate() },
                        modifier = Modifier.testTag("spatial_calibrate_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CenterFocusStrong,
                            contentDescription = stringResource(R.string.spatial_calibrate)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        SpatialBackdropMesh(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 960.dp)
                        .fillMaxSize()
                        .align(Alignment.TopCenter)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Sensor Telemetry Bar
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .spatialTilt3D(maxTiltDegrees = 3.5f, parallaxDp = 2.dp, elevationDp = 4.dp)
                            .testTag("spatial_telemetry_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(IngTeal.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Sensors,
                                        contentDescription = null,
                                        tint = IngTeal,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = sensorLabel,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "Pitch %.1f° • Roll %.1f°",
                                            spatial.effectivePitch,
                                            spatial.effectiveRoll
                                        ),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Surface(
                                color = if (spatialEnabled) StatusPaid.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = if (spatialEnabled) "3D LIVE" else "FLAT",
                                    color = if (spatialEnabled) StatusPaid else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Interactive 3D Financial Prism Viewport
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = IngIndigo),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .spatialTilt3D(maxTiltDegrees = 4f, parallaxDp = 3.dp, elevationDp = 12.dp)
                            .testTag("spatial_prism_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            IngIndigoElevated,
                                            IngIndigo
                                        )
                                    )
                                )
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.spatialDepthLayer(3.dp)) {
                                    Text(
                                        text = stringResource(R.string.spatial_prism_eyebrow),
                                        color = Color(0xFFFF8F47),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 1.2.sp
                                    )
                                    Text(
                                        text = stringResource(R.string.spatial_prism_subtitle),
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            SpatialFinancialPrism(
                                faces = cubeFaces,
                                pitchDegrees = orbitPitch + spatial.effectivePitch * 0.65f,
                                yawDegrees = orbitYaw - spatial.effectiveRoll * 0.85f,
                                rollDegrees = spatial.effectiveRoll * 0.18f,
                                onOrbitDrag = { dPitch, dYaw ->
                                    autoOrbit = false
                                    orbitPitch = (orbitPitch + dPitch).coerceIn(-75f, 75f)
                                    orbitYaw = (orbitYaw + dYaw) % 360f
                                },
                                isDarkSurface = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(276.dp)
                                    .testTag("spatial_financial_prism")
                            )

                            // Camera Preset Row (48dp min touch targets)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = autoOrbit,
                                    onClick = { autoOrbit = !autoOrbit },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (autoOrbit) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(R.string.spatial_orbit_auto),
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = OceanBlue,
                                        selectedLabelColor = Color.White,
                                        selectedLeadingIconColor = Color.White,
                                        labelColor = Color.White.copy(alpha = 0.88f),
                                        iconColor = Color.White.copy(alpha = 0.88f)
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .weight(1f)
                                        .testTag("spatial_preset_auto")
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        autoOrbit = false
                                        orbitPitch = -22f
                                        orbitYaw = 35f
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(R.string.spatial_preset_iso),
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        labelColor = Color.White.copy(alpha = 0.88f)
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .weight(1f)
                                        .testTag("spatial_preset_iso")
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        autoOrbit = false
                                        orbitPitch = 0f
                                        orbitYaw = 0f
                                        spatial.onCalibrate()
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(R.string.spatial_preset_reset),
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        labelColor = Color.White.copy(alpha = 0.88f),
                                        iconColor = Color.White.copy(alpha = 0.88f)
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .weight(1f)
                                        .testTag("spatial_preset_reset")
                                )
                            }
                        }
                    }

                    // 3D Z-Stack Layer Inspector
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Layers,
                                    contentDescription = null,
                                    tint = OceanBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.spatial_layers_title),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                    Text(
                                        text = stringResource(R.string.spatial_layers_subtitle),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.spatial_layer_spread),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(96.dp)
                                )
                                Slider(
                                    value = layerSpread,
                                    onValueChange = { layerSpread = it },
                                    valueRange = 0f..1f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = OceanBlue,
                                        activeTrackColor = OceanBlue
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("spatial_layer_spread_slider")
                                )
                            }

                            val baseSpreadDp = 8.dp + (layerSpread * 12f).dp
                            val baseTiltX = if (spatialEnabled) 6f + layerSpread * 10f else 0f
                            val camDist = 14f * density.density

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(baseSpreadDp)
                            ) {
                                layers.forEachIndexed { idx, layer ->
                                    val depthShift = SpatialMath.computeLayerOffsetY(idx, layers.size, layerSpread * 8f)
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = layer.accent.copy(alpha = 0.09f),
                                        border = BorderStroke(1.dp, layer.accent.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .graphicsLayer {
                                                rotationX = baseTiltX + spatial.effectivePitch * 0.25f
                                                rotationY = spatial.effectiveRoll * -0.25f
                                                cameraDistance = camDist
                                                translationX = depthShift * density.density * 0.35f
                                            }
                                            .clickable { layer.onOpen() }
                                            .testTag(layer.tag)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(layer.accent.copy(alpha = 0.18f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = layer.icon,
                                                        contentDescription = null,
                                                        tint = layer.accent,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column {
                                                    Text(
                                                        text = layer.title,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 13.sp
                                                    )
                                                    Text(
                                                        text = layer.subtitle,
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = layer.metric,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 13.sp,
                                                    color = layer.accent
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                    contentDescription = null,
                                                    tint = layer.accent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Spatial System Controls Card
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.spatial_controls_title),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleSpatialEnabled(!spatialEnabled) },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.settings_spatial_title),
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_spatial_subtitle),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = spatialEnabled,
                                    onCheckedChange = onToggleSpatialEnabled,
                                    colors = SwitchDefaults.colors(checkedThumbColor = OceanBlue),
                                    modifier = Modifier.testTag("spatial_studio_enable_switch")
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(R.string.spatial_intensity_label),
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = "${(spatialIntensity * 100).toInt()}%",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = OceanBlue
                                    )
                                }
                                Slider(
                                    value = spatialIntensity,
                                    onValueChange = onChangeSpatialIntensity,
                                    valueRange = 0.2f..1f,
                                    enabled = spatialEnabled,
                                    colors = SliderDefaults.colors(
                                        thumbColor = OceanBlue,
                                        activeTrackColor = OceanBlue
                                    ),
                                    modifier = Modifier.testTag("spatial_intensity_slider")
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = spatialEnabled) { onToggleAmbientGrid(!spatialAmbientGrid) },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Grid4x4,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = stringResource(R.string.spatial_grid_title),
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            text = stringResource(R.string.spatial_grid_subtitle),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = spatialAmbientGrid,
                                    onCheckedChange = onToggleAmbientGrid,
                                    enabled = spatialEnabled,
                                    colors = SwitchDefaults.colors(checkedThumbColor = OceanBlue),
                                    modifier = Modifier.testTag("spatial_grid_switch")
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}
