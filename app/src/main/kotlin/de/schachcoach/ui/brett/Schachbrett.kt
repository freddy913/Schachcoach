package de.schachcoach.ui.brett

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Square
import de.schachcoach.R
import de.schachcoach.ui.theme.LocalBrettStil
import kotlin.math.hypot
import kotlin.math.roundToInt

private val Auswahlfarbe = Color(0x99F2C94C)
private val LetzterZugFarbe = Color(0x66E8C547)
private val SchachFarbe = Color(0xCCD1352B)
private val ZielFarbe = Color(0x80101F1A)

fun pfeilFarbe(art: PfeilArt): Color = when (art) {
    PfeilArt.HAUPT -> Color(0xDD146C4E)
    PfeilArt.FOLGE -> Color(0x88146C4E)
    PfeilArt.NEBEN -> Color(0x88555F8A)
    PfeilArt.HINWEIS -> Color(0xDD1F5FA8)
    // Die Alternative ist der bessere Zug: Farbe wie „bester Zug“, nicht Warnrot.
    PfeilArt.ALTERNATIVE -> Color(0xDD1E6B3A)
}

/**
 * Das Schachbrett. Quadratisch, so groß wie der verfügbare Platz.
 *
 * @param platzierung FEN oder nur das Platzierungsfeld; darf regelwidrig sein
 * @param ziele legale Zielfelder der Auswahl: Punkt auf leerem Feld, Ring bei Schlagzug
 * @param schlagZiele Zielfelder, die trotz leeren Feldes schlagen (en passant)
 * @param markierungen zusätzliche Feldfarben, z. B. unsichere Felder
 * @param onTipp Feld angetippt (auch über TalkBack)
 * @param onZiehen Figur gezogen; Ziel null = außerhalb des Bretts losgelassen
 * @param kannZiehen welche Figuren sich ziehen lassen
 */
@Composable
fun Schachbrett(
    platzierung: String,
    modifier: Modifier = Modifier,
    gedreht: Boolean = false,
    ausgewaehlt: Square? = null,
    ziele: Set<Square> = emptySet(),
    schlagZiele: Set<Square> = emptySet(),
    letzterZug: Pair<Square, Square>? = null,
    schachFeld: Square? = null,
    pfeile: List<Brettpfeil> = emptyList(),
    markierungen: Map<Square, Color> = emptyMap(),
    onTipp: ((Square) -> Unit)? = null,
    onZiehen: ((Square, Square?) -> Unit)? = null,
    kannZiehen: (Square) -> Boolean = { true },
) {
    // Ein Brett wird nie gespiegelt: a1 liegt auch bei RTL-Sprachen links.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BrettInhalt(platzierung, modifier, gedreht, ausgewaehlt, ziele, schlagZiele, letzterZug, schachFeld, pfeile, markierungen, onTipp, onZiehen, kannZiehen)
    }
}

