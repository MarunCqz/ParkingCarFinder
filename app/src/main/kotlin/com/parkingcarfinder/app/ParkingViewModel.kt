package com.parkingcarfinder.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.parkingcarfinder.app.data.CleanupWorker
import com.parkingcarfinder.app.data.ParkingRecord
import com.parkingcarfinder.app.data.ParkingLocation
import com.parkingcarfinder.app.data.SavedPlace
import com.parkingcarfinder.app.data.FrequentPlaceKind
import com.parkingcarfinder.app.data.ParkingRepository
import com.parkingcarfinder.app.data.ParkingRules
import com.parkingcarfinder.app.data.RecordDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ParkingUiState(
    val loading: Boolean = true,
    val records: List<ParkingRecord> = emptyList(),
    val retentionDays: Int = 7,
    val now: Long = System.currentTimeMillis(),
    val fatalError: String? = null,
    val vehicleAddress: String? = null,
    val vehicleName: String? = null,
    val home: SavedPlace? = null,
    val company: SavedPlace? = null,
) {
    val currentRecord: ParkingRecord?
        get() = records.firstOrNull { it.status.name == "CURRENT" }

    fun record(id: String): ParkingRecord? = records.firstOrNull { it.id == id }
}

class ParkingViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ParkingRepository(application)
    private val initialized = MutableStateFlow(false)
    private val initError = MutableStateFlow<String?>(null)
    val storageBytes = MutableStateFlow(0L)
    val saving = MutableStateFlow(false)

    private val clock = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(30_000)
        }
    }

    val uiState = combine(
        repository.records,
        repository.preferences,
        clock,
        initialized,
        initError,
    ) { records, preferences, now, ready, error ->
        ParkingUiState(
            loading = !ready && error == null,
            records = records.filter { it.expiresAt > now },
            retentionDays = preferences.retentionDays,
            now = now,
            fatalError = error,
            vehicleAddress = preferences.vehicleAddress,
            vehicleName = preferences.vehicleName,
            home = preferences.home,
            company = preferences.company,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ParkingUiState(),
    )

    init {
        viewModelScope.launch {
            try {
                repository.initialize()
                CleanupWorker.schedule(application)
                refreshStorage()
            } catch (error: Throwable) {
                initError.value = error.message ?: "本地数据初始化失败"
            } finally {
                initialized.value = true
            }
        }
    }

    fun createRecord(draft: RecordDraft, onResult: (Result<String>) -> Unit) {
        runOperation(onResult) { repository.createRecord(draft) }
    }

    fun updateRecord(draft: RecordDraft, onResult: (Result<String>) -> Unit) {
        runOperation(onResult) { repository.updateRecord(draft) }
    }

    fun markFound(recordId: String, onResult: (Result<Unit>) -> Unit) {
        runOperation(onResult) { repository.markFound(recordId) }
    }

    fun extendRecord(recordId: String, days: Int, onResult: (Result<Unit>) -> Unit) {
        runOperation(onResult) { repository.extendRecord(recordId, days) }
    }

    fun updateRecordLocation(
        recordId: String,
        location: ParkingLocation,
        onResult: (Result<Unit>) -> Unit,
    ) {
        runOperation(onResult) { repository.updateRecordLocation(recordId, location) }
    }

    fun deleteRecord(recordId: String, onResult: (Result<Unit>) -> Unit) {
        runOperation(onResult) { repository.deleteRecord(recordId) }
    }

    fun deleteRecords(
        recordIds: Set<String>,
        onResult: (Result<List<String>>) -> Unit,
    ) {
        runOperation(onResult) { repository.deleteRecords(recordIds) }
    }

    fun exportPhoto(path: String, onResult: (Result<String>) -> Unit) {
        runOperation(onResult) { repository.exportToGallery(path) }
    }

    fun loadDemoRecord(onResult: (Result<String>) -> Unit) {
        runOperation(onResult) { repository.loadDemoRecord() }
    }

    fun setRetentionDays(days: Int, onResult: (Result<Unit>) -> Unit = {}) {
        runOperation(onResult) { repository.setRetentionDays(days) }
    }

    fun selectVehicle(address: String, name: String, onResult: (Result<Unit>) -> Unit) {
        runOperation(onResult) { repository.selectVehicle(address, name) }
    }

    fun clearVehicle(onResult: (Result<Unit>) -> Unit) {
        runOperation(onResult) { repository.clearVehicle() }
    }

    fun saveFrequentPlace(
        kind: FrequentPlaceKind,
        location: ParkingLocation,
        onResult: (Result<Unit>) -> Unit,
    ) {
        runOperation(onResult) { repository.saveFrequentPlace(kind, location) }
    }

    fun clearFrequentPlace(kind: FrequentPlaceKind, onResult: (Result<Unit>) -> Unit) {
        runOperation(onResult) { repository.clearFrequentPlace(kind) }
    }

    fun cleanupNow(onResult: (Result<Int>) -> Unit) {
        runOperation(onResult) {
            val removed = repository.cleanupExpired()
            refreshStorage()
            removed
        }
    }

    fun refreshStorage() {
        viewModelScope.launch {
            storageBytes.value = withContext(Dispatchers.IO) { repository.storageBytes() }
        }
    }

    private fun <T> runOperation(
        onResult: (Result<T>) -> Unit,
        operation: suspend () -> T,
    ) {
        if (!saving.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            val result = runCatching { operation() }
            saving.value = false
            if (result.isSuccess) refreshStorage()
            onResult(result)
        }
    }
}
