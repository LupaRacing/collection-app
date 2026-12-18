package com.collection.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.collection.app.data.Activity

/**
 * Récapitulatif unique, à l'ouverture, de tout ce que les autres membres ont ajouté
 * depuis la dernière visite, regroupé par personne.
 */
@Composable
fun ArrivalsDialog(arrivals: List<Activity>, onDismiss: () -> Unit) {
    val byPerson = arrivals.groupBy { it.who }
    val total = arrivals.size
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = lib.card,
        titleContentColor = lib.ink,
        textContentColor = lib.ink,
        title = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Nouvelles acquisitions", textAlign = TextAlign.Center)
                Ornament(width = 140.dp, modifier = Modifier.padding(top = 6.dp))
                Text(
                    "$total ajout${if (total > 1) "s" else ""} depuis votre dernière visite",
                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                    color = lib.inkSoft,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                byPerson.entries.forEachIndexed { i, (who, items) ->
                    if (i > 0) HorizontalDivider(color = lib.rule.copy(alpha = 0.6f))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "$who · ${items.size}",
                            style = MaterialTheme.typography.titleMedium,
                            color = lib.gold,
                        )
                        items.forEach { a ->
                            Row {
                                Text("•  ", color = lib.gold)
                                Text(
                                    a.text.removePrefix("a ajouté").trim(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, colors = ButtonDefaults.textButtonColors(contentColor = lib.accent)) {
                Text("Parfait")
            }
        },
    )
}
