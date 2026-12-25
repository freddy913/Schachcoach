package de.schachcoach.mehrbild

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.github.bhlangonijr.chesslib.Side
import de.schachcoach.AppContainer
import de.schachcoach.R
import de.schachcoach.bild.BildEintrag
import de.schachcoach.bild.Bildstatus
import de.schachcoach.bild.EckenAnsicht
import de.schachcoach.bild.MAX_BILDER
import de.schachcoach.vision.Meldung
import de.schachcoach.bild.Fortschritt
import de.schachcoach.bild.KameraHinweis
import de.schachcoach.bild.KorrekturAnsicht
import de.schachcoach.bild.rememberBild
import de.schachcoach.bild.rememberBildquellen
import de.schachcoach.core.rekonstruktion.Kandidat
import de.schachcoach.core.rekonstruktion.Uebergang
import de.schachcoach.core.schach.Zuege
import de.schachcoach.ui.Navigator
import de.schachcoach.ui.bausteine.IconKnopf
import de.schachcoach.ui.bausteine.Schirm
import de.schachcoach.ui.bausteine.pgnAlsDatei
import de.schachcoach.ui.bausteine.teilePgn
import de.schachcoach.ui.brett.Brettpfeil
import de.schachcoach.ui.brett.PfeilArt
import de.schachcoach.ui.brett.Schachbrett
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

private const val OHNE = -1

@Composable
fun MehrbildScreen(container: AppContainer, navigator: Navigator, vm: MehrbildViewModel) {
    val zustand by vm.zustand.collectAsState()
    // Position zum Einfügen übersteht das Neuerstellen während der Bildauswahl.
    var einfuegenNach by rememberSaveable { mutableIntStateOf(OHNE) }
    val quellen = rememberBildquellen(mehrere = true) { bilder, kamera ->
        vm.nimm(bilder, nach = einfuegenNach.takeIf { n -> n != OHNE }, kamera = kamera)
        einfuegenNach = OHNE
    }
    val eingang by container.eingang.collectAsState()
    LaunchedEffect(eingang) {
        // Gibt es schon eine angefangene Partie, fragt der Dialog unten.
        if (eingang.size > 1 && vm.zustand.value.eintraege.isEmpty()) {
            vm.nimm(eingang, ersetzen = true)
            container.eingang.value = emptyList()
        }
    }
    var neuFragen by rememberSaveable { mutableStateOf(false) }

    val bearbeitet = zustand.bearbeitet?.let(zustand::eintrag)
    BackHandler(bearbeitet != null) { if (zustand.ecken) vm.zeigeEcken(false) else vm.bearbeite(null) }

    Schirm(
        stringResource(
            when {
                bearbeitet == null -> R.string.mehrbild_kopf
                zustand.ecken -> R.string.ecken_titel
                else -> R.string.mehrbild_korrigieren
            }
        ),
        {
            when {
                bearbeitet == null -> navigator.zurueck()
                zustand.ecken -> vm.zeigeEcken(false)
                else -> vm.bearbeite(null)
            }
        },
        aktionen = {
            if (bearbeitet == null && zustand.eintraege.isNotEmpty()) {
                TextButton({ neuFragen = true }, Modifier.testTag("neu")) { Text(stringResource(R.string.mehrbild_neu)) }
            }
        },
    ) { rand ->
        val m = Modifier.padding(rand)
        val erkennt = zustand.erkennt
        when {
            bearbeitet != null && zustand.laedt -> Fortschritt(stringResource(R.string.bild_erkennt), vm::abbrechen, m)
            bearbeitet != null && zustand.ecken ->
                EckenAnsicht(vm.sitzung.bild(bearbeitet), bearbeitet, vm::setzeEcken, { vm.zeigeEcken(false) }, m)
            bearbeitet != null -> KorrekturAnsicht(
                vm.sitzung.bild(bearbeitet), bearbeitet, vm::aendere, { vm.zeigeEcken(true) },
                onFertig = { vm.bearbeite(null) }, onFoto = vm::setzeFoto, einzelbild = false, modifier = m,
            )
            erkennt != null -> Fortschritt(
                stringResource(R.string.mehrbild_erkennt, erkennt.first + 1, erkennt.second), vm::abbrechen, m,
                anteil = erkennt.first.toFloat() / erkennt.second,
            )
            zustand.laedt -> Fortschritt(stringResource(R.string.mehrbild_laedt), vm::abbrechen, m)
            zustand.eintraege.isEmpty() -> Leer(quellen.galerie, quellen.kamera, quellen.kameraVerweigert, zustand.unlesbar, m)
            else -> Uebersicht(
                zustand, vm, navigator, m,
                onErgaenzen = { nach ->
                    einfuegenNach = nach ?: OHNE
                    quellen.galerie()
                },
                onKamera = {
                    einfuegenNach = OHNE
                    quellen.kamera()
                },
                kameraVerweigert = quellen.kameraVerweigert,
            )
        }
    }

    if (eingang.size > 1 && zustand.eintraege.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { container.eingang.value = emptyList() },
            title = { Text(stringResource(R.string.mehrbild_ersetzen_titel)) },
            text = { Text(stringResource(R.string.mehrbild_verwerfen)) },
            confirmButton = {
                TextButton({
                    vm.nimm(eingang, ersetzen = true)
                    container.eingang.value = emptyList()
                }, Modifier.testTag("ersetzen")) { Text(stringResource(R.string.mehrbild_ersetzen)) }
            },
            dismissButton = {
                TextButton({ container.eingang.value = emptyList() }, Modifier.testTag("ersetzen_nein")) {
                    Text(stringResource(R.string.abbrechen))
                }
            },
        )
    }

    if (neuFragen) {
        AlertDialog(
            onDismissRequest = { neuFragen = false },
            title = { Text(stringResource(R.string.mehrbild_verwerfen_titel)) },
            text = { Text(stringResource(R.string.mehrbild_verwerfen)) },
            confirmButton = {
                TextButton({
                    neuFragen = false
                    vm.nimm(emptyList(), ersetzen = true)
                }, Modifier.testTag("verwerfen")) { Text(stringResource(R.string.mehrbild_neu)) }
            },
            dismissButton = { TextButton({ neuFragen = false }) { Text(stringResource(R.string.abbrechen)) } },
        )
    }
}

