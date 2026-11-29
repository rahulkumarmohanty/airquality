package com.aeronest.app.ui.screens.roomscan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aeronest.app.data.repository.AirQualityRepository
import com.aeronest.app.data.repository.RoomScanRepository
import com.aeronest.app.domain.model.RoomAudit
import com.aeronest.app.domain.model.RoomHackPin
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class ScanUiState(
    val roomType: String = "Bedroom",
    val analyzing: Boolean = false,
    val audit: RoomAudit? = null,
    val bitmap: Bitmap? = null,
    val showSheet: Boolean = false,
    val selectedPin: Int? = null,
    val error: String? = null,
)

val ROOM_TYPES = listOf("Bedroom", "Kitchen", "Living room")

@HiltViewModel
class RoomScanViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val scans: RoomScanRepository,
    private val air: AirQualityRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ScanUiState())
    val state: StateFlow<ScanUiState> = _state

    val savedAudits: StateFlow<List<RoomAudit>> =
        scans.observeAudits().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setRoomType(t: String) = _state.update { it.copy(roomType = t) }

    fun onBitmapCaptured(bitmap: Bitmap) {
        viewModelScope.launch {
            _state.update { it.copy(analyzing = true, error = null, bitmap = bitmap) }
            val pm25 = (air.cachedForecast()?.current?.pm25) ?: DEFAULT_PM25
            runCatching { scans.analyzeAndSave(bitmap, pm25, _state.value.roomType) }
                .onSuccess { a -> _state.update { it.copy(analyzing = false, audit = a, showSheet = true) } }
                .onFailure { e -> _state.update { it.copy(analyzing = false, bitmap = null, error = "Couldn't analyse the photo: ${e.message}") } }
        }
    }

    fun onGalleryUri(uri: Uri) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                }.getOrNull()
            }
            if (bmp == null) _state.update { it.copy(error = "Couldn't open that image.") } else onBitmapCaptured(bmp)
        }
    }

    fun open(audit: RoomAudit) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(audit.imagePath) }
            _state.update { it.copy(audit = audit, bitmap = bmp, showSheet = true, selectedPin = null, error = if (bmp == null) "Saved image is missing." else null) }
        }
    }

    fun toggleHack(index: Int) {
        val audit = _state.value.audit ?: return
        val pins = audit.pins.mapIndexed { i, p -> if (i == index) p.copy(applied = !p.applied) else p }
        _state.update { it.copy(audit = audit.copy(pins = pins)) }
        viewModelScope.launch { scans.savePins(audit.id, pins) }
    }

    fun selectPin(i: Int?) = _state.update { it.copy(selectedPin = i, showSheet = true) }
    fun setSheet(show: Boolean) = _state.update { it.copy(showSheet = show) }
    fun close() = _state.update { it.copy(audit = null, bitmap = null, showSheet = false, selectedPin = null) }
    fun deleteAudit(a: RoomAudit) { viewModelScope.launch { scans.delete(a) } }
    fun clearError() = _state.update { it.copy(error = null) }

    private companion object { const val DEFAULT_PM25 = 60.0 }
}

/** Combined indoor reduction of applied hacks (multiplicative, capped at 85%). */
fun List<RoomHackPin>.combinedReduction(): Int {
    val remaining = filter { it.applied }.fold(1.0) { acc, p -> acc * (1 - p.estimatedPm25ReductionPercent / 100.0) }
    return ((1 - remaining) * 100).toInt().coerceAtMost(85)
}
