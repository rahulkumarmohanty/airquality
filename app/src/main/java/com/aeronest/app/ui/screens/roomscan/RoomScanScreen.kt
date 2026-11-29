package com.aeronest.app.ui.screens.roomscan

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeronest.app.domain.model.CostTier
import com.aeronest.app.ui.components.AeroCard
import com.aeronest.app.ui.components.ArPinOverlay
import com.aeronest.app.ui.components.MicroBadge
import com.aeronest.app.ui.theme.MintGreen
import com.aeronest.app.ui.theme.WarmAmber

@Composable
fun RoomScanScreen(viewModel: RoomScanViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val saved by viewModel.savedAudits.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val bitmap = state.bitmap
        if (bitmap != null && (state.audit != null || state.analyzing)) {
            ResultView(state, viewModel)
        } else {
            CaptureView(state, saved, viewModel)
        }
        if (state.analyzing) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = MintGreen)
                    Text("Scanning your room…", color = Color.White, modifier = Modifier.padding(top = 12.dp))
                }
            }
        }
    }
}

@Composable
private fun CaptureView(state: ScanUiState, saved: List<com.aeronest.app.domain.model.RoomAudit>, vm: RoomScanViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCamera by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCamera = it }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let(vm::onGalleryUri) }
    val imageCapture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }

    Box(Modifier.fillMaxSize()) {
        if (hasCamera) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PreviewView(ctx).also { pv ->
                        val future = ProcessCameraProvider.getInstance(ctx)
                        future.addListener({
                            runCatching {
                                val provider = future.get()
                                val preview = Preview.Builder().build().also { it.surfaceProvider = pv.surfaceProvider }
                                provider.unbindAll()
                                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                    }
                },
            )
        } else {
            Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Camera access lets AeroNest scan your room for indoor air hacks.", color = Color.White)
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }, modifier = Modifier.padding(top = 16.dp)) { Text("Allow camera") }
                Text("…or pick a photo from your gallery below.", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(top = 12.dp))
            }
        }

        Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ROOM_TYPES.forEach { t -> FilterChip(selected = state.roomType == t, onClick = { vm.setRoomType(t) }, label = { Text(t) }) }
            }
            state.error?.let {
                Text(it, color = Color.White, modifier = Modifier.padding(top = 8.dp).background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp)).padding(8.dp).clickable { vm.clearError() })
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (saved.isNotEmpty()) {
                LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(saved, key = { it.id }) { a ->
                        AssistChip(onClick = { vm.open(a) }, label = { Text("${a.roomType} · ${a.pins.size} hacks") })
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { gallery.launch("image/*") }, modifier = Modifier.size(52.dp).background(Color.White.copy(alpha = 0.2f), CircleShape)) {
                    Icon(Icons.Default.PhotoLibrary, "Pick from gallery", tint = Color.White)
                }
                Box(
                    Modifier.size(76.dp).clip(CircleShape).background(Color.White).padding(5.dp).clip(CircleShape).background(MintGreen)
                        .clickable(enabled = hasCamera && !state.analyzing) {
                            imageCapture.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
                                override fun onCaptureSuccess(image: ImageProxy) {
                                    val bmp = image.toRotatedBitmap()
                                    image.close()
                                    vm.onBitmapCaptured(bmp)
                                }
                                override fun onError(exception: ImageCaptureException) { vm.clearError() }
                            })
                        },
                )
                Box(Modifier.size(52.dp))
            }
        }
    }
}

private fun ImageProxy.toRotatedBitmap(): Bitmap {
    val bmp = toBitmap()
    val deg = imageInfo.rotationDegrees
    if (deg == 0) return bmp
    return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg.toFloat()) }, true)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResultView(state: ScanUiState, vm: RoomScanViewModel) {
    val bitmap = state.bitmap ?: return
    val audit = state.audit

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().aspectRatio(bitmap.width.toFloat() / bitmap.height)) {
            Image(bitmap.asImageBitmap(), "Room photo", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            if (audit != null) ArPinOverlay(audit.pins, state.selectedPin, vm::selectPin)
        }
        IconButton(onClick = vm::close, Modifier.align(Alignment.TopStart).statusBarsPadding().padding(8.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape)) {
            Icon(Icons.Default.Close, "Close", tint = Color.White)
        }
        if (audit != null && !state.showSheet) {
            Button(onClick = { vm.setSheet(true) }, modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp)) {
                Icon(Icons.Default.Lightbulb, null); Text(" Show AI hacks")
            }
        }
    }

    if (audit != null && state.showSheet) {
        ModalBottomSheet(onDismissRequest = { vm.setSheet(false) }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)) {
            val total = audit.pins.combinedReduction()
            LazyColumn(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("AI Indoor Hacks", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        MicroBadge("-$total% PM2.5 applied", MintGreen)
                    }
                    AeroCard(Modifier.fillMaxWidth().padding(top = 8.dp), container = MaterialTheme.colorScheme.primaryContainer) {
                        Text("Direct Impact", style = MaterialTheme.typography.labelLarge, color = MintGreen)
                        Text(audit.directImpactExplanation, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                itemsIndexed(audit.pins) { i, pin ->
                    AeroCard(Modifier.fillMaxWidth().clickable { vm.selectPin(i) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(26.dp).background(MintGreen, CircleShape), contentAlignment = Alignment.Center) { Text("${i + 1}", color = Color.White) }
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(pin.hackTitle, style = MaterialTheme.typography.titleMedium)
                                Text("${pin.label} · ${pin.issue}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = pin.applied, onCheckedChange = { vm.toggleHack(i) })
                        }
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MicroBadge("-${pin.estimatedPm25ReductionPercent}% PM2.5", MintGreen)
                            MicroBadge(pin.costTier.label, if (pin.costTier == CostTier.MEDIUM) WarmAmber else MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(if (pin.applied) "Saved" else "Apply / Save", style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.CenterVertically))
                        }
                        Text(pin.whyItWorks, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                item { Box(Modifier.size(24.dp)) }
            }
        }
    }
}
