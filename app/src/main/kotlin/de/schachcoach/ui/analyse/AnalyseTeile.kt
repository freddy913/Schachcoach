package de.schachcoach.ui.analyse

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.bhlangonijr.chesslib.Side
import de.schachcoach.R
import de.schachcoach.core.engine.MattErgebnis
import de.schachcoach.core.engine.Spielende
import de.schachcoach.core.engine.Wertung
import de.schachcoach.core.feedback.Einstufung
import de.schachcoach.core.feedback.Textquelle
import de.schachcoach.core.feedback.ZugBewertung
import de.schachcoach.core.schach.Spielzustand
import de.schachcoach.core.schach.Status
import de.schachcoach.core.schach.ZugbaumStand
import de.schachcoach.daten.Einstellungen
import de.schachcoach.ui.bausteine.IconKnopf
import de.schachcoach.ui.bausteine.SymbolText
import de.schachcoach.ui.theme.LocalBrettStil
import de.schachcoach.ui.theme.einstufungsFarbe
import kotlin.math.abs

/** Wertung in Worten, immer aus Sicht von Weiß bzw. mit Nennung der Seite. */
@Composable
fun wertungText(wertung: Wertung, amZug: Side): String = when (val w = ausWeissSicht(wertung, amZug)) {
    is Wertung.Cp -> {
        val urteil = when {
            w.cp > 150 -> R.string.urteil_weiss_klar
            w.cp > 40 -> R.string.urteil_weiss
            w.cp < -150 -> R.string.urteil_schwarz_klar
            w.cp < -40 -> R.string.urteil_schwarz
            else -> R.string.urteil_gleich
        }
        stringResource(R.string.wertung_zahl, bauernZahl(w.cp, LocalConfiguration.current.locales[0]), stringResource(urteil))
    }
    is Wertung.Matt ->
        if (w.in_ == 0) stringResource(R.string.wertung_matt_steht)
        else stringResource(R.string.wertung_matt, abs(w.in_), stringResource(if (w.in_ > 0) R.string.weiss else R.string.schwarz))
}

@Composable
fun statusText(s: Status): String? = when (s.zustand) {
    Spielzustand.MATT -> stringResource(if (s.amZug == Side.WHITE) R.string.ende_matt_schwarz else R.string.ende_matt_weiss)
    Spielzustand.PATT -> stringResource(R.string.ende_patt)
    Spielzustand.REMIS_MATERIAL -> stringResource(R.string.ende_material)
    Spielzustand.REMIS_50_ZUEGE -> stringResource(R.string.ende_50)
    Spielzustand.REMIS_WIEDERHOLUNG -> stringResource(R.string.ende_wiederholung)
    Spielzustand.LAEUFT -> if (s.imSchach) stringResource(R.string.schach) else null
}