@Composable
private fun Leer(galerie: () -> Unit, kamera: () -> Unit, verweigert: Boolean, unlesbar: Int, modifier: Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (unlesbar > 0) Unlesbar(unlesbar)
            Button(galerie, Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("galerie")) {
                Text(stringResource(R.string.mehrbild_galerie))
            }
            OutlinedButton(kamera, Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("kamera")) {
                Text(stringResource(R.string.bild_kamera))
            }
            if (verweigert) KameraHinweis()
        }
    }
}

@Composable
private fun Unlesbar(anzahl: Int) {
    Text(pluralStringResource(R.plurals.mehrbild_unlesbar, anzahl, anzahl), color = MaterialTheme.colorScheme.error)
}

@Composable
private fun Uebersicht(
    z: MehrbildZustand,
    vm: MehrbildViewModel,
    navigator: Navigator,
    modifier: Modifier,
    onErgaenzen: (nach: Int?) -> Unit,
    onKamera: () -> Unit,
    kameraVerweigert: Boolean,
) {
    val ergebnis = z.ergebnis
    var wahl by remember { mutableStateOf<Uebergang?>(null) }
    // Abschnitte ohne Züge, deren Zugrecht nur angenommen ist: erste Stellung des Abschnitts.
    val zugrechtFragen: Set<Int> = remember(ergebnis) {
        if (ergebnis == null) emptySet() else {
            val anfaenge = ergebnis.stellungen.indices
                .filter { it == 0 || ergebnis.uebergaenge[it - 1] !is Uebergang.Klar }
                .map { ergebnis.stellungen[it].id }
            anfaenge.filterIndexed { i, _ -> ergebnis.zugrechtAngenommen.getOrNull(i) == true }.toSet()
        }
    }

    LazyColumn(
        modifier.fillMaxSize().testTag("uebersicht"),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "hinweise") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (z.unlesbar > 0) Unlesbar(z.unlesbar)
                if (z.zuViele > 0) {
                    Hinweis(pluralStringResource(R.plurals.mehrbild_zu_viele, z.zuViele, z.zuViele, MAX_BILDER), "zu_viele")
                }
                if (z.manuell) {
                    OutlinedButton(vm::automatischSortieren, Modifier.testTag("sortieren")) {
                        Text(stringResource(R.string.mehrbild_sortieren))
                    }
                }
                if (z.rechnet) Text(stringResource(R.string.mehrbild_rechnet), style = MaterialTheme.typography.bodyMedium)
                if (ergebnis != null) {
                    if (ergebnis.umsortiert) Hinweis(stringResource(R.string.mehrbild_umsortiert), "umsortiert")
                    if (ergebnis.wiederholungZusammengefasst) Hinweis(stringResource(R.string.mehrbild_wiederholung), "wiederholung")
                    if (ergebnis.ignorierteAuswahl.isNotEmpty()) Hinweis(stringResource(R.string.mehrbild_auswahl_ungueltig), "ignoriert")
                }
                if (z.offen > 0) {
                    Hinweis(pluralStringResource(R.plurals.mehrbild_ungelesen, z.offen, z.offen), "ungelesen")
                    OutlinedButton(vm::fortsetzen, Modifier.testTag("fortsetzen")) {
                        Text(stringResource(R.string.mehrbild_fortsetzen))
                    }
                }
            }
        }
        items(z.folge, key = { it.first() }) { gruppe ->
            val index = z.folge.indexOf(gruppe)
            val eintrag = z.eintrag(gruppe.first()) ?: return@items
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Stellungskarte(
                    eintrag, vm, index, gruppe, z.folge.size,
                    zugrechtFragen = eintrag.id in zugrechtFragen && eintrag.zugrecht == null,
                )
                val naechste = z.folge.getOrNull(index + 1)?.first()
                val uebergang = ergebnis?.uebergaenge?.firstOrNull { it.paar.von == gruppe.first() && it.paar.nach == naechste }
                if (uebergang != null) {
                    Uebergangszeile(uebergang, z, { wahl = uebergang }, vm, { onErgaenzen(gruppe.last()) })
                }
            }
        }
        if (z.unbenutzt.isNotEmpty() && !z.rechnet) {
            item(key = "unbenutzt") {
                Text(
                    stringResource(R.string.mehrbild_nicht_verwendet), Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            items(z.unbenutzt, key = { "x${it.id}" }) { UnbenutztKarte(it, vm) }
        }
        item(key = "abschluss") {
            Abschluss(z, vm, navigator, { onErgaenzen(null) }, onKamera)
            if (kameraVerweigert) KameraHinweis()
        }
    }

    wahl?.let { u ->
        val kandidaten = (u as? Uebergang.Auswahl)?.kandidaten ?: return@let
        Zugwahl(z.eintrag(u.paar.von), kandidaten, u.gekuerzt, { wahl = null }) {
            vm.waehle(u.paar, it.uci)
            wahl = null
        }
    }
}

