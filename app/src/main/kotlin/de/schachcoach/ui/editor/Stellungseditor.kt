package de.schachcoach.ui.editor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.R
import de.schachcoach.core.schach.FenErgebnis
import de.schachcoach.core.schach.FenPruefer
import de.schachcoach.core.schach.Rochade
import de.schachcoach.core.schach.StellungsFehler
import de.schachcoach.core.schach.Stellungsentwurf
import de.schachcoach.ui.brett.Schachbrett
import de.schachcoach.ui.brett.figurBild
import de.schachcoach.ui.brett.figurName

/** Farbe für unsichere Felder der Bilderkennung. */
val UnsicherFarbe = Color(0x80E0562B)

private val OHNE_ZAEHLER = 0 to 1

/** Halbzug- und Zugzähler einer FEN; fehlende oder unsinnige Angaben werden zu 0 und 1. */
fun fenZaehler(fen: String): Pair<Int, Int> {
    val teile = fen.trim().split(Regex("""\s+"""))
    return (teile.getOrNull(4)?.toIntOrNull()?.coerceAtLeast(0) ?: 0) to (teile.getOrNull(5)?.toIntOrNull()?.coerceAtLeast(1) ?: 1)
}

private const val SCHIEBEN = "SCHIEBEN"
private const val RADIERER = "RADIERER"

@StringRes
fun fehlerText(f: StellungsFehler): Int = when (f) {
    StellungsFehler.SYNTAX -> R.string.fehler_syntax
    StellungsFehler.WEISSER_KOENIG_FEHLT -> R.string.fehler_weisser_koenig
    StellungsFehler.SCHWARZER_KOENIG_FEHLT -> R.string.fehler_schwarzer_koenig
    StellungsFehler.ZU_VIELE_KOENIGE -> R.string.fehler_koenige
    StellungsFehler.BAUER_AUF_GRUNDREIHE -> R.string.fehler_bauer_grundreihe
    StellungsFehler.ZU_VIELE_FIGUREN -> R.string.fehler_figuren
    StellungsFehler.GEGNER_STEHT_IM_SCHACH -> R.string.fehler_gegner_schach
    StellungsFehler.ROCHADE_UNMOEGLICH -> R.string.fehler_rochade
    StellungsFehler.EN_PASSANT_UNMOEGLICH -> R.string.fehler_en_passant
    StellungsFehler.SPIEL_BEENDET -> R.string.fehler_beendet
}

/**
 * Wiederverwendbarer Stellungseditor: Brett, Figurenpalette, Zugrecht, Rochade, en passant, FEN.
 * Der Zustand liegt beim Aufrufer.
 *
 * @param unsicher farbig markierte Felder; [onFeldBearbeitet] meldet jedes vom Nutzer geänderte
 *   oder bestätigte Feld, damit der Aufrufer die Markierung entfernen kann
 * @param kopf Inhalt über den Werkzeugen (z. B. Meldungen der Erkennung)
 * @param aktionen Inhalt darunter, meist der Knopf zum Weitermachen; die Stellungsprüfung steht darüber
 */
@Composable
fun Stellungseditor(
    entwurf: Stellungsentwurf,
    onEntwurf: (Stellungsentwurf) -> Unit,
    gedreht: Boolean,
    onDrehen: () -> Unit,
    modifier: Modifier = Modifier,
    unsicher: Set<Square> = emptySet(),
    onFeldBearbeitet: (Square) -> Unit = {},
    kopf: @Composable () -> Unit = {},
    aktionen: @Composable () -> Unit = {},
    zeigeZugrecht: Boolean = true,
    zeigeRechte: Boolean = true,
    /** Nebeneinander statt untereinander; ohne Angabe nach dem verfügbaren Platz. */
    quer: Boolean? = null,
    /** Halbzug- und Zugzähler für „FEN kopieren“; [onZaehler] meldet Änderungen. */
    zaehler: Pair<Int, Int> = OHNE_ZAEHLER,
    onZaehler: (Pair<Int, Int>) -> Unit = {},
) {
    var werkzeug by rememberSaveable { mutableStateOf(SCHIEBEN) }
    var auswahl by rememberSaveable { mutableStateOf<Square?>(null) }

    // Die Brett-Gesten halten die Rückrufe fest; deshalb wird immer der neueste Entwurf gelesen.
    val neuester by rememberUpdatedState(entwurf)
    // Eine Änderung von Hand macht die Zähler aus der FEN ungültig.
    val vonHand: (Stellungsentwurf) -> Unit = {
        onZaehler(OHNE_ZAEHLER)
        onEntwurf(it)
    }

    fun verschiebe(von: Square, nach: Square?) {
        val entwurf = neuester
        val figur = entwurf.felder[von] ?: return
        val ohne = entwurf.entferne(von)
        vonHand(if (nach == null) ohne else ohne.setze(nach, figur))
        onFeldBearbeitet(von)
        nach?.let(onFeldBearbeitet)
    }

    fun tipp(feld: Square) {
        val entwurf = neuester
        when (werkzeug) {
            SCHIEBEN -> {
                val von = auswahl
                when {
                    von == null -> if (entwurf.felder[feld] != null) auswahl = feld else onFeldBearbeitet(feld)
                    von == feld -> {
                        auswahl = null
                        onFeldBearbeitet(feld)
                    }
                    else -> {
                        auswahl = null
                        verschiebe(von, feld)
                    }
                }
            }
            RADIERER -> {
                vonHand(entwurf.entferne(feld))
                onFeldBearbeitet(feld)
            }
            else -> {
                val figur = Piece.valueOf(werkzeug)
                vonHand(if (entwurf.felder[feld] == figur) entwurf.entferne(feld) else entwurf.setze(feld, figur))
                onFeldBearbeitet(feld)
            }
        }
    }

    val brett: @Composable (Modifier) -> Unit = { m ->
        Schachbrett(
            entwurf.platzierung(), m, gedreht = gedreht, ausgewaehlt = auswahl,
            markierungen = unsicher.associateWith { UnsicherFarbe },
            onTipp = { tipp(it) }, onZiehen = { von, nach -> verschiebe(von, nach) },
        )
    }
    val werkzeuge: @Composable () -> Unit = {
        kopf()
        Palette(werkzeug) {
            werkzeug = it
            auswahl = null
        }
        val ausFen: (Stellungsentwurf, Pair<Int, Int>) -> Unit = { neu, z ->
            onEntwurf(neu)
            onZaehler(z)
        }
        Optionen(entwurf, vonHand, ausFen, zaehler, onDrehen, zeigeZugrecht, zeigeRechte) { auswahl = null }
        aktionen()
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        if (quer ?: (maxWidth > maxHeight)) {
            Row {
                brett(Modifier.fillMaxHeight().padding(8.dp))
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { werkzeuge() }
            }
        } else {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                brett(Modifier.fillMaxWidth())
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { werkzeuge() }
            }
        }
    }
}