/** Bewertungsbalken (heller Anteil = Weiß) mit Zahl und Stopp-Knopf. */
@Composable
fun BewertungsZeile(z: AnalyseZustand, onAbbrechen: () -> Unit, modifier: Modifier = Modifier) {
    val fen = z.stand?.aktuell?.fen ?: return
    val beste = z.bewertung?.takeIf { it.fen == fen }?.varianten?.firstOrNull()
    val status = z.status
    val beendet = status != null && status.zustand != Spielzustand.LAEUFT
    val anteil = when {
        z.matt != null -> null
        status?.zustand == Spielzustand.MATT -> if (status.amZug == Side.WHITE) 0f else 1f
        beendet -> 0.5f
        else -> beste?.let { weissAnteil(ausWeissSicht(it.wertung, fen.fenSeite)) }
    }
    val text = when {
        z.matt != null -> stringResource(if (z.sucht == Suchart.MATT) R.string.sucht_matt else R.string.matt_modus)
        beendet -> statusText(status!!).orEmpty()
        beste != null -> wertungText(beste.wertung, fen.fenSeite)
        else -> stringResource(R.string.wertung_offen)
    }
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.testTag("wertung"))
            val suche = when (z.sucht) {
                Suchart.STELLUNG -> stringResource(R.string.sucht_stellung, beste?.tiefe ?: 0)
                Suchart.BEWERTUNG -> stringResource(R.string.sucht_bewertung)
                Suchart.ENGINEZUG -> stringResource(R.string.sucht_engine)
                Suchart.HINWEIS -> stringResource(R.string.sucht_hinweis)
                Suchart.MATT -> stringResource(R.string.sucht_matt)
                null -> null
            }
            // Beim Abspielen gibt es keine laufende Bewertung; der Platz bleibt, damit nichts springt.
            Text(
                suche ?: if (z.matt != null) "" else stringResource(R.string.wertung_sicht), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("suche"),
            )
            val beschreibung = stringResource(R.string.wertung_balken, text)
            val rahmen = MaterialTheme.colorScheme.outline
            if (z.matt != null) Spacer(Modifier.height(12.dp)) else Canvas(
                Modifier.fillMaxWidth().padding(top = 4.dp).height(8.dp).clip(RoundedCornerShape(4.dp))
                    .border(1.dp, rahmen, RoundedCornerShape(4.dp)).semantics { contentDescription = beschreibung }
            ) {
                drawRect(Color(0xFF3A3A38))
                drawRect(Color(0xFFF4F1E8), Offset.Zero, Size(size.width * (anteil ?: 0.5f), size.height))
                drawRect(Color(0xFF8A8A86), Offset(size.width / 2 - 1f, 0f), Size(2f, size.height))
            }
        }
        // Platz bleibt frei, damit nichts springt.
        Box(Modifier.padding(start = 8.dp).size(48.dp)) {
            if (z.sucht != null) IconKnopf(R.drawable.ic_stopp, stringResource(R.string.suche_abbrechen), Modifier.testTag("abbrechen"), onClick = onAbbrechen)
        }
    }
}

@Composable
fun NavigationsZeile(stand: ZugbaumStand, vm: AnalyseViewModel) {
    val zurueck = stand.aktuell.elternId != null
    val vor = stand.aktuell.kinder.isNotEmpty()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        IconKnopf(R.drawable.ic_anfang, stringResource(R.string.nav_anfang), Modifier.testTag("anfang"), zurueck, vm::anfang)
        IconKnopf(R.drawable.ic_links, stringResource(R.string.nav_zurueck), Modifier.testTag("zurueck"), zurueck, vm::zurueck)
        IconKnopf(R.drawable.ic_rechts, stringResource(R.string.nav_vor), Modifier.testTag("vor"), vor, vm::vor)
        IconKnopf(R.drawable.ic_ende, stringResource(R.string.nav_ende), Modifier.testTag("ende"), vor, vm::ende)
    }
}