@Composable
private fun BrettInhalt(
    platzierung: String,
    modifier: Modifier,
    gedreht: Boolean,
    ausgewaehlt: Square?,
    ziele: Set<Square>,
    schlagZiele: Set<Square>,
    letzterZug: Pair<Square, Square>?,
    schachFeld: Square?,
    pfeile: List<Brettpfeil>,
    markierungen: Map<Square, Color>,
    onTipp: ((Square) -> Unit)?,
    onZiehen: ((Square, Square?) -> Unit)?,
    kannZiehen: (Square) -> Boolean,
) {
    val stil = LocalBrettStil.current
    val figuren = remember(platzierung) { figurenAus(platzierung) }
    val hell = Color(stil.farbe.hell)
    val dunkel = Color(stil.farbe.dunkel)

    // Animation: Unterschied zur zuletzt gezeigten Stellung. Ein gezogener Zug wird nicht noch einmal animiert.
    val verlauf = remember { Verlauf() }
    val laufend = remember(figuren) {
        val b = bewegungen(verlauf.figuren ?: figuren, figuren)
        verlauf.figuren = figuren
        val gezogen = verlauf.gezogen
        verlauf.gezogen = null
        b.filterNot { it.von == gezogen?.first && it.nach == gezogen.second }
    }
    val fortschritt = remember(figuren) { Animatable(if (laufend.isEmpty()) 1f else 0f) }
    androidx.compose.runtime.LaunchedEffect(fortschritt) { fortschritt.animateTo(1f, tween(ANIMATION_MS)) }

    var zugVon by remember { mutableStateOf<Square?>(null) }
    var zugPos by remember { mutableStateOf(Offset.Zero) }

    val tipp by rememberUpdatedState(onTipp)
    val ziehen by rememberUpdatedState(onZiehen)
    val darf by rememberUpdatedState(kannZiehen)
    val aktuelleFiguren by rememberUpdatedState(figuren)

    val messer = rememberTextMeasurer()

    BoxWithConstraints(modifier.aspectRatio(1f).testTag("brett")) {
        val seite = minOf(constraints.maxWidth, constraints.maxHeight).toFloat()
        val f = seite / 8f
        val fdp = with(LocalDensity.current) { f.toDp() }
        val schriftGroesse = with(LocalDensity.current) { (f * 0.2f).toSp() }

        Box(
            Modifier.size(with(LocalDensity.current) { seite.toDp() }).pointerInput(gedreht, f) {
                fun feldBei(o: Offset): Square? {
                    if (o.x < 0 || o.y < 0 || o.x >= f * 8 || o.y >= f * 8) return null
                    return feldAnzeige((o.x / f).toInt(), (o.y / f).toInt(), gedreht)
                }
                awaitEachGesture {
                    val runter = awaitFirstDown()
                    val start = feldBei(runter.position) ?: return@awaitEachGesture
                    val ziehbar = ziehen != null && aktuelleFiguren[start] != null && darf(start)
                    var zieht = false
                    var weg = 0f
                    while (true) {
                        val ereignis = awaitPointerEvent()
                        val p = ereignis.changes.firstOrNull { it.id == runter.id } ?: break
                        weg += p.positionChange().let { hypot(it.x, it.y) }
                        if (!zieht && ziehbar && weg > viewConfiguration.touchSlop) {
                            zieht = true
                            zugVon = start
                        }
                        if (zieht) {
                            zugPos = p.position
                            p.consume()
                        }
                        if (!p.pressed) {
                            val ende = feldBei(p.position)
                            if (zieht) {
                                if (ende != start) {
                                    if (ende != null) verlauf.gezogen = start to ende
                                    ziehen?.invoke(start, ende)
                                }
                            } else if (weg <= viewConfiguration.touchSlop && !p.isConsumed) {
                                p.consume()
                                tipp?.invoke(start)
                            }
                            break
                        }
                        if (!zieht && p.isConsumed) break
                    }
                    zugVon = null
                }
            },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                for (zeile in 0..7) for (spalte in 0..7) {
                    val feld = feldAnzeige(spalte, zeile, gedreht)
                    val o = Offset(spalte * f, zeile * f)
                    val g = Size(f, f)
                    val istHell = (spalte + zeile) % 2 == 0
                    drawRect(if (istHell) hell else dunkel, o, g)
                    if (letzterZug != null && (feld == letzterZug.first || feld == letzterZug.second)) drawRect(LetzterZugFarbe, o, g)
                    markierungen[feld]?.let {
                        drawRect(it, o, g)
                        // Rahmen, damit die Markierung nicht nur an der Farbe hängt
                        drawRect(it.copy(alpha = 1f), o + Offset(f * 0.04f, f * 0.04f), Size(f * 0.92f, f * 0.92f), style = Stroke(f * 0.08f))
                    }
                    if (feld == ausgewaehlt) drawRect(Auswahlfarbe, o, g)
                    if (feld == schachFeld) {
                        drawCircle(SchachFarbe, f * 0.48f, o + Offset(f / 2, f / 2))
                    }
                    if (stil.koordinaten) {
                        val schrift = TextStyle(color = if (istHell) dunkel.abdunkeln() else Color.White, fontSize = schriftGroesse, fontWeight = FontWeight.Bold)
                        if (zeile == 7) {
                            val t = messer.measure(('a' + feld.linie).toString(), schrift)
                            drawText(t, topLeft = o + Offset(f - t.size.width - f * 0.04f, f - t.size.height))
                        }
                        if (spalte == 0) {
                            val t = messer.measure((feld.reihe + 1).toString(), schrift)
                            drawText(t, topLeft = o + Offset(f * 0.04f, 0f))
                        }
                    }
                }
            }

            // Figuren
            val bewegt = if (fortschritt.value < 1f) laufend.associateBy { it.nach } else emptyMap()
            for ((feld, figur) in figuren) key(feld, figur) {
                if (feld != zugVon) {
                    val (s, z) = feld.anzeige(gedreht)
                    val von = bewegt[feld]?.von?.anzeige(gedreht)
                    Image(
                        painterResource(figurBild(figur)), null,
                        Modifier.offset {
                            val t = fortschritt.value
                            val x = if (von != null) von.first + (s - von.first) * t else s.toFloat()
                            val y = if (von != null) von.second + (z - von.second) * t else z.toFloat()
                            IntOffset((x * f).roundToInt(), (y * f).roundToInt())
                        }.size(fdp),
                    )
                }
            }

            // Zielpunkte und Pfeile über den Figuren
            Canvas(Modifier.fillMaxSize()) {
                for (ziel in ziele) {
                    val (s, z) = ziel.anzeige(gedreht)
                    val mitte = Offset((s + 0.5f) * f, (z + 0.5f) * f)
                    if (figuren[ziel] != null || ziel in schlagZiele) {
                        drawCircle(ZielFarbe, f * 0.45f, mitte, style = Stroke(f * 0.09f))
                    } else {
                        drawCircle(ZielFarbe, f * 0.16f, mitte)
                    }
                }
                pfeile.asReversed().forEach { zeichnePfeil(it, f, gedreht) }
                for (p in pfeile) {
                    val nummer = p.nummer ?: continue
                    val (s, z) = p.nach.anzeige(gedreht)
                    val mitte = Offset((s + 0.78f) * f, (z + 0.22f) * f)
                    drawCircle(pfeilFarbe(p.art).copy(alpha = 1f), f * 0.18f, mitte)
                    val t = messer.measure(nummer.toString(), TextStyle(color = Color.White, fontSize = schriftGroesse, fontWeight = FontWeight.Bold))
                    drawText(t, topLeft = mitte - Offset(t.size.width / 2f, t.size.height / 2f))
                }
            }

            // Figur am Finger
            zugVon?.let { von ->
                figuren[von]?.let { figur ->
                    Image(
                        painterResource(figurBild(figur)), null,
                        Modifier.offset { IntOffset((zugPos.x - f * 0.7f).roundToInt(), (zugPos.y - f * 1.1f).roundToInt()) }
                            .size(fdp * 1.4f),
                    )
                }
            }

            // Beschreibungen für TalkBack und Tests, ein Knoten je Feld
            for (zeile in 0..7) for (spalte in 0..7) {
                val feld = feldAnzeige(spalte, zeile, gedreht)
                FeldSemantik(
                    feld, figuren[feld], feld == ausgewaehlt, feld in ziele, feld in markierungen, feld == schachFeld,
                    onTipp?.let { { it(feld) } },
                    Modifier.offset { IntOffset((spalte * f).roundToInt(), (zeile * f).roundToInt()) }.size(fdp),
                )
            }
        }
    }
}

