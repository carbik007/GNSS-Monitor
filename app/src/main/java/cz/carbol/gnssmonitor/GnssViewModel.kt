package cz.carbol.gnssmonitor

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

class GnssViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = GnssRepository(application.applicationContext)
    val state = repository.state.stateIn(viewModelScope, SharingStarted.Eagerly, GnssUiState())
    fun start() = repository.start()
    fun stop() = repository.stop()
    fun hasPermission() = repository.hasPermission()

    override fun onCleared() {
        repository.stop()
        super.onCleared()
    }
}