@Composable
private fun Palette(gewaehlt: String, onWahl: (String) -> Unit) {
    val zeilen = listOf(
        listOf(Piece.WHITE_KING, Piece.WHITE_QUEEN, Piece.WHITE_ROOK, Piece.WHITE_BISHOP, Piece.WHITE_KNIGHT, Piece.WHITE_PAWN),
        listOf(Piece.BLACK_KING, Piece.BLACK_QUEEN, Piece.BLACK_ROOK, Piece.BLACK_BISHOP, Piece.BLACK_KNIGHT, Piece.BLACK_PAWN),
    )
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        for (zeile in zeilen) {
            Row(Modifier.widthIn(max = 420.dp).fillMaxWidth()) {
                for (figur in zeile) {
                    val name = stringResource(figurName(figur))
                    val an = gewaehlt == figur.name
                    Box(
                        Modifier.weight(1f).size(52.dp).padding(2.dp)
                            // Fester mittlerer Grund, damit beide Figurenfarben in hell und dunkel sichtbar sind.
                            .background(if (an) Color(0xFFF2C94C) else Color(0xFFBFB6A4), RoundedCornerShape(8.dp))
                            .selectable(an, role = Role.RadioButton) { onWahl(figur.name) }
                            .semantics { contentDescription = name }
                            .testTag("palette_" + figur.fenSymbol),
                        contentAlignment = Alignment.Center,
                    ) { Image(painterResource(figurBild(figur)), null, Modifier.fillMaxSize().padding(2.dp)) }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((wert, bild, text) in listOf(
                Triple(SCHIEBEN, R.drawable.ic_hand, R.string.editor_schieben),
                Triple(RADIERER, R.drawable.ic_radierer, R.string.editor_entfernen),
            )) {
                FilterChip(
                    gewaehlt == wert, { onWahl(wert) }, { Text(stringResource(text)) },
                    modifier = Modifier.testTag("werkzeug_$wert"),
                    leadingIcon = { Icon(painterResource(bild), null, Modifier.size(18.dp)) },
                )
            }
        }
    }
}

@Composable
private fun Optionen(
    entwurf: Stellungsentwurf,
    onEntwurf: (Stellungsentwurf) -> Unit,
    onFen: (Stellungsentwurf, Pair<Int, Int>) -> Unit,
    zaehler: Pair<Int, Int>,
    onDrehen: () -> Unit,
    zeigeZugrecht: Boolean,
    zeigeRechte: Boolean,
    onNeu: () -> Unit,
) {
    val context = LocalContext.current
    var fenDialog by rememberSaveable { mutableStateOf(false) }

    if (zeigeZugrecht) {
        Abschnitt(R.string.editor_am_zug)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((seite, text) in listOf(Side.WHITE to R.string.weiss, Side.BLACK to R.string.schwarz)) {
                FilterChip(
                    entwurf.amZug == seite, { onEntwurf(entwurf.mitZugrecht(seite)) }, { Text(stringResource(text)) },
                    modifier = Modifier.testTag("amzug_" + seite.name),
                )
            }
        }
    }

    if (zeigeRechte) {
        Abschnitt(R.string.editor_rochade)
        val moeglich = entwurf.moeglicheRochaden()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (r in Rochade.entries) {
                val text = stringResource(
                    when (r) {
                        Rochade.WEISS_KURZ -> R.string.rochade_weiss_kurz
                        Rochade.WEISS_LANG -> R.string.rochade_weiss_lang
                        Rochade.SCHWARZ_KURZ -> R.string.rochade_schwarz_kurz
                        Rochade.SCHWARZ_LANG -> R.string.rochade_schwarz_lang
                    }
                )
                val an = r in entwurf.rochade
                Row(
                    Modifier.toggleable(an, enabled = r in moeglich || an, role = Role.Checkbox) { onEntwurf(entwurf.mitRochade(r, it)) }
                        .padding(end = 4.dp).testTag("rochade_" + r.fen),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(an, null, Modifier.size(48.dp).padding(12.dp), enabled = r in moeglich || an)
                    Text(text, color = if (r in moeglich || an) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
                }
            }
        }

        val felder = entwurf.moeglicheEnPassant()
        if (felder.isNotEmpty() || entwurf.enPassant != null) {
            var offen by rememberSaveable { mutableStateOf(false) }
            Box {
                val wert = entwurf.enPassant?.name?.lowercase() ?: stringResource(R.string.editor_kein)
                OutlinedButton({ offen = true }) { Text(stringResource(R.string.editor_en_passant, wert)) }
                DropdownMenu(offen, { offen = false }) {
                    DropdownMenuItem({ Text(stringResource(R.string.editor_kein)) }, {
                        onEntwurf(entwurf.mitEnPassant(null))
                        offen = false
                    })
                    for (feld in felder) {
                        DropdownMenuItem({ Text(feld.name.lowercase()) }, {
                            onEntwurf(entwurf.mitEnPassant(feld))
                            offen = false
                        })
                    }
                }
            }
        }
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({
            onEntwurf(Stellungsentwurf.grundstellung())
            onNeu()
        }) { Text(stringResource(R.string.editor_grundstellung)) }
        OutlinedButton({
            onEntwurf(Stellungsentwurf.leer().mitZugrecht(entwurf.amZug))
            onNeu()
        }) { Text(stringResource(R.string.editor_leeren)) }
        OutlinedButton(onDrehen) { Text(stringResource(R.string.drehen)) }
        OutlinedButton({ fenDialog = true }) { Text(stringResource(R.string.editor_fen_einfuegen)) }
        OutlinedButton({
            val ablage = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            ablage.setPrimaryClip(ClipData.newPlainText("FEN", entwurf.toFen(zaehler.first, zaehler.second)))
        }) { Text(stringResource(R.string.editor_fen_kopieren)) }
    }

    val pruefung = entwurf.pruefe()
    if (pruefung is FenErgebnis.Fehler) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().testTag("stellungsfehler"),
        ) {
            Column(Modifier.padding(12.dp)) { for (g in pruefung.gruende) Text(stringResource(fehlerText(g))) }
        }
    }

    if (fenDialog) {
        FenDialog(onZu = { fenDialog = false }) { neu, z ->
            onFen(neu, z)
            onNeu()
            fenDialog = false
        }
    }
}

