package de.schachcoach.ui.analyse

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.AppContainer
import de.schachcoach.R
import de.schachcoach.ui.Navigator
import de.schachcoach.ui.bausteine.IconKnopf
import de.schachcoach.ui.bausteine.Schirm
import de.schachcoach.ui.bausteine.TextDialog
import de.schachcoach.ui.bausteine.pgnAlsDatei
import de.schachcoach.ui.bausteine.teilePgn
import de.schachcoach.ui.brett.Brettpfeil
import de.schachcoach.ui.brett.PfeilArt
import de.schachcoach.ui.brett.Schachbrett
import de.schachcoach.ui.brett.figurBild
import de.schachcoach.ui.brett.figurName
import de.schachcoach.ui.brett.figurenAus
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** So viel Platz muss unter dem Brett bleiben, damit es stehen bleibt. */
private val MINDESTHOEHE_BEREICH = 260.dp

@Composable
fun AnalyseScreen(container: AppContainer, navigator: Navigator, id: Long) {
    val vm: AnalyseViewModel = viewModel(key = "analyse$id") { AnalyseViewModel(container, createSavedStateHandle()) }
    val zustand by vm.zustand.collectAsState()
    val activity = LocalActivity.current

    // Engine nur laufen lassen, solange der Bildschirm sichtbar ist; Drehen unterbricht nicht.
    LifecycleStartEffect(vm) {
        vm.setzeSichtbar(true)
        onStopOrDispose { if (activity?.isChangingConfigurations != true) vm.setzeSichtbar(false) }
    }
    AnalyseInhalt(container, navigator, vm, zustand)
}

@Composable
fun AnalyseInhalt(container: AppContainer, navigator: Navigator, vm: AnalyseViewModel, z: AnalyseZustand) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val alsDatei = pgnAlsDatei()
    var menue by rememberSaveable { mutableStateOf(false) }
    var speichern by rememberSaveable { mutableStateOf(false) }
    val sprache = LocalConfiguration.current.locales[0]
    val standardTitel = stringResource(R.string.titel_standard, DateFormat.getDateInstance(DateFormat.MEDIUM, sprache).format(Date()))
    val titel = z.titel.ifEmpty { standardTitel }

    BackHandler(enabled = z.matt != null) { vm.mattStopp() }

    Schirm(
        z.titel.ifEmpty { stringResource(R.string.analyse) }, navigator::zurueck,
        aktionen = {
            IconKnopf(R.drawable.ic_drehen, stringResource(R.string.drehen), Modifier.testTag("drehen"), z.stand != null, vm::drehen)
            Box {
                IconKnopf(R.drawable.ic_mehr, stringResource(R.string.mehr), Modifier.testTag("menue"), z.stand != null) { menue = true }
                DropdownMenu(menue, { menue = false }) {
                    fun eintrag(text: Int, tag: String, f: () -> Unit): @Composable () -> Unit = {
                        DropdownMenuItem({ Text(stringResource(text)) }, {
                            menue = false
                            f()
                        }, Modifier.testTag(tag))
                    }
                    eintrag(R.string.speichern, "speichern") { speichern = true }()
                    eintrag(R.string.auswerten, "auswerten") { vm.auswerten(titel, navigator::auswertung) }()
                    eintrag(R.string.pgn_teilen, "pgn_teilen") { scope.launch { vm.pgn()?.let { teilePgn(context, titel, it) } } }()
                    eintrag(R.string.pgn_datei, "pgn_datei") { scope.launch { vm.pgn()?.let { alsDatei(titel, it) } } }()
                    eintrag(R.string.editor_fen_kopieren, "fen_kopieren") {
                        val ablage = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        ablage.setPrimaryClip(ClipData.newPlainText("FEN", z.fen.orEmpty()))
                    }()
                    eintrag(R.string.stellung_bearbeiten, "bearbeiten") { navigator.editor(z.fen) }()
                }
            }
        },
    ) { rand ->
        if (z.fehlt) {
            Text(stringResource(R.string.partie_fehlt), Modifier.padding(rand).padding(16.dp))
            return@Schirm
        }
        val stand = z.stand ?: return@Schirm
        val brett: @Composable (Modifier) -> Unit = { Brett(vm, z, it) }
        val bereich: @Composable (Modifier) -> Unit = {
            Bereich(container, vm, z, it.verticalScroll(rememberScrollState()))
        }

        BoxWithConstraints(Modifier.padding(rand).fillMaxSize()) {
            if (maxWidth > maxHeight) {
                Row {
                    brett(Modifier.fillMaxHeight().padding(4.dp))
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        BewertungsZeile(z, vm::abbrechen)
                        NavigationsZeile(stand, vm)
                        bereich(Modifier.weight(1f))
                    }
                }
            } else if (maxHeight - maxWidth < MINDESTHOEHE_BEREICH) {
                // Niedriger Bildschirm oder große Schrift: die ganze Seite scrollt, das Brett bleibt groß.
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    BewertungsZeile(z, vm::abbrechen, Modifier.padding(bottom = 4.dp))
                    brett(Modifier.fillMaxWidth())
                    NavigationsZeile(stand, vm)
                    Bereich(container, vm, z, Modifier)
                }
            } else {
                val grenze = maxHeight * 0.66f
                Column {
                    BewertungsZeile(z, vm::abbrechen, Modifier.padding(bottom = 4.dp))
                    Box(Modifier.fillMaxWidth().heightIn(max = grenze), contentAlignment = Alignment.Center) { brett(Modifier) }
                    NavigationsZeile(stand, vm)
                    bereich(Modifier.weight(1f))
                }
            }
        }
    }

    z.umwandlung?.let { Umwandlung(z, vm::waehleUmwandlung) }
    if (speichern) {
        TextDialog(stringResource(R.string.speichern), titel, { speichern = false }) {
            speichern = false
            vm.speichere(it)
        }
    }
}