@Composable
fun Zugliste(stand: ZugbaumStand, onZug: (Int) -> Unit) {
    val symbole = LocalBrettStil.current.figurensymbole
    val liste = zugListe(stand)
    if (liste.isEmpty()) return
    FlowRow(Modifier.fillMaxWidth().testTag("zugliste"), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (z in liste) when (z) {
            is Zeichen.Klammer -> Box(Modifier.sizeIn(minHeight = 48.dp), contentAlignment = Alignment.Center) {
                Text(if (z.auf) "(" else ")", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            is Zeichen.Zug -> {
                val aktiv = z.id == stand.aktuellId
                Box(
                    Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (aktiv) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .clickable { onZug(z.id) }.padding(horizontal = 6.dp).testTag("zug_${z.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        (z.nummer?.plus(" ") ?: "") + anzeigeSan(z.san, symbole),
                        fontWeight = if (z.haupt) FontWeight.SemiBold else FontWeight.Normal,
                        color = when {
                            aktiv -> MaterialTheme.colorScheme.onPrimaryContainer
                            z.haupt -> MaterialTheme.colorScheme.onSurface
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

private fun symbol(e: Einstufung) = when (e) {
    Einstufung.BESTER -> "★"
    Einstufung.GUT -> "✓"
    Einstufung.UNGENAUIGKEIT -> "?!"
    Einstufung.FEHLER -> "?"
    Einstufung.PATZER -> "??"
}

@Composable
fun FeedbackKarte(b: ZugBewertung, texte: Textquelle) {
    val symbole = LocalBrettStil.current.figurensymbole
    val farbe = einstufungsFarbe(b.einstufung)
    Card(Modifier.fillMaxWidth().testTag("feedback"), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val name = texte.text(de.schachcoach.core.feedback.Aussage(b.einstufung.schluessel))
            Text(
                "${symbol(b.einstufung)}  ${zugNummerText(b.fenVor)} ${anzeigeSan(b.san, symbole)} · $name",
                style = MaterialTheme.typography.titleMedium, color = farbe, fontWeight = FontWeight.Bold,
            )
            val nachher = b.wertungNachher
            if (nachher != null) {
                // wertungNachher gilt aus Sicht der ziehenden Seite.
                Text(wertungText(nachher, b.seite), style = MaterialTheme.typography.bodySmall)
            }
            for (a in b.aussagen) Text(texte.text(a))
            b.alternative?.let { alt ->
                Text(stringResource(R.string.alternative, anzeigeSan(alt.san, symbole)), fontWeight = FontWeight.SemiBold)
                for (a in alt.warum) Text(texte.text(a))
            }
        }
    }
}

@Composable
fun HinweisKarte(z: AnalyseZustand, texte: Textquelle) {
    val hinweis = z.hinweis ?: return
    val symbole = LocalBrettStil.current.figurensymbole
    Card(Modifier.fillMaxWidth().testTag("hinweis"), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.hinweis_zug, anzeigeSan(hinweis.san, symbole)), style = MaterialTheme.typography.titleMedium)
            for (a in hinweis.begruendung) Text(texte.text(a))
        }
    }
}

@Composable
fun MattBereich(m: MattAnzeige, vm: AnalyseViewModel) {
    val symbole = LocalBrettStil.current.figurensymbole
    val amZug = m.startFen.fenSeite
    val seite = stringResource(if (amZug == Side.WHITE) R.string.weiss else R.string.schwarz)
    val gegner = stringResource(if (amZug == Side.WHITE) R.string.schwarz else R.string.weiss)
    val e = m.ergebnis
    Card(Modifier.fillMaxWidth().testTag("matt"), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Abgebrochen heißt nie „kein Matt“, auch wenn schon Teilvarianten da sind.
            val abgebrochen = e is MattErgebnis.KeinMatt && e.abgebrochen
            val titel = when {
                e == null -> stringResource(R.string.sucht_matt)
                abgebrochen -> stringResource(R.string.matt_abgebrochen)
                e is MattErgebnis.SetztMatt -> stringResource(R.string.matt_setzt, seite, e.mattIn)
                e is MattErgebnis.WirdMattgesetzt -> stringResource(R.string.matt_droht, seite, gegner, e.mattIn)
                e is MattErgebnis.KeinMatt -> stringResource(R.string.matt_keins)
                else -> stringResource(if ((e as MattErgebnis.Beendet).art == Spielende.MATT) R.string.wertung_matt_steht else R.string.ende_patt)
            }
            Text(
                titel, style = MaterialTheme.typography.titleMedium,
                color = if (e is MattErgebnis.WirdMattgesetzt) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("matt_titel"),
            )
            val folge = m.gewaehlt
            if (e is MattErgebnis.KeinMatt && !abgebrochen && folge?.wertung != null) {
                Text(stringResource(R.string.matt_beste_fortsetzung, wertungText(folge.wertung, amZug)))
            }
            if (folge != null) {
                Text(zugFolge(m.startFen, folge.sans, symbole), style = MaterialTheme.typography.bodyMedium)
                if (folge.mattIn != null && !folge.vollstaendig) Text(stringResource(R.string.matt_unvollstaendig), color = MaterialTheme.colorScheme.error)
                Text(stringResource(R.string.matt_schritt, m.schritt, folge.zuege.size), style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("matt_schritt"))
            }
            if (m.folgen.size > 1) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    m.folgen.forEachIndexed { i, f ->
                        FilterChip(
                            i == m.folge, { vm.mattFolge(i) },
                            { Text("${i + 1}. " + anzeigeSan(f.sans.first(), symbole) + (f.mattIn?.let { " · #$it" } ?: "")) },
                        )
                    }
                    FilterChip(m.alternativen, { vm.mattAlternativen(!m.alternativen) }, { Text(stringResource(R.string.matt_alternativen)) })
                }
            }
            if (folge != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    IconKnopf(R.drawable.ic_links, stringResource(R.string.matt_schritt_zurueck), Modifier.testTag("matt_zurueck"), m.schritt > 0) { vm.mattSchritt(-1) }
                    if (m.laeuft) IconKnopf(R.drawable.ic_pause, stringResource(R.string.pause), Modifier.testTag("matt_pause"), onClick = vm::mattPause)
                    else IconKnopf(R.drawable.ic_weiter, stringResource(R.string.weiter), Modifier.testTag("matt_weiter"), onClick = vm::mattWeiter)
                    IconKnopf(R.drawable.ic_rechts, stringResource(R.string.matt_schritt_vor), Modifier.testTag("matt_vor"), m.schritt < folge.zuege.size) { vm.mattSchritt(1) }
                    IconKnopf(R.drawable.ic_stopp, stringResource(R.string.stopp), Modifier.testTag("matt_stopp"), onClick = vm::mattStopp)
                }
                Button(vm::abHier, Modifier.fillMaxWidth().testTag("ab_hier")) { Text(stringResource(R.string.ab_hier)) }
            } else {
                TextButton(vm::mattStopp, Modifier.testTag("matt_schliessen")) { Text(stringResource(R.string.schliessen)) }
            }
        }
    }
}

/** Wer spielt welche Seite; bei Engine-Gegner auch die Stärke. */
@Composable
fun GegnerWahl(
    engineSeite: Side?,
    einstellungen: Einstellungen,
    onSeite: (Side?) -> Unit,
    onStaerke: (Int) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.gegner_titel), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((seite, text, tag) in listOf(
                Triple(null, R.string.gegner_beide, "beide"),
                Triple(Side.BLACK, R.string.gegner_ich_weiss, "weiss"),
                Triple(Side.WHITE, R.string.gegner_ich_schwarz, "schwarz"),
            )) {
                FilterChip(engineSeite == seite, { onSeite(seite) }, { Text(stringResource(text)) }, Modifier.testTag("gegner_$tag"))
            }
        }
        if (engineSeite != null) StaerkeWahl(einstellungen.staerke, onStaerke)
    }
}

