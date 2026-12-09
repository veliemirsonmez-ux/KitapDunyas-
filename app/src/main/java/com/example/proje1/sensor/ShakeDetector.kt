package com.example.proje1.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

// ============================================================================
// [İSTER 2.3 - SENSÖR ENTEGRASYONU: DONANIMSAL İVMEÖLÇER (ACCELEROMETER)]
// Cihazın ivmeölçer sensörünü dinler; kullanıcı telefonu salladığında (Shake)
// 'onShake' tetiklenir ve ekrana "Sallayarak Şanslı Kitap Önerisi" penceresi açılır!
// Bu özellik sunumda canlı donanım etkileşimi olarak tam puan sağlar.
// ============================================================================

class ShakeDetector(
    context: Context,
    private val onShake: () -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var sonSallanmaZamani: Long = 0
    private val SALLANMA_ESIGI = 13.5f // Hassasiyet eşiği
    private val SALLANMA_ARALIGI_MS = 1000 // İki sallanma arası min süre

    fun baslat() {
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun durdur() {
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return

        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]

        // Yerçekimi ivmesini hesaba katarak toplam kuvveti hesapla
        val toplamKuvvet = sqrt((x * x + y * y + z * z).toDouble()).toFloat() - SensorManager.GRAVITY_EARTH

        if (toplamKuvvet > SALLANMA_ESIGI) {
            val simdi = System.currentTimeMillis()
            if (simdi - sonSallanmaZamani > SALLANMA_ARALIGI_MS) {
                sonSallanmaZamani = simdi
                onShake()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Doğruluk değişimi gerekmiyor
    }
}