@Composable
private fun Hinweis(text: String, tag: String) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth().testTag("hinweis_$tag"),
    ) { Text(text, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium) }
}

@Composable
private fun Vorschau(eintrag: BildEintrag, vm: MehrbildViewModel, onClick: () -> Unit) {
    Row(Modifier.clickable(onClick = onClick), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val bild = rememberBild(vm.sitzung.bild(eintrag), 240)
        Box(Modifier.size(88.dp)) {
            bild?.let {
                Image(it.asImageBitmap(), stringResource(R.string.mehrbild_miniatur), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        }
        // Das kleine Brett ist nur Ansicht; für TalkBack genügt der Knopf „Korrigieren“.
        Box(Modifier.size(88.dp).clearAndSetSemantics {}) {
            Schachbrett(eintrag.platzierung, gedreht = eintrag.drehung == 180)
        }
    }
}

@Composable
private fun Stellungskarte(
    eintrag: BildEintrag,
    vm: MehrbildViewModel,
    index: Int,
    gruppe: List<Int>,
    anzahl: Int,
    zugrechtFragen: Boolean,
) {
    val id = gruppe.first()
    var hoehe by remember { mutableIntStateOf(1) }
    var weg by remember { mutableFloatStateOf(0f) }
    val verschiebe by rememberUpdatedState(vm::verschiebe)
    Card(
        Modifier.fillMaxWidth().onSizeChanged { hoehe = it.height }.testTag("stellung_$index"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).testTag("griff_$index").pointerInput(id) {
                        detectDragGestures(onDragEnd = { weg = 0f }, onDragCancel = { weg = 0f }) { aenderung, d ->
                            aenderung.consume()
                            weg += d.y
                            val schritte = (weg / hoehe).roundToInt()
                            if (schritte != 0) {
                                weg -= schritte * hoehe
                                repeat(kotlin.math.abs(schritte)) { verschiebe(id, if (schritte > 0) 1 else -1) }
                            }
                        }
                    },
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(R.drawable.ic_bild_griff), stringResource(R.string.mehrbild_ziehen)) }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.mehrbild_stellung, index + 1), style = MaterialTheme.typography.titleSmall)
                    val zusatz = buildList {
                        if (gruppe.size > 1) add(pluralStringResource(R.plurals.mehrbild_gleiche, gruppe.size, gruppe.size))
                        if (eintrag.unsicher.isNotEmpty()) add(stringResource(R.string.mehrbild_pruefen))
                        else if (Meldung.UNSICHER in eintrag.meldungen) add(stringResource(R.string.meldung_unsicher))
                    }
                    if (zusatz.isNotEmpty()) {
                        Text(zusatz.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    }
                    if (Meldung.AUSRICHTUNG_UNSICHER in eintrag.meldungen) {
                        Text(
                            stringResource(R.string.meldung_ausrichtung), Modifier.testTag("ausrichtung_$index"),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                IconKnopf(R.drawable.ic_bild_hoch, stringResource(R.string.mehrbild_hoch, index + 1), Modifier.testTag("hoch_$index"), index > 0) {
                    vm.verschiebe(id, -1)
                }
                IconKnopf(R.drawable.ic_bild_runter, stringResource(R.string.mehrbild_runter, index + 1), Modifier.testTag("runter_$index"), index < anzahl - 1) {
                    vm.verschiebe(id, 1)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.Center) {
                Vorschau(eintrag, vm) { vm.bearbeite(eintrag.id) }
                Column {
                    TextButton({ vm.bearbeite(eintrag.id) }, Modifier.testTag("korrigieren_$index")) {
                        Text(stringResource(R.string.mehrbild_korrigieren))
                    }
                    TextButton({ vm.entferne(gruppe) }, Modifier.testTag("entfernen_$index")) {
                        Text(
                            if (gruppe.size > 1) stringResource(R.string.mehrbild_entfernen_alle, gruppe.size)
                            else stringResource(R.string.mehrbild_entfernen),
                        )
                    }
                }
            }
            if (zugrechtFragen) {
                Text(stringResource(R.string.mehrbild_wer_zieht), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((seite, text) in listOf(Side.WHITE to R.string.zug_weiss, Side.BLACK to R.string.zug_schwarz)) {
                        FilterChip(false, { vm.setzeZugrecht(gruppe, seite) }, { Text(stringResource(text)) },
                            modifier = Modifier.testTag("zieht_${seite.name}"))
                    }
                }
            }
        }
    }
}

