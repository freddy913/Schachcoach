package de.schachcoach.vision

import org.opencv.core.Mat
import org.opencv.core.Point

/** 64 Felder RGB 64x64 (CV_8UC3) -> je 13 Wahrscheinlichkeiten: leer, P,N,B,R,Q,K, p,n,b,r,q,k. */
interface FigurenErkenner {
    fun klassifiziere(felder: List<Mat>): Array<FloatArray>
}

enum class Art { SCREENSHOT, FOTO }

/** Schluessel fuer Meldungen; die App bildet sie auf Ressourcen ab. */
enum class Meldung { KEIN_BRETT, UNSICHER, KOENIG_FEHLT, ZWEI_KOENIGE, BAUER_AUF_GRUNDREIHE, AUSRICHTUNG_UNSICHER }

/** Die Seite am Zug ist aus einem Bild nicht erkennbar. */
enum class SeiteAmZug { VOM_NUTZER_FESTZULEGEN }

/**
 * Gefundenes Brett. Ecken in Pixeln des Eingabebildes in der Reihenfolge oben-links, oben-rechts,
 * unten-rechts, unten-links (Aussenecken des 8x8-Feldes, ohne Rahmen).
 * [brett] ist das entzerrte RGB-Bild 512x512 (CV_8UC3); [homographie] (3x3, CV_64F) bildet
 * Eingabebild-Koordinaten auf [brett]-Koordinaten ab. Beide Mats gehoeren dem Aufrufer ([gibFrei]).
 */
class Brettfund(
    val ecken: List<Point>,
    val konfidenz: Double,
    val art: Art,
    val brett: Mat,
    val homographie: Mat,
) {
    fun gibFrei() {
        brett.release()
        homographie.release()
    }
}
