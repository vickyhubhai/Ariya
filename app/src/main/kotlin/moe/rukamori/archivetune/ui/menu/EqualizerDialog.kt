/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package moe.rukamori.archivetune.ui.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.rukamori.archivetune.autoeq.AutoEqViewModel
import moe.rukamori.archivetune.constants.EqualizerStyle
import moe.rukamori.archivetune.constants.EqualizerStyleKey
import moe.rukamori.archivetune.playback.EqProfilesPayload
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.utils.rememberEnumPreference
import moe.rukamori.archivetune.ui.menu.equalizer.AutoEqBrowserDialog
import moe.rukamori.archivetune.ui.menu.equalizer.AutoEqEditorDialog
import moe.rukamori.archivetune.ui.menu.equalizer.AutoEqImportDialog
import moe.rukamori.archivetune.ui.menu.equalizer.AutoEqNameDialog
import moe.rukamori.archivetune.ui.menu.equalizer.AutoEqSection
import com.ariya.music.R
import moe.rukamori.archivetune.ui.menu.equalizer.EqualizerDialogContent
import moe.rukamori.archivetune.ui.menu.equalizer.EqualizerManageProfilesDialog
import moe.rukamori.archivetune.ui.menu.equalizer.EqualizerSaveProfileDialog
import moe.rukamori.archivetune.ui.menu.equalizer.CurveEqualizerContent
import moe.rukamori.archivetune.ui.menu.equalizer.StudioEqualizerContent
import moe.rukamori.archivetune.ui.menu.equalizer.applyProfileToEqualizer
import moe.rukamori.archivetune.ui.menu.equalizer.decodeBandLevelsMb
import moe.rukamori.archivetune.ui.menu.equalizer.decodeProfilesPayload
import moe.rukamori.archivetune.ui.menu.equalizer.encodeBandLevelsMb
import moe.rukamori.archivetune.ui.menu.equalizer.encodeProfilesPayload
import moe.rukamori.archivetune.ui.menu.equalizer.rememberEqualizerExportLauncher
import moe.rukamori.archivetune.ui.menu.equalizer.rememberEqualizerImportLauncher
import moe.rukamori.archivetune.ui.menu.equalizer.rememberEqualizerState
import moe.rukamori.archivetune.ui.menu.equalizer.resampleLevelsByIndex
import moe.rukamori.archivetune.ui.menu.equalizer.resolveProfileTitleAndSubtitle
import moe.rukamori.archivetune.utils.rememberPreference

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerDialog(
    onDismiss: () -> Unit,
    openSystemEqualizer: () -> Unit,
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val eqCapabilities by playerConnection.service.eqCapabilities.collectAsStateWithLifecycle()

    val eqState = rememberEqualizerState()
    val (eqStyle, onEqStyleChange) = rememberEnumPreference(EqualizerStyleKey, EqualizerStyle.ARIYA)

    val caps = eqCapabilities
    val bandCount = caps?.bandCount ?: 0
    val minMb = caps?.minBandLevelMb ?: -1500
    val maxMb = caps?.maxBandLevelMb ?: 1500

    var outputGainLocal by rememberSaveable { mutableIntStateOf(eqState.outputGainMb) }
    LaunchedEffect(eqState.outputGainMb) { outputGainLocal = eqState.outputGainMb }

    var bassBoostStrengthLocal by rememberSaveable { mutableIntStateOf(eqState.bassBoostStrength) }
    LaunchedEffect(eqState.bassBoostStrength) { bassBoostStrengthLocal = eqState.bassBoostStrength }

    var virtualizerStrengthLocal by rememberSaveable { mutableIntStateOf(eqState.virtualizerStrength) }
    LaunchedEffect(eqState.virtualizerStrength) { virtualizerStrengthLocal = eqState.virtualizerStrength }

    var bandLevelsMb by remember { mutableStateOf<List<Int>>(emptyList()) }
    LaunchedEffect(eqState.bandLevelsRaw, bandCount) {
        bandLevelsMb = resampleLevelsByIndex(decodeBandLevelsMb(eqState.bandLevelsRaw), bandCount)
    }

    val profiles = remember(eqState.customProfilesJson) { decodeProfilesPayload(eqState.customProfilesJson).profiles }
    val (currentProfileTitle, currentProfileSupportingText) =
        resolveProfileTitleAndSubtitle(
            selectedProfileId = eqState.selectedProfileId,
            systemPresets = caps?.systemPresets,
            profiles = profiles,
            flatString = stringResource(R.string.eq_flat),
            manualString = stringResource(R.string.eq_manual),
            customProfileString = stringResource(R.string.eq_custom_profile),
            systemPresetString = stringResource(R.string.eq_system_preset),
            profileHintString = stringResource(R.string.eq_profile_hint),
        )

    val coroutineScope = rememberCoroutineScope()
    var showSaveProfileDialog by rememberSaveable { mutableStateOf(false) }
    var showManageProfilesDialog by rememberSaveable { mutableStateOf(false) }
    var pendingExportProfileJson by rememberSaveable { mutableStateOf<String?>(null) }

    // AutoEq lives in the same screen as the ten-band sliders but in its own state: the curve it
    // applies is remembered in preferences and installed by the playback service, never here.
    val autoEqViewModel: AutoEqViewModel = hiltViewModel()
    val autoEqSelection by autoEqViewModel.selection.collectAsStateWithLifecycle()
    var showAutoEqBrowser by rememberSaveable { mutableStateOf(false) }
    var showAutoEqImport by rememberSaveable { mutableStateOf(false) }
    var showAutoEqEditor by rememberSaveable { mutableStateOf(false) }
    var showAutoEqSaveAs by rememberSaveable { mutableStateOf(false) }

    val exportFileLauncher =
        rememberEqualizerExportLauncher(
            pendingJsonProvider = { pendingExportProfileJson },
            onClearPendingJson = { pendingExportProfileJson = null },
            coroutineScope = coroutineScope,
            context = context,
        )

    val importFileLauncher =
        rememberEqualizerImportLauncher(
            profiles = profiles,
            coroutineScope = coroutineScope,
            context = context,
            onImportApplied = { firstImported, updatedPayload, count ->
                applyProfileToEqualizer(eqState, firstImported, updatedPayload)
                android.widget.Toast
                    .makeText(
                        context,
                        context.getString(R.string.eq_import_success, count),
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
            },
        )

    EqualizerSaveProfileDialog(
        isVisible = showSaveProfileDialog,
        profiles = profiles,
        bandCenterFreqHz = caps?.centerFreqHz.orEmpty(),
        bandLevelsMb = bandLevelsMb,
        outputGainMb = eqState.outputGainMb,
        bassBoostStrength = eqState.bassBoostStrength,
        virtualizerStrength = eqState.virtualizerStrength,
        onSaveProfile = { newProfile, updatedPayload, filename ->
            eqState.setCustomProfilesJson(encodeProfilesPayload(updatedPayload))
            eqState.setSelectedProfileId("profile:${newProfile.id}")
            pendingExportProfileJson = encodeProfilesPayload(EqProfilesPayload(listOf(newProfile)))
            exportFileLauncher.launch(filename)
        },
        onDismiss = { showSaveProfileDialog = false },
    )

    EqualizerManageProfilesDialog(
        isVisible = showManageProfilesDialog,
        profiles = profiles,
        selectedProfileId = eqState.selectedProfileId,
        onSelectProfile = { profile ->
            applyProfileToEqualizer(eqState, profile)
        },
        onDeleteProfile = { profile, updatedPayload ->
            eqState.setCustomProfilesJson(encodeProfilesPayload(updatedPayload))
            if (eqState.selectedProfileId == "profile:${profile.id}") {
                eqState.setSelectedProfileId("manual")
            }
        },
        onDismiss = { showManageProfilesDialog = false },
    )

    if (showAutoEqBrowser) {
        AutoEqBrowserDialog(
            viewModel = autoEqViewModel,
            onDismiss = { showAutoEqBrowser = false },
        )
    }

    if (showAutoEqImport) {
        AutoEqImportDialog(
            onDismiss = { showAutoEqImport = false },
            onSubmit = { name, text ->
                autoEqViewModel.applyImportedText(name, text)
                showAutoEqImport = false
            },
        )
    }

    if (showAutoEqEditor) {
        AutoEqEditorDialog(
            profile = autoEqSelection.profile,
            onDismiss = { showAutoEqEditor = false },
            onCommit = autoEqViewModel::commitEdit,
            onSaveAs = { name ->
                autoEqViewModel.saveCurrentAs(name)
                showAutoEqEditor = false
            },
            onResetToLab = {
                autoEqViewModel.resetToLabProfile()
                showAutoEqEditor = false
            },
            onApplySaved = { saved ->
                autoEqViewModel.applySaved(saved.id)
                showAutoEqEditor = false
            },
            saved = autoEqSelection.saved,
        )
    }

    if (showAutoEqSaveAs) {
        AutoEqNameDialog(
            title = stringResource(R.string.auto_eq_save_as),
            confirmLabel = stringResource(R.string.save),
            onDismiss = { showAutoEqSaveAs = false },
            onSubmit = { name ->
                autoEqViewModel.saveCurrentAs(name)
                showAutoEqSaveAs = false
            },
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.equalizer),
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = null,
                            )
                        }
                    },
                    colors =
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            scrolledContainerColor = MaterialTheme.colorScheme.surface,
                        ),
                )

                // Style Selector (1. Ariya Default, 2. Studio Master, 3. Dynamic Curve)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = eqStyle == EqualizerStyle.ARIYA,
                        onClick = { onEqStyleChange(EqualizerStyle.ARIYA) },
                        label = { Text("Ariya (Default)", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                    )
                    FilterChip(
                        selected = eqStyle == EqualizerStyle.STUDIO,
                        onClick = { onEqStyleChange(EqualizerStyle.STUDIO) },
                        label = { Text("Studio", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                    )
                    FilterChip(
                        selected = eqStyle == EqualizerStyle.CURVE,
                        onClick = { onEqStyleChange(EqualizerStyle.CURVE) },
                        label = { Text("Curve", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                    )
                }

                when (eqStyle) {
                    EqualizerStyle.STUDIO -> {
                        StudioEqualizerContent(
                            eqState = eqState,
                            bandLevelsMb = bandLevelsMb,
                            onBandLevelChange = { idx, lvl ->
                                val updated = bandLevelsMb.toMutableList()
                                if (idx in updated.indices) {
                                    updated[idx] = lvl
                                    bandLevelsMb = updated
                                    eqState.setSelectedProfileId("manual")
                                    eqState.setBandLevelsRaw(encodeBandLevelsMb(updated))
                                }
                            },
                            onOutputGainChange = { eqState.setOutputGainMb(it) },
                            onBassBoostChange = { eqState.setBassBoostStrength(it) },
                            onVirtualizerChange = { eqState.setVirtualizerStrength(it) },
                            onResetFlat = {
                                eqState.setSelectedProfileId("manual")
                                eqState.setBandLevelsRaw(encodeBandLevelsMb(List(bandCount) { 0 }))
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    EqualizerStyle.CURVE -> {
                        CurveEqualizerContent(
                            eqState = eqState,
                            bandLevelsMb = bandLevelsMb,
                            onBandLevelChange = { idx, lvl ->
                                val updated = bandLevelsMb.toMutableList()
                                if (idx in updated.indices) {
                                    updated[idx] = lvl
                                    bandLevelsMb = updated
                                    eqState.setSelectedProfileId("manual")
                                    eqState.setBandLevelsRaw(encodeBandLevelsMb(updated))
                                }
                            },
                            onResetFlat = {
                                eqState.setSelectedProfileId("manual")
                                eqState.setBandLevelsRaw(encodeBandLevelsMb(List(bandCount) { 0 }))
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    EqualizerStyle.ARIYA -> {
                        EqualizerDialogContent(
                    eqEnabled = eqState.eqEnabled,
                    selectedProfileId = eqState.selectedProfileId,
                    currentProfileTitle = currentProfileTitle,
                    currentProfileSupportingText = currentProfileSupportingText,
                    caps = caps,
                    bandCount = bandCount,
                    bandLevelsMb = bandLevelsMb,
                    minMb = minMb,
                    maxMb = maxMb,
                    outputGainEnabled = eqState.outputGainEnabled,
                    outputGainLocal = outputGainLocal,
                    bassBoostEnabled = eqState.bassBoostEnabled,
                    bassBoostStrengthLocal = bassBoostStrengthLocal,
                    virtualizerEnabled = eqState.virtualizerEnabled,
                    virtualizerStrengthLocal = virtualizerStrengthLocal,
                    playerConnection = playerConnection,
                    onEnabledChange = {
                        eqState.setEqEnabled(it)
                        if (it && eqState.selectedProfileId.isBlank()) eqState.setSelectedProfileId("manual")
                    },
                    onOpenSystemEqualizer = openSystemEqualizer,
                    onSelectProfileId = { eqState.setSelectedProfileId(it) },
                    onShowManageProfiles = { showManageProfilesDialog = true },
                    onShowSaveProfile = { showSaveProfileDialog = true },
                    onImportClick = { importFileLauncher.launch(arrayOf("application/json")) },
                    onResetBands = {
                        eqState.setSelectedProfileId("manual")
                        eqState.setBandLevelsRaw(encodeBandLevelsMb(List(bandCount) { 0 }))
                    },
                    onBandLevelsChange = { bandLevelsMb = it },
                    onBandLevelsChangeFinished = {
                        eqState.setSelectedProfileId("manual")
                        eqState.setBandLevelsRaw(encodeBandLevelsMb(bandLevelsMb))
                    },
                    onOutputGainEnabledChange = {
                        eqState.setSelectedProfileId("manual")
                        eqState.setOutputGainEnabled(it)
                    },
                    onOutputGainLocalChange = { outputGainLocal = it },
                    onOutputGainFinished = {
                        eqState.setSelectedProfileId("manual")
                        eqState.setOutputGainMb(it)
                    },
                    onBassBoostEnabledChange = {
                        eqState.setSelectedProfileId("manual")
                        eqState.setBassBoostEnabled(it)
                    },
                    onBassBoostStrengthChange = { bassBoostStrengthLocal = it },
                    onBassBoostFinished = {
                        eqState.setSelectedProfileId("manual")
                        eqState.setBassBoostStrength(it)
                    },
                    onVirtualizerEnabledChange = {
                        eqState.setSelectedProfileId("manual")
                        eqState.setVirtualizerEnabled(it)
                    },
                    onVirtualizerStrengthChange = { virtualizerStrengthLocal = it },
                    onVirtualizerFinished = {
                        eqState.setSelectedProfileId("manual")
                        eqState.setVirtualizerStrength(it)
                    },
                    autoEqSection = {
                        AutoEqSection(
                            selection = autoEqSelection,
                            onBrowse = { showAutoEqBrowser = true },
                            onImportText = { showAutoEqImport = true },
                            onEdit = { showAutoEqEditor = true },
                            onSaveAs = { showAutoEqSaveAs = true },
                            onResetToLab = autoEqViewModel::resetToLabProfile,
                            onRemove = autoEqViewModel::clearSelection,
                            onToggleEnabled = autoEqViewModel::setEnabled,
                            onApplySaved = { saved -> autoEqViewModel.applySaved(saved.id) },
                            onDeleteSaved = { saved -> autoEqViewModel.deleteSaved(saved.id) },
                        )
                    },
                )
            }
            }
        }
    }
}
}