@Composable
fun StaerkeWahl(staerke: Int, onStaerke: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val text = if (staerke >= Einstellungen.STAERKE_VOLL) stringResource(R.string.staerke_voll)
        else stringResource(R.string.staerke_stufe, staerke, Einstellungen.STAERKE_VOLL - 1)
        val weniger = stringResource(R.string.staerke_weniger)
        val mehr = stringResource(R.string.staerke_mehr)
        OutlinedButton({ onStaerke((staerke - 1).coerceAtLeast(0)) }, Modifier.size(48.dp).semantics { contentDescription = weniger }, enabled = staerke > 0, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            Text("−", Modifier.clearAndSetSemantics {})
        }
        Spacer(Modifier.width(8.dp))
        Text(text, Modifier.weight(1f).testTag("staerke"))
        OutlinedButton({ onStaerke((staerke + 1).coerceAtMost(Einstellungen.STAERKE_VOLL)) }, Modifier.size(48.dp).semantics { contentDescription = mehr }, enabled = staerke < Einstellungen.STAERKE_VOLL, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            Text("+", Modifier.clearAndSetSemantics {})
        }
    }
}

/** Knopf mit Symbol in der Aktionsreihe. */
@Composable
fun Aktion(bild: Int, text: String, tag: String, aktiv: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick, Modifier.sizeIn(minHeight = 48.dp).testTag(tag), enabled = aktiv) { SymbolText(bild, text) }
}

