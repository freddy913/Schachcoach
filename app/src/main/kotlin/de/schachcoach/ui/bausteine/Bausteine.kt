package de.schachcoach.ui.bausteine

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.schachcoach.R

/** Grundgerüst eines Bildschirms mit Titelzeile und sicheren Rändern (Edge-to-Edge). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Schirm(
    titel: String,
    onZurueck: (() -> Unit)?,
    aktionen: @Composable RowScope.() -> Unit = {},
    meldungen: SnackbarHostState? = null,
    inhalt: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { meldungen?.let { SnackbarHost(it) } },
        topBar = {
            TopAppBar(
                title = { Text(titel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { onZurueck?.let { IconKnopf(R.drawable.ic_zurueck, stringResource(R.string.zurueck), onClick = it) } },
                actions = aktionen,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        content = inhalt,
    )
}

/** Symbolknopf mit Beschreibung; Material sorgt für mindestens 48 dp Tippfläche. */
@Composable
fun IconKnopf(@DrawableRes bild: Int, beschreibung: String, modifier: Modifier = Modifier, aktiv: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick, modifier.size(48.dp), enabled = aktiv) {
        Icon(painterResource(bild), beschreibung)
    }
}

/** Beschriftung mit Symbol für Knöpfe. */
@Composable
fun SymbolText(@DrawableRes bild: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(bild), null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text)
    }
}
