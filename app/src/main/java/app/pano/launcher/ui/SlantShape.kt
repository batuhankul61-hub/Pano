package app.pano.launcher.ui

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.GenericShape
import app.pano.launcher.vehicle.decimal

/** Eğik kenarların eğimi: her 100 birim yükseklikte 24 birim yana kayar. */
private const val Slope = 0.24f

/** İki kenarı da eğik tuş. */
internal val SlantShape = GenericShape { s, _ ->
    val d = s.height * Slope
    moveTo(d, 0f); lineTo(s.width, 0f); lineTo(s.width - d, s.height); lineTo(0f, s.height); close()
}

// ───────────────────────── Ana ekran ─────────────────────────

// ───────────────────────── Üst şerit ─────────────────────────

// ───────────────────────── Sol ray ─────────────────────────

// ───────────────────────── Eğik paneller ─────────────────────────

// ───────────────────────── Saat ve durum ─────────────────────────

// ───────────────────────── Alt çubuk ─────────────────────────

/** Sıcaklık yazısı taslaktaki biçimde: "22,0"; araç tam derece kabul ediyorsa "22". */
internal fun panoramaTemp(t: Float, step: Float): String = if (step >= 1f) Math.round(t).toString() else decimal(t)