@Composable
private fun FeldSemantik(
    feld: Square,
    figur: Piece?,
    gewaehlt: Boolean,
    ziel: Boolean,
    markiert: Boolean,
    schach: Boolean,
    onTipp: (() -> Unit)?,
    modifier: Modifier,
) {
    val teile = mutableListOf(feld.name.lowercase(), stringResource(figur?.let(::figurName) ?: R.string.feld_leer))
    if (ziel) teile += stringResource(R.string.feld_ziel)
    if (schach) teile += stringResource(R.string.feld_schach)
    if (markiert) teile += stringResource(R.string.feld_markiert)
    val text = teile.joinToString(", ")
    Box(
        modifier.testTag("feld_" + feld.name.lowercase()).semantics {
            contentDescription = text
            selected = gewaehlt
            if (onTipp != null) onClick { onTipp(); true }
        },
    )
}

private class Verlauf {
    var figuren: Map<Square, Piece>? = null
    var gezogen: Pair<Square, Square>? = null
}

private fun Color.abdunkeln() = Color(red * 0.55f, green * 0.55f, blue * 0.55f, alpha)

private fun DrawScope.zeichnePfeil(p: Brettpfeil, f: Float, gedreht: Boolean) {
    val (vs, vz) = p.von.anzeige(gedreht)
    val (ns, nz) = p.nach.anzeige(gedreht)
    val von = Offset((vs + 0.5f) * f, (vz + 0.5f) * f)
    val nach = Offset((ns + 0.5f) * f, (nz + 0.5f) * f)
    val d = nach - von
    val laenge = hypot(d.x, d.y)
    if (laenge == 0f) return
    val r = Offset(d.x / laenge, d.y / laenge)
    val quer = Offset(-r.y, r.x)
    val breit = f * when (p.art) {
        PfeilArt.HAUPT, PfeilArt.HINWEIS -> 0.18f
        PfeilArt.ALTERNATIVE -> 0.15f
        PfeilArt.FOLGE, PfeilArt.NEBEN -> 0.10f
    }
    val kopf = breit * 2.3f
    val fuss = nach - r * kopf
    val farbe = pfeilFarbe(p.art)
    drawLine(farbe, von + r * (f * 0.2f), fuss, breit, StrokeCap.Butt)
    drawPath(
        Path().apply {
            moveTo(nach.x, nach.y)
            val a = fuss + quer * (kopf * 0.65f)
            val b = fuss - quer * (kopf * 0.65f)
            lineTo(a.x, a.y)
            lineTo(b.x, b.y)
            close()
        },
        farbe,
    )
}

const val ANIMATION_MS = 220