/** Pfeile: beim Abspielen die Folge, sonst Hinweis oder bessere Alternative. */
fun pfeile(z: AnalyseZustand): List<Brettpfeil> {
    val m = z.matt
    if (m != null) {
        val folge = m.gewaehlt ?: return emptyList()
        val liste = folge.zuege.drop(m.schritt).take(if (m.alternativen) 1 else 3).mapIndexed { i, zug ->
            Brettpfeil(zug.from, zug.to, if (i == 0) PfeilArt.HAUPT else PfeilArt.FOLGE, i + 1)
        }
        if (!m.alternativen || m.schritt != 0) return liste
        return liste.map { it.copy(nummer = m.folge + 1) } + m.folgen.mapIndexedNotNull { i, f ->
            if (i == m.folge || f.zuege.first() == folge.zuege.first()) null
            else Brettpfeil(f.zuege.first().from, f.zuege.first().to, PfeilArt.NEBEN, i + 1)
        }
    }
    z.hinweis?.let { h ->
        return listOf(Brettpfeil(feld(h.zugUci, 0), feld(h.zugUci, 2), PfeilArt.HINWEIS))
    }
    // Nur am bewerteten Zug: in späteren Stellungen wäre der Pfeil eine falsche Empfehlung.
    val alt = z.stand?.let { z.feedback[it.aktuellId] }?.alternative ?: return emptyList()
    return listOf(Brettpfeil(feld(alt.zugUci, 0), feld(alt.zugUci, 2), PfeilArt.ALTERNATIVE))
}

private fun feld(uci: String, ab: Int) = Square.valueOf(uci.substring(ab, ab + 2).uppercase())

/** Feedback zum aktuellen Zug; nach der Antwort der Engine bleibt das zum eigenen Zug stehen. */
fun gezeigtesFeedback(z: AnalyseZustand) = z.stand?.let { s ->
    z.feedback[s.aktuellId] ?: s.aktuell.elternId?.takeIf { z.engineSeite != null && s.aktuell.fen.fenSeite != z.engineSeite }
        ?.let { z.feedback[it] }
}

@Composable
private fun Brett(vm: AnalyseViewModel, z: AnalyseZustand, modifier: Modifier) {
    val stand = z.stand ?: return
    val fen = z.fen ?: return
    val m = z.matt
    val letzter = when {
        m == null -> stand.aktuell.zug
        m.schritt > 0 -> m.gewaehlt?.zuege?.getOrNull(m.schritt - 1)
        else -> stand.knoten[m.startId]?.zug
    }
    val schach = if (z.status?.imSchach == true) {
        val koenig = if (fen.fenSeite == Side.WHITE) Piece.WHITE_KING else Piece.BLACK_KING
        figurenAus(fen).entries.firstOrNull { it.value == koenig }?.key
    } else null
    Schachbrett(
        fen, modifier, gedreht = z.gedreht, ausgewaehlt = z.auswahl, ziele = z.ziele, schlagZiele = z.schlagZiele,
        letzterZug = letzter?.let { it.from to it.to }, schachFeld = schach, pfeile = pfeile(z),
        onTipp = vm::tippe, onZiehen = vm::ziehe, kannZiehen = vm::darfZiehen,
    )
}