@Composable
private fun UnbenutztKarte(eintrag: BildEintrag, vm: MehrbildViewModel) {
    Card(Modifier.fillMaxWidth().testTag("unbenutzt_${eintrag.id}")) {
        Column(Modifier.padding(8.dp)) {
            Text(
                stringResource(
                    when (eintrag.status) {
                        Bildstatus.OFFEN -> R.string.mehrbild_nicht_gelesen
                        Bildstatus.KEIN_BRETT -> R.string.meldung_kein_brett
                        Bildstatus.FEHLER -> R.string.meldung_fehler
                        Bildstatus.FERTIG -> R.string.mehrbild_stellung_ungueltig
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Vorschau(eintrag, vm) { vm.bearbeite(eintrag.id) }
                Column {
                    TextButton({ vm.bearbeite(eintrag.id) }) { Text(stringResource(R.string.mehrbild_korrigieren)) }
                    TextButton({ vm.entferne(listOf(eintrag.id)) }) { Text(stringResource(R.string.mehrbild_entfernen)) }
                }
            }
        }
    }
}

private fun zugText(k: Kandidat) = k.san.joinToString(" ") { Zuege.sanDeutsch(it) }

@Composable
private fun Uebergangszeile(
    u: Uebergang,
    z: MehrbildZustand,
    onWaehlen: () -> Unit,
    vm: MehrbildViewModel,
    onErgaenzen: () -> Unit,
) {
    val tag = "uebergang_${u.paar.von}_${u.paar.nach}"
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag(tag)) {
        when (u) {
            is Uebergang.Klar -> FlowRow(verticalArrangement = Arrangement.Center) {
                Text(
                    stringResource(if (u.vomNutzer) R.string.mehrbild_zug_gewaehlt else R.string.mehrbild_zug, zugText(u.kandidat)),
                    Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.titleMedium,
                )
                if (u.vomNutzer && u.paar in z.auswahl) {
                    TextButton({ vm.waehle(u.paar, null) }) { Text(stringResource(R.string.mehrbild_aendern)) }
                }
            }
            is Uebergang.Auswahl -> {
                Text(pluralStringResource(R.plurals.mehrbild_moeglich, u.kandidaten.size, u.kandidaten.size))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onWaehlen, Modifier.testTag("waehlen")) { Text(stringResource(R.string.mehrbild_waehlen)) }
                    OutlinedButton(onErgaenzen) { Text(stringResource(R.string.mehrbild_ergaenzen)) }
                }
            }
            is Uebergang.Luecke -> {
                Text(stringResource(R.string.mehrbild_luecke), color = MaterialTheme.colorScheme.error)
                OutlinedButton(onErgaenzen, Modifier.testTag("ergaenzen")) { Text(stringResource(R.string.mehrbild_ergaenzen)) }
            }
        }
    }
}

