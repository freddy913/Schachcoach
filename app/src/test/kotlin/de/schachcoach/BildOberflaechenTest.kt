package de.schachcoach

import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.assertTextContains
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.core.app.ActivityOptionsCompat
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.schachcoach.core.auswertung.PartieKennzahlen
import de.schachcoach.core.auswertung.Nutzerfarbe
import de.schachcoach.daten.Darstellung
import de.schachcoach.ui.SchachOberflaeche
import de.schachcoach.vision.Meldung
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

private const val ITALIENISCH = "r1bqk1nr/pppp1ppp/2n5/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQK2R"

/** Bildschirme der Bildeingabe, Mehrbild und Auswertung samt Bildschirmfotos. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BildOberflaechenTest {
    @get:Rule
    val regel = createComposeRule()

    private val engine = FakeEngine().also(::narrenmattEngine)
    private val erkennung = FakeErkennung()
    private val einlerner = FakeEinlerner()
    private val container = testContainer(engine).also {
        it.erkennung = erkennung
        it.einlerner = einlerner
    }
    private lateinit var nav: NavHostController

    private enum class Art(val qualifiers: String, val schrift: Float, val dunkel: Boolean) {
        HELL("de-rDE-w411dp-h891dp-xxhdpi", 1f, false),
        DUNKEL("de-rDE-w411dp-h891dp-xxhdpi", 1f, true),
        QUER("de-rDE-w891dp-h411dp-land-xxhdpi", 1f, false),
        GROSS("de-rDE-w360dp-h640dp-xhdpi", 1.3f, false),
    }

    /** Beantwortet Kamera-Berechtigung, Aufnahme und Bildauswahl ohne System. */
    private var kameraErlaubt = false
    private var auswahl: List<Uri> = emptyList()
    private val registry = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(code: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                val ergebnis: Any? = when (contract) {
                    is ActivityResultContracts.RequestPermission -> kameraErlaubt
                    is ActivityResultContracts.PickVisualMedia -> auswahl.firstOrNull()
                    is ActivityResultContracts.PickMultipleVisualMedia -> auswahl
                    is ActivityResultContracts.TakePicture -> {
                        val context = ApplicationProvider.getApplicationContext<Context>()
                        context.contentResolver.openInputStream(testBild())!!.use { ein ->
                            context.contentResolver.openOutputStream(input as Uri)!!.use { ein.copyTo(it) }
                        }
                        true
                    }
                    else -> error("unerwartet: $contract")
                }
                @Suppress("UNCHECKED_CAST")
                dispatchResult(code, ergebnis as O)
            }
        }
    }

    private fun starte(art: Art = Art.HELL) {
        RuntimeEnvironment.setQualifiers(art.qualifiers)
        container.einstellungen.aendere { it.copy(darstellung = if (art.dunkel) Darstellung.DUNKEL else Darstellung.HELL) }
        regel.setContent {
            nav = rememberNavController()
            ansicht = LocalView.current
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, art.schrift),
                LocalActivityResultRegistryOwner provides registry,
            ) { SchachOberflaeche(container, nav) }
        }
        regel.waitForIdle()
    }

    private lateinit var ansicht: android.view.View

    private fun oeffne(route: String) = regel.runOnUiThread { nav.navigate(route) }

    private fun da(tag: String) = regel.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun bis(tag: String) = regel.waitUntil(15_000) { da(tag) }
    private fun tippe(tag: String) {
        bis(tag)
        regel.onNodeWithTag(tag).performClick()
    }

    private fun foto(name: String) {
        regel.waitForIdle()
        // Miniaturen und Originalbild laden im Hintergrund.
        Thread.sleep(300)
        regel.waitForIdle()
        val wurzeln = regel.onAllNodes(isRoot())
        wurzeln[wurzeln.fetchSemanticsNodes().size - 1].captureRoboImage("build/screens/$name.png")
    }

    private fun korrektur(art: Art) {
        starte(art)
        val s = "f_" + art.name.lowercase()
        erkennung.vorrat += erkennung(ITALIENISCH, unsicher = listOf(18, 34), meldungen = setOf(Meldung.AUSRICHTUNG_UNSICHER))
        oeffne("bild")
        bis("galerie")
        foto("${s}_1_quelle")
        tippe("kamera")
        bis("kamera_verweigert")
        foto("${s}_1_kamera_verweigert")
        auswahl = listOf(testBild())
        tippe("galerie")
        bis("weiter")
        foto("${s}_2_korrektur")
        regel.onNodeWithTag("weiter").assertIsNotEnabled()
        // Im Querformat scrollt die Leiste mit den Werkzeugen, hochkant steht sie fest unten.
        if (art == Art.QUER) regel.onNodeWithTag("zugrecht_w").performScrollTo()
        regel.onNodeWithTag("zugrecht_w").performClick()
        regel.onNodeWithTag("weiter").assertIsEnabled()
        regel.onNodeWithTag("palette_P").performScrollTo()
        foto("${s}_2_korrektur_palette")
        regel.onNodeWithTag("ecken_anpassen").performScrollTo().performClick()
        bis("ecken_ok")
        foto("${s}_3_ecken")
        regel.onNodeWithTag("ecken").performTouchInput { swipe(center * 0.4f, center * 0.5f, 600) }
    }

    @Test fun korrekturHell() {
        korrektur(Art.HELL)
        erkennung.gib(ITALIENISCH)
        tippe("ecken_ok")
        bis("weiter")
        assertEquals(1, erkennung.eckenAufrufe.size)
        tippe("zugrecht_w")
        tippe("weiter")
        bis("brett")
        regel.waitUntil(15_000) { nav.currentBackStackEntry?.destination?.route == "analyse/{id}" }
    }

    @Test fun korrekturDunkel() = korrektur(Art.DUNKEL)
    @Test fun korrekturQuer() = korrektur(Art.QUER)
    @Test fun korrekturGross() = korrektur(Art.GROSS)

    private fun einlernen(art: Art) {
        starte(art)
        val s = "f_" + art.name.lowercase()
        oeffne("bild")
        tippe("einlernen")
        bis("foto_0")
        foto("${s}_10_einlernen")
        for (i in 0..1) {
            auswahl = listOf(testBild())   // der Import löscht die Quelldatei
            regel.onNodeWithTag("galerie_$i").performScrollTo().performClick()
            bis("ecken_ok")
            if (i == 0) foto("${s}_10_einlernen_ecken")
            regel.onNodeWithTag("ecken_ok").performClick()
            bis("lernen")
        }
        regel.onNodeWithTag("lernen").performScrollTo()
        foto("${s}_10_einlernen_bereit")
        regel.onNodeWithTag("lernen").assertIsEnabled().performClick()
        bis("aktiv")
        regel.onNodeWithTag("aktiv").performScrollTo()
        foto("${s}_10_einlernen_fertig")
        regel.onNodeWithTag("zuruecksetzen").performClick()
        regel.waitUntil(15_000) { !da("aktiv") }
    }

    private fun sprachwahl(art: Art) {
        starte(art)
        oeffne("einstellungen")
        regel.onNodeWithTag("sprache_ENGLISCH").performScrollTo()
        foto("f_${art.name.lowercase()}_11_einstellungen")
    }

    @Test fun einstellungenHell() = sprachwahl(Art.HELL)
    @Test fun einstellungenGross() = sprachwahl(Art.GROSS)

    @Test fun lizenzenNennenDieTrainingssaetze() {
        starte(Art.HELL)
        oeffne("lizenzen")
        bis("lizenz_0")
        regel.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("lizenz_7"))
        regel.onNodeWithTag("lizenz_6").assertTextContains("nicht kommerzielle", substring = true)
        regel.onNodeWithTag("lizenz_7").assertTextContains("neverRare", substring = true).assertTextContains("James Faure", substring = true)
        foto("f_hell_12_lizenzen")
    }

    private fun imStapel(ziel: String) = nav.currentBackStack.value.count { it.destination.route == ziel }

    /** F2: Ein zweites geteiltes Bild führt zum vorhandenen Bildschirm zurück. */
    @Test fun f02TeilenOeffnetKeinenZweitenBildschirm() {
        starte()
        erkennung.gib(ITALIENISCH, ITALIENISCH)
        container.eingang.value = listOf(testBild())
        bis("zugrecht_w")
        regel.runOnUiThread { nav.navigate("einstellungen") }
        regel.waitForIdle()
        container.eingang.value = listOf(testBild())
        warte("zweites Bild") { regel.waitForIdle(); container.eingang.value.isEmpty() && erkennung.aufrufe == 2 }
        regel.waitForIdle()
        assertEquals(1, imStapel("bild"))
    }

    /** F2: Vor dem Ersetzen einer angefangenen Partie wird gefragt. */
    @Test fun f02GeteilteBilderErsetzenNurNachRueckfrage() {
        starte()
        erkennung.gib(ITALIENISCH, ITALIENISCH)
        container.eingang.value = List(2) { testBild() }
        bis("uebersicht")
        container.eingang.value = List(2) { testBild() }
        bis("ersetzen")
        assertEquals(2, erkennung.aufrufe)
        regel.onNodeWithTag("ersetzen_nein").performClick()
        regel.waitForIdle()
        assertEquals(emptyList(), container.eingang.value)
        assertEquals(2, erkennung.aufrufe)
        erkennung.gib(ITALIENISCH, ITALIENISCH)
        container.eingang.value = List(2) { testBild() }
        bis("ersetzen")
        tippe("ersetzen")
        warte("neue Partie") { regel.waitForIdle(); erkennung.aufrufe == 4 }
        assertEquals(1, imStapel("mehrbild"))
    }

    /** F19: Die Beschriftung sagt, dass alle gleichen Bilder entfernt werden. */
    @Test fun f19EntfernenNenntDieAnzahl() {
        starte()
        val q = stellungen("e2e4")
        erkennung.gib(q[0], q[0], q[1])
        oeffne("mehrbild")
        auswahl = List(3) { testBild() }
        tippe("galerie")
        bis("entfernen_0")
        regel.onNodeWithTag("entfernen_0", useUnmergedTree = false).assertTextContains("Alle 2 entfernen")
    }

    @Test fun einlernenHell() = einlernen(Art.HELL)
    @Test fun einlernenDunkel() = einlernen(Art.DUNKEL)
    @Test fun einlernenQuer() = einlernen(Art.QUER)
    @Test fun einlernenGross() = einlernen(Art.GROSS)

    @Test fun fotoMitKameraWirdUebernommenUndDieRohdateiEntfernt() {
        erkennung.gib(ITALIENISCH)
        kameraErlaubt = true
        starte()
        oeffne("bild")
        tippe("kamera")
        bis("weiter")
        assertEquals(1, erkennung.aufrufe)
        val cache = ApplicationProvider.getApplicationContext<Context>().cacheDir
        assertEquals(0, java.io.File(cache, "bilder/aufnahme").listFiles()!!.size)
    }

    @Test fun ziehenAmGriffAendertDieReihenfolge() {
        val p = stellungen("e2e4", "e7e5")
        erkennung.gib(p[0], p[1], p[2])
        starte()
        auswahl = List(3) { testBild() }
        oeffne("mehrbild")
        tippe("galerie")
        bis("uebergang_1_2")
        regel.onNodeWithTag("griff_0").performTouchInput { swipe(center, center.copy(y = center.y + 500f), 500) }
        // Stellung 1 liegt jetzt hinter Stellung 2.
        regel.waitUntil(15_000) { !da("uebergang_1_2") }
    }

    @Test fun geteiltesBildOeffnetKorrekturUndLeertDenEingang() {
        erkennung.gib(ITALIENISCH)
        starte()
        container.eingang.value = listOf(testBild())
        bis("weiter")
        assertEquals(emptyList(), container.eingang.value)
    }

    @Test fun mehrereGeteilteBilderOeffnenDiePartie() {
        val p = stellungen("e2e4", "e7e5")
        erkennung.gib(p[2], p[0], p[1])
        starte()
        container.eingang.value = List(3) { testBild() }
        bis("speichern")
        assertEquals(emptyList(), container.eingang.value)
    }

    private fun mehrbild(art: Art) {
        starte(art)
        val s = "f_" + art.name.lowercase()
        val q = stellungen("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5", "b1c3", "g8f6", "d2d3", "d7d6")
        erkennung.vorrat += erkennung(q[0], meldungen = setOf(Meldung.AUSRICHTUNG_UNSICHER))
        erkennung.vorrat += erkennung(q[1], meldungen = setOf(Meldung.UNSICHER))
        erkennung.gib(q[3], q[10])
        oeffne("mehrbild")
        bis("galerie")
        foto("${s}_4_mehrbild_leer")
        auswahl = List(4) { testBild() }
        tippe("galerie")
        bis("waehlen")
        // V5: Die Karte nennt unsichere Ausrichtung samt Grund.
        regel.onNodeWithTag("uebersicht").performScrollToNode(hasTestTag("stellung_0"))
        regel.onNodeWithTag("ausrichtung_0", useUnmergedTree = true).assertExists()
        foto("${s}_5_mehrbild")
        regel.onNodeWithTag("uebersicht").performScrollToNode(hasTestTag("speichern"))
        foto("${s}_5_mehrbild_unten")
        regel.onNodeWithTag("uebersicht").performScrollToNode(hasTestTag("waehlen"))
        tippe("waehlen")
        bis("kandidat_ok")
        foto("${s}_6_zugwahl")
        // F20: Erst eine angetippte Wahl lässt sich übernehmen.
        regel.onNodeWithTag("kandidat_ok").assertIsNotEnabled()
        regel.onNodeWithTag("kandidat_0").performScrollTo().performClick()
        tippe("kandidat_ok")
        regel.waitUntil(15_000) { !da("waehlen") }
        regel.onNodeWithTag("uebersicht").performScrollToNode(hasTestTag("korrigieren_0"))
        tippe("korrigieren_0")
        bis("weiter")
        foto("${s}_7_mehrbild_korrektur")
    }

    @Test fun mehrbildHell() = mehrbild(Art.HELL)
    @Test fun mehrbildDunkel() = mehrbild(Art.DUNKEL)
    @Test fun mehrbildQuer() = mehrbild(Art.QUER)
    @Test fun mehrbildGross() = mehrbild(Art.GROSS)

    @Test fun partieSpeichernUndAuswertenAusDerUebersicht() {
        val p = stellungen("f2f3", "e7e5", "g2g4", "d8h4")
        erkennung.gib(*p.toTypedArray())
        starte()
        auswahl = List(5) { testBild() }
        oeffne("mehrbild")
        tippe("galerie")
        // Der Speichern-Knopf steht am Ende der Liste und wird erst beim Scrollen aufgebaut.
        bis("uebersicht")
        regel.waitUntil(15_000) { da("uebergang_1_2") }
        regel.onNodeWithTag("uebersicht").performScrollToNode(hasTestTag("speichern"))
        tippe("speichern")
        bis("auswerten")
        regel.onNodeWithTag("uebersicht").performScrollToNode(hasTestTag("auswerten"))
        foto("f_hell_8_gespeichert")
        tippe("auswerten")
        tippe("farbe_WEISS")
        bis("auswertung_liste")
    }

    private fun auswertung(art: Art) {
        val frueher = block { container.partien.fuegeGespeicherteEin("Früher", NARRENMATT) }
        block { container.partien.setzeAuswertung(frueher, Nutzerfarbe.WEISS, PartieKennzahlen(71.0, 30, 2, 3, 4)) }
        val id = block { container.partien.fuegeGespeicherteEin("Narrenmatt", NARRENMATT) }
        starte(art)
        val s = "f_" + art.name.lowercase()
        oeffne("auswertung/$id")
        bis("farbe_WEISS")
        foto("${s}_9_farbfrage")
        tippe("farbe_WEISS")
        bis("auswertung_liste")
        foto("${s}_9_auswertung_1")
        val liste = regel.onNodeWithTag("auswertung_liste")
        liste.performScrollToNode(hasTestTag("diagramm"))
        regel.onNodeWithTag("diagramm").performTouchInput { click(center) }
        liste.performScrollToNode(hasTestTag("auswahl"))
        foto("${s}_9_auswertung_2")
        liste.performScrollToNode(hasTestTag("wendepunkt_0"))
        foto("${s}_9_auswertung_3")
        liste.performScrollToNode(hasTestTag("zug_3"))
        foto("${s}_9_auswertung_4")
    }

    private fun androidx.compose.ui.test.TouchInjectionScope.click(o: androidx.compose.ui.geometry.Offset) {
        down(o)
        up()
    }

    @Test fun auswertungHell() = auswertung(Art.HELL)
    @Test fun auswertungDunkel() = auswertung(Art.DUNKEL)
    @Test fun auswertungQuer() = auswertung(Art.QUER)
    @Test fun auswertungGross() = auswertung(Art.GROSS)

    @Test fun laufendeAuswertungUndSprungInDieStellung() {
        engine.haengt = true
        val id = block { container.partien.fuegeGespeicherteEin("Narrenmatt", NARRENMATT) }
        starte()
        oeffne("auswertung/$id")
        tippe("farbe_BEIDE")
        bis("fortschritt")
        foto("f_hell_9_laeuft")
        assertEquals(true, ansicht.keepScreenOn, "F1: Bildschirm bleibt während der Auswertung an")
        engine.haengt = false
        tippe("abbrechen")
        bis("neu_starten")
        tippe("neu_starten")
        bis("auswertung_liste")
        regel.onNodeWithTag("auswertung_liste").performScrollToNode(hasTestTag("wendepunkt_ansehen_0"))
        tippe("wendepunkt_ansehen_0")
        bis("brett")
        warte("Pfad gesetzt") { block { container.partien.lade(id) }!!.pfad.isNotEmpty() }
    }
}