@Composable
private fun Bereich(container: AppContainer, vm: AnalyseViewModel, z: AnalyseZustand, modifier: Modifier) {
    val stand = z.stand ?: return
    val einstellungen by container.einstellungen.werte.collectAsState()
    Column(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).testTag("bereich"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (z.engineFehler) {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.engine_fehler), Modifier.weight(1f))
                    TextButton(vm::erneutVersuchen) { Text(stringResource(R.string.erneut)) }
                }
            }
        }
        val status = z.status
        if (status != null && z.matt == null) {
            statusText(status)?.let {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth().testTag("status")) {
                    Text(it, Modifier.padding(12.dp), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        val m = z.matt
        if (m != null) {
            MattBereich(m, vm)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Aktion(R.drawable.ic_weiter, stringResource(R.string.matt_zeigen), "matt_zeigen", onClick = vm::zeigeMatt)
                Aktion(R.drawable.ic_hinweis, stringResource(R.string.hinweis), "hinweis_knopf", status?.zustand == de.schachcoach.core.schach.Spielzustand.LAEUFT && !z.engineDran, vm::hinweis)
                if (z.engineSeite != null) {
                    Aktion(R.drawable.ic_zurueck, stringResource(R.string.zuruecknehmen), "zuruecknehmen", z.kannZuruecknehmen, vm::nimmZurueck)
                    if (z.sucht != Suchart.ENGINEZUG && stand.aktuell.fen.fenSeite == z.engineSeite && status?.zustand == de.schachcoach.core.schach.Spielzustand.LAEUFT) {
                        Aktion(R.drawable.ic_weiter, stringResource(R.string.engine_ziehen), "engine_ziehen", onClick = vm::engineSollZiehen)
                    }
                }
            }
            HinweisKarte(z, container.textquelle)
            gezeigtesFeedback(z)?.let { FeedbackKarte(it, container.textquelle) }
        }
        if (!stand.istHauptvariante(stand.aktuellId)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(vm::zurHauptvariante, Modifier.testTag("hauptvariante")) { Text(stringResource(R.string.zur_hauptvariante)) }
                OutlinedButton(vm::befoerdere, Modifier.testTag("befoerdern")) { Text(stringResource(R.string.befoerdern)) }
                OutlinedButton(vm::loesche, Modifier.testTag("variante_loeschen")) { Text(stringResource(R.string.variante_loeschen)) }
            }
        }
        Zugliste(stand, vm::geheZu)
        GegnerWahl(z.engineSeite, einstellungen, vm::setzeEngineSeite) { s -> container.einstellungen.aendere { it.copy(staerke = s) } }
    }
}

@Composable
private fun Umwandlung(z: AnalyseZustand, onWahl: (PieceType?) -> Unit) {
    val weiss = z.fen?.fenSeite == Side.WHITE
    val figuren = if (weiss) {
        listOf(Piece.WHITE_QUEEN, Piece.WHITE_ROOK, Piece.WHITE_BISHOP, Piece.WHITE_KNIGHT)
    } else {
        listOf(Piece.BLACK_QUEEN, Piece.BLACK_ROOK, Piece.BLACK_BISHOP, Piece.BLACK_KNIGHT)
    }
    AlertDialog(
        onDismissRequest = { onWahl(null) },
        title = { Text(stringResource(R.string.umwandlung)) },
        text = {
            val brettfarbe = androidx.compose.ui.graphics.Color(de.schachcoach.ui.theme.LocalBrettStil.current.farbe.hell)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (f in figuren) {
                    val name = stringResource(figurName(f))
                    Surface(
                        onClick = { onWahl(f.pieceType) }, color = brettfarbe, shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.size(56.dp).testTag("umwandlung_" + f.fenSymbol),
                    ) { androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(figurBild(f)), name) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton({ onWahl(null) }) { Text(stringResource(R.string.abbrechen)) } },
    )
}