/** Kandidaten mit Vorschau: Ausgangsstellung mit den Zügen als nummerierte Pfeile. */
@Composable
private fun Zugwahl(
    von: BildEintrag?,
    kandidaten: List<Kandidat>,
    gekuerzt: Boolean,
    onZu: () -> Unit,
    onWahl: (Kandidat) -> Unit,
) {
    // Bei mehreren Möglichkeiten zählt erst eine angetippte Wahl.
    var index by rememberSaveable { mutableIntStateOf(if (kandidaten.size > 1) -1 else 0) }
    val k = kandidaten.getOrNull(index)
    AlertDialog(
        onDismissRequest = onZu,
        title = { Text(stringResource(R.string.mehrbild_waehlen)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Schachbrett(
                    von?.platzierung.orEmpty(), Modifier.widthIn(max = 280.dp).fillMaxWidth(),
                    gedreht = von?.drehung == 180,
                    pfeile = k?.zuege.orEmpty().mapIndexed { i, zug ->
                        Brettpfeil(zug.from, zug.to, if (i == 0) PfeilArt.HAUPT else PfeilArt.FOLGE, (i + 1).takeIf { k!!.zuege.size > 1 })
                    },
                )
                if (gekuerzt) Text(stringResource(R.string.mehrbild_gekuerzt), style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    kandidaten.forEachIndexed { i, c ->
                        FilterChip(i == index, { index = i }, { Text(zugText(c)) }, modifier = Modifier.testTag("kandidat_$i"))
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ k?.let(onWahl) }, Modifier.testTag("kandidat_ok"), enabled = k != null) { Text(stringResource(R.string.uebernehmen)) }
        },
        dismissButton = { TextButton(onZu) { Text(stringResource(R.string.abbrechen)) } },
    )
}

@Composable
private fun Abschluss(
    z: MehrbildZustand,
    vm: MehrbildViewModel,
    navigator: Navigator,
    onErgaenzen: () -> Unit,
    onKamera: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val alsDatei = pgnAlsDatei()
    val titel = stringResource(R.string.mehrbild_titel, DateFormat.getDateInstance(DateFormat.MEDIUM, androidx.compose.ui.platform.LocalConfiguration.current.locales[0]).format(Date()))
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onErgaenzen, Modifier.testTag("hinzufuegen")) { Text(stringResource(R.string.mehrbild_hinzufuegen)) }
            OutlinedButton(onKamera) { Text(stringResource(R.string.bild_kamera)) }
        }
        if (!z.fertig) {
            val offen = z.ergebnis?.uebergaenge?.count { it !is Uebergang.Klar } ?: 0
            val text = when {
                offen > 0 -> pluralStringResource(R.plurals.mehrbild_offen, offen, offen)
                (z.ergebnis?.stellungen?.size ?: 0) < 2 -> stringResource(R.string.mehrbild_zu_wenig)
                else -> null
            }
            text?.let { Text(it, Modifier.testTag("offen"), style = MaterialTheme.typography.bodyMedium) }
        }
        if (z.partieId == null) {
            Button({ vm.speichere(titel) }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("speichern"), enabled = z.fertig) {
                Text(stringResource(R.string.mehrbild_speichern))
            }
        } else {
            Text(stringResource(R.string.mehrbild_gespeichert), Modifier.testTag("gespeichert"))
            Button({ navigator.auswertung(z.partieId) }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("auswerten")) {
                Text(stringResource(R.string.auswertung))
            }
            OutlinedButton({ navigator.partie(z.partieId) }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("analysieren")) {
                Text(stringResource(R.string.analysieren))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton({ scope.launch { vm.pgn()?.let { teilePgn(context, titel, it) } } }, Modifier.testTag("teilen")) {
                    Text(stringResource(R.string.mehrbild_pgn_teilen))
                }
                TextButton({ vm.pgn()?.let { alsDatei(titel, it) } }) { Text(stringResource(R.string.mehrbild_pgn_datei)) }
            }
        }
        Spacer(Modifier.width(1.dp))
    }
}
