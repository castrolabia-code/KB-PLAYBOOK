package com.castrolabs.kbplaybook.narration

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Temperatura del teléfono según Android: estado térmico (API 29+, con escucha de cambios) y margen térmico
 * previsto a 10 s (API 30+). El nivel efectivo es el peor de los dos. Sin lecturas propias de sensores ni
 * valores inventados: si el sistema no informa, el nivel es [ThermalLevel.UNKNOWN].
 */
class ThermalMonitor(context: Context) {
    private val pm = context.getSystemService(PowerManager::class.java)
    private val _status = MutableStateFlow(fromStatus(pm?.currentThermalStatus ?: -1))
    /** Estado térmico informado por el sistema (cambia por escucha). */
    val status: StateFlow<ThermalLevel> = _status.asStateFlow()

    private val _level = MutableStateFlow(_status.value)
    /** Nivel efectivo: peor entre el estado y el último margen previsto leído. */
    val level: StateFlow<ThermalLevel> = _level.asStateFlow()

    @Volatile var lastHeadroom: Float = Float.NaN
        private set
    private var headroomAt = 0L

    init {
        pm?.addThermalStatusListener(context.mainExecutor) { s ->
            _status.value = fromStatus(s)
            _level.value = maxOf(_status.value, SynthesisPolicy.levelFromHeadroom(lastHeadroom))
        }
    }

    /**
     * Relee el margen térmico (como mucho cada 5 s: Android limita la frecuencia) y devuelve el nivel efectivo.
     * Llamar antes de cada síntesis.
     */
    fun refresh(): ThermalLevel {
        val now = SystemClock.elapsedRealtime()
        if (Build.VERSION.SDK_INT >= 30 && now - headroomAt >= 5_000) {
            headroomAt = now
            lastHeadroom = runCatching { pm?.getThermalHeadroom(10) ?: Float.NaN }.getOrDefault(Float.NaN)
        }
        val effective = maxOf(_status.value, SynthesisPolicy.levelFromHeadroom(lastHeadroom))
        _level.value = effective
        return effective
    }

    companion object {
        fun fromStatus(s: Int): ThermalLevel = when (s) {
            PowerManager.THERMAL_STATUS_NONE -> ThermalLevel.NORMAL
            PowerManager.THERMAL_STATUS_LIGHT -> ThermalLevel.LIGHT
            PowerManager.THERMAL_STATUS_MODERATE -> ThermalLevel.MODERATE
            PowerManager.THERMAL_STATUS_SEVERE -> ThermalLevel.SEVERE
            PowerManager.THERMAL_STATUS_CRITICAL, PowerManager.THERMAL_STATUS_EMERGENCY, PowerManager.THERMAL_STATUS_SHUTDOWN -> ThermalLevel.CRITICAL
            else -> ThermalLevel.UNKNOWN
        }
    }
}
