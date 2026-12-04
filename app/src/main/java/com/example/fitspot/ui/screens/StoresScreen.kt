package com.example.fitspot.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitspot.R
import com.example.fitspot.data.FusedLocationSource
import com.example.fitspot.models.StockStatus
import com.example.fitspot.models.Store
import com.example.fitspot.viewmodel.StoresError
import com.example.fitspot.viewmodel.StoresViewModel
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import kotlinx.coroutines.launch

private fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

@Composable
fun StoresScreen(viewModel: StoresViewModel = viewModel()) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()
    val locationSource = remember { FusedLocationSource(context) }
    // Checked once (and after the permission dialog), not on every recomposition.
    var locationGranted by remember { mutableStateOf(hasLocationPermission(context)) }
    val cameraState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(39.9992, -83.0129), 12f) // Columbus, OH fallback
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        locationGranted = grants.values.any { it }
        if (locationGranted) viewModel.findNearby(locationSource)
        else viewModel.setError(StoresError.PERMISSION_DENIED)
    }

    // Recenter on the user once stores are loaded
    LaunchedEffect(state.userLat, state.userLng) {
        val lat = state.userLat
        val lng = state.userLng
        if (lat != null && lng != null) {
            cameraState.animate(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lng), 14f))
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            stringResource(R.string.stores_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(Modifier.height(12.dp))

        Button(
            onClick = {
                if (hasLocationPermission(context)) {
                    locationGranted = true
                    viewModel.findNearby(locationSource)
                } else permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            },
            enabled = !state.isLoading,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (state.isLoading) CircularProgressIndicator(Modifier.height(20.dp), strokeWidth = 2.dp)
            else Text(stringResource(R.string.stores_find))
        }

        state.error?.let { error ->
            Spacer(Modifier.height(8.dp))
            Text(errorText(error), color = MaterialTheme.colorScheme.error)
        }

        Spacer(Modifier.height(12.dp))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraState,
                contentDescription = stringResource(R.string.stores_map_description),
                properties = MapProperties(isMyLocationEnabled = locationGranted),
                onMapClick = { viewModel.select(null) }
            ) {
                state.stores.forEach { store ->
                    // keyed + remembered per store, so recompositions don't rebuild every marker
                    key(store.id) {
                        val markerState = rememberUpdatedMarkerState(
                            position = LatLng(store.latitude, store.longitude)
                        )
                        Marker(
                            state = markerState,
                            title = store.name,
                            onClick = { viewModel.select(store); false }
                        )
                    }
                }
            }
        }

        state.selected?.let { store ->
            Spacer(Modifier.height(12.dp))
            StoreDetailsCard(store = store, onDirections = { openDirections(context, store) })
        }

        if (state.stores.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 150.dp)) {
                items(state.visibleStores, key = { it.id }) { store ->
                    StoreRow(
                        store = store,
                        selected = store.id == state.selected?.id,
                        onClick = {
                            viewModel.select(store)
                            scope.launch {
                                cameraState.animate(
                                    CameraUpdateFactory.newLatLngZoom(
                                        LatLng(store.latitude, store.longitude), 15f
                                    )
                                )
                            }
                        }
                    )
                    HorizontalDivider()
                }
                if (state.canShowMore) {
                    item(key = "show-more") {
                        TextButton(onClick = viewModel::showMore, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.stores_show_more))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun errorText(error: StoresError): String = stringResource(
    when (error) {
        StoresError.PERMISSION_DENIED -> R.string.stores_error_permission
        StoresError.LOCATION_UNAVAILABLE -> R.string.stores_error_location
        StoresError.LOAD_FAILED -> R.string.stores_error_load
    }
)

@Composable
private fun distanceText(meters: Float): String =
    if (meters < 1000f) stringResource(R.string.stores_distance_m, meters.toInt())
    else stringResource(R.string.stores_distance_km, meters / 1000f)

@Composable
private fun stockLabel(stock: StockStatus): String = stringResource(
    when (stock) {
        StockStatus.IN_STOCK -> R.string.stores_stock_in
        StockStatus.LOW_STOCK -> R.string.stores_stock_low
        StockStatus.OUT_OF_STOCK -> R.string.stores_stock_out
    }
)

@Composable
private fun StoreRow(store: Store, selected: Boolean, onClick: () -> Unit) {
    val distance = distanceText(store.distanceMeters)
    val description = stringResource(R.string.stores_row_description, store.name, distance)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Read as one item ("Zara, 560 m away") with its selected state, not as two texts.
            .semantics(mergeDescendants = true) {
                contentDescription = description
                this.selected = selected
            }
            .clickable(onClick = onClick)
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surface
            )
            .padding(vertical = 14.dp, horizontal = 8.dp), // >= 48dp tall touch target
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(store.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.clearAndSetSemantics { })
        Text(distance, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.clearAndSetSemantics { })
    }
}

@Composable
private fun StoreDetailsCard(store: Store, onDirections: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(store.name, style = MaterialTheme.typography.titleLarge)
            Text(distanceText(store.distanceMeters), style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.stores_stock_estimated, stockLabel(store.stock)),
                style = MaterialTheme.typography.bodyMedium,
                color = when (store.stock) {
                    StockStatus.IN_STOCK -> MaterialTheme.colorScheme.primary
                    StockStatus.LOW_STOCK -> MaterialTheme.colorScheme.tertiary
                    StockStatus.OUT_OF_STOCK -> MaterialTheme.colorScheme.error
                }
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = onDirections, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.stores_directions))
            }
        }
    }
}

private fun openDirections(context: Context, store: Store) {
    val navIntent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("google.navigation:q=${store.latitude},${store.longitude}")
    )
    val webIntent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse(
            "https://www.google.com/maps/dir/?api=1&destination=${store.latitude},${store.longitude}"
        )
    )
    try {
        context.startActivity(navIntent)
    } catch (e: ActivityNotFoundException) {
        try {
            context.startActivity(webIntent)
        } catch (e2: ActivityNotFoundException) {
            Toast.makeText(context, R.string.stores_no_maps_app, Toast.LENGTH_SHORT).show()
        }
    }
}