@Composable
private fun Abschnitt(@StringRes text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun FenDialog(onZu: () -> Unit, onFen: (Stellungsentwurf, Pair<Int, Int>) -> Unit) {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("") }
    var fehler by rememberSaveable { mutableStateOf(emptyList<StellungsFehler>()) }
    AlertDialog(
        onDismissRequest = onZu,
        title = { Text(stringResource(R.string.editor_fen_einfuegen)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    text,
                    {
                        text = it
                        fehler = emptyList()
                    },
                    Modifier.fillMaxWidth().testTag("fen_feld"), label = { Text("FEN") }, minLines = 2,
                    isError = fehler.isNotEmpty(),
                )
                for (f in fehler) Text(stringResource(fehlerText(f)), color = MaterialTheme.colorScheme.error)
                TextButton({
                    val ablage = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    ablage.primaryClip?.getItemAt(0)?.coerceToText(context)?.let {
                        text = it.toString().take(200)
                        fehler = emptyList()
                    }
                }) { Text(stringResource(R.string.aus_zwischenablage)) }
            }
        },
        confirmButton = {
            TextButton({
                when (val e = FenPruefer.pruefe(text)) {
                    is FenErgebnis.Ok -> onFen(Stellungsentwurf.vonFen(e.fen)!!, fenZaehler(e.fen))
                    // Unfertige oder beendete Stellungen dürfen zum Weiterbearbeiten geladen werden.
                    is FenErgebnis.Fehler -> {
                        val entwurf = Stellungsentwurf.vonFen(text)
                        if (entwurf != null && e.gruende == listOf(StellungsFehler.SPIEL_BEENDET)) onFen(entwurf, fenZaehler(text))
                        else fehler = e.gruende
                    }
                }
            }, modifier = Modifier.testTag("fen_ok")) { Text(stringResource(R.string.uebernehmen)) }
        },
        dismissButton = { TextButton(onZu) { Text(stringResource(R.string.abbrechen)) } },
    )
}
