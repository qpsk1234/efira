package com.efira.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.efira.app.R
import com.efira.app.core.Settings
import com.efira.app.modem.DetectKind
import com.efira.app.modem.DetectRule
import com.efira.app.modem.Rat

/** Detection filter rules: list with enable switches, and an editor dialog per rule. */
@Composable
internal fun DetectSettingsGroup(services: com.efira.app.EfiraApp.Services) {
    val settings = services.settings
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { com.efira.app.modem.DetectHistory.load(context) }
    val history by com.efira.app.modem.DetectHistory.records.collectAsStateWithLifecycle()
    val rules by settings.detectFilters.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<DetectRule?>(null) }
    var adding by remember { mutableStateOf(false) }

    SettingsGroup(stringResource(R.string.detect_group)) {
        StackedRow(stringResource(R.string.detect_group), plain(stringResource(R.string.detect_hint))) {
            SetButton(stringResource(R.string.detect_add), { adding = true }, Modifier.fillMaxWidth())
        }
        if (rules.isEmpty()) {
            StackedRow(stringResource(R.string.detect_empty), null) {}
        }
        for (rule in rules) {
            SettingsRow(
                rule.name.ifEmpty { rule.summary() }, plain(rule.summary()),
                onClick = { editing = rule },
                trailing = {
                    SetButton(stringResource(R.string.detect_edit), { editing = rule }, size = BtnSize.SM)
                    AppSwitch(rule.enabled, onToggle = {
                        settings.detectFilters.set(rules.map { if (it.id == rule.id) it.copy(enabled = !rule.enabled) else it })
                    })
                },
            )
        }
    }

    if (history.isNotEmpty()) {
        SettingsGroup(stringResource(R.string.detect_history)) {
            for (record in history.take(20)) {
                SettingsRow(
                    record.detail,
                    plain(java.text.SimpleDateFormat("MM/dd HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(record.at))),
                    onClick = {
                        services.modemPlayer.openAt(record.logPath, record.at) { failure ->
                            android.widget.Toast.makeText(context, com.efira.app.ui.modem.logFailure(context, failure), android.widget.Toast.LENGTH_LONG).show()
                        }
                    },
                )
            }
            StackedRow(stringResource(R.string.detect_history_clear), null) {
                SetButton(stringResource(R.string.detect_history_clear), { com.efira.app.modem.DetectHistory.clear(context) }, Modifier.fillMaxWidth())
            }
        }
    }

    val draft = when {
        adding -> DetectRule(id = System.currentTimeMillis(), name = "")
        else -> editing
    }
    if (draft != null) {
        DetectRuleDialog(
            initial = draft,
            isNew = adding,
            onDismiss = { adding = false; editing = null },
            onSave = { saved ->
                settings.detectFilters.set(
                    if (adding) rules + saved else rules.map { if (it.id == saved.id) saved else it },
                )
                adding = false; editing = null
            },
            onDelete = {
                settings.detectFilters.set(rules.filter { it.id != draft.id })
                adding = false; editing = null
            },
        )
    }
}

@Composable
private fun DetectRuleDialog(
    initial: DetectRule,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (DetectRule) -> Unit,
    onDelete: () -> Unit,
) {
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var slot by remember(initial.id) { mutableStateOf(initial.slot) }
    var plmn by remember(initial.id) { mutableStateOf(initial.plmn ?: "") }
    var rat by remember(initial.id) { mutableStateOf(initial.rat) }
    var band by remember(initial.id) { mutableStateOf(initial.band?.toString() ?: "") }
    var arfcnMin by remember(initial.id) { mutableStateOf(initial.arfcnMin?.toString() ?: "") }
    var arfcnMax by remember(initial.id) { mutableStateOf(initial.arfcnMax?.toString() ?: "") }
    var pci by remember(initial.id) { mutableStateOf(initial.pci?.toString() ?: "") }
    var kinds by remember(initial.id) { mutableStateOf(initial.kinds) }
    var notify by remember(initial.id) { mutableStateOf(initial.notify) }
    var cooldown by remember(initial.id) { mutableStateOf(initial.cooldownMin.toString()) }

    fun number(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it >= 0 }

    SetDialog(
        stringResource(if (isNew) R.string.detect_add else R.string.detect_edit),
        description = null,
        onDismiss = onDismiss,
        footer = {
            SetButton(
                stringResource(R.string.detect_save),
                {
                    onSave(
                        initial.copy(
                            name = name.trim(), slot = slot,
                            plmn = plmn.trim().ifEmpty { null }, rat = rat,
                            band = number(band)?.takeIf { it > 0 },
                            arfcnMin = number(arfcnMin), arfcnMax = number(arfcnMax),
                            pci = number(pci), kinds = kinds.ifEmpty { DetectKind.entries.toSet() },
                            notify = notify, cooldownMin = number(cooldown) ?: 10,
                        ),
                    )
                },
                Modifier.fillMaxWidth(), kind = BtnKind.PRIMARY,
            )
            if (!isNew) SetButton(stringResource(R.string.detect_delete), onDelete, Modifier.fillMaxWidth(), kind = BtnKind.DESTRUCTIVE_GHOST)
            SetButton(stringResource(R.string.detect_cancel), onDismiss, Modifier.fillMaxWidth())
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(stringResource(R.string.detect_name), name) { name = it }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FieldLabel(stringResource(R.string.detect_slot))
                Segmented(
                    listOf(
                        Segment<Int?>(null, stringResource(R.string.detect_slot_any)),
                        Segment<Int?>(0, "SIM1"),
                        Segment<Int?>(1, "SIM2"),
                    ),
                    slot, { slot = it },
                )
            }
            Field(stringResource(R.string.detect_plmn), plmn) { plmn = it }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FieldLabel(stringResource(R.string.detect_rat))
                Segmented(
                    listOf(
                        Segment<Rat?>(null, stringResource(R.string.detect_rat_any)),
                        Segment<Rat?>(Rat.NR, "NR"),
                        Segment<Rat?>(Rat.LTE, "LTE"),
                    ),
                    rat, { rat = it },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FieldLabel(stringResource(R.string.detect_band))
                    SetInput(band, { band = it.filter(Char::isDigit) }, keyboardType = KeyboardType.Number)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FieldLabel(stringResource(R.string.detect_pci))
                    SetInput(pci, { pci = it.filter(Char::isDigit) }, keyboardType = KeyboardType.Number)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FieldLabel(stringResource(R.string.detect_arfcn_min))
                    SetInput(arfcnMin, { arfcnMin = it.filter(Char::isDigit) }, keyboardType = KeyboardType.Number)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FieldLabel(stringResource(R.string.detect_arfcn_max))
                    SetInput(arfcnMax, { arfcnMax = it.filter(Char::isDigit) }, keyboardType = KeyboardType.Number)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FieldLabel(stringResource(R.string.detect_events))
                val labels = listOf(
                    DetectKind.PCELL to R.string.detect_kind_pcell,
                    DetectKind.SCELL to R.string.detect_kind_scell,
                    DetectKind.NEIGHBOUR to R.string.detect_kind_neighbour,
                    DetectKind.SIB5 to R.string.detect_kind_sib5,
                    DetectKind.SIB24 to R.string.detect_kind_sib24,
                    DetectKind.MEAS_OBJ to R.string.detect_kind_meas,
                )
                for (row in labels.chunked(3)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((kind, label) in row) {
                            SetButton(
                                stringResource(label),
                                { kinds = if (kind in kinds) kinds - kind else kinds + kind },
                                Modifier.weight(1f), selected = kind in kinds,
                            )
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FieldLabel(stringResource(R.string.detect_cooldown))
                    SetInput(cooldown, { cooldown = it.filter(Char::isDigit) }, keyboardType = KeyboardType.Number)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FieldLabel(stringResource(R.string.detect_notify))
                    Segmented(
                        listOf(Segment(true, "ON"), Segment(false, "OFF")),
                        notify, { notify = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(label)
        SetInput(value, onChange)
    }
}
