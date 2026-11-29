package com.nekroz.meowsub.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.nekroz.meowsub.R
import com.nekroz.meowsub.data.translate.ChineseConverter
import com.nekroz.meowsub.data.translate.LocalNetwork
import com.nekroz.meowsub.data.translate.TranslateSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Translation settings: the OpenAI-compatible server, model, languages and prompt.
 * [listModels] asks the server (with the settings as typed) which models it offers.
 */
@Composable
fun TranslateSettingsDialog(
    initial: TranslateSettings,
    listModels: suspend (TranslateSettings) -> List<String>,
    onConfirm: (TranslateSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    var s by remember { mutableStateOf(initial) }
    var showKey by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var modelsStatus by remember { mutableStateOf<String?>(null) }
    var modelsJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val localNetworkAccess = rememberLocalNetworkAccess()
    val foundModels = stringResource(R.string.translate_models_found)
    val noModels = stringResource(R.string.translate_models_none)
    val modelsFailed = stringResource(R.string.translate_models_failed)
    val localNetworkDenied = stringResource(R.string.msg_local_network_denied)
    val fetchModels = {
        val query = s
        modelsJob = scope.launch {
            modelsStatus = try {
                models = listModels(query)
                if (models.isEmpty()) noModels else foundModels.format(models.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (LocalNetwork.isBlocked(context, query.baseUrl)) localNetworkDenied
                else modelsFailed.format(e.message ?: e.javaClass.simpleName)
            } finally {
                modelsJob = null
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.translate_settings)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column {
                    OutlinedTextField(
                        value = s.baseUrl,
                        onValueChange = { s = s.copy(baseUrl = it) },
                        label = { Text(stringResource(R.string.translate_base_url)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                    Hint(stringResource(R.string.translate_base_url_hint))
                }

                Column {
                    OutlinedTextField(
                        value = s.apiKey,
                        onValueChange = { s = s.copy(apiKey = it) },
                        label = { Text(stringResource(R.string.translate_api_key)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showKey = !showKey }) {
                                Icon(
                                    if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    stringResource(if (showKey) R.string.translate_hide_key else R.string.translate_show_key),
                                )
                            }
                        },
                    )
                    Hint(stringResource(R.string.translate_api_key_hint))
                }

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ModelField(
                            model = s.model,
                            models = models,
                            onChange = { s = s.copy(model = it) },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.padding(top = 8.dp), contentAlignment = Alignment.Center) {
                            if (modelsJob?.isActive == true) {
                                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                            } else {
                                OutlinedButton(
                                    onClick = { localNetworkAccess(s.baseUrl) { fetchModels() } },
                                    enabled = s.baseUrl.isNotBlank(),
                                ) { Text(stringResource(R.string.translate_list_models)) }
                            }
                        }
                    }
                    Hint(modelsStatus ?: stringResource(R.string.translate_model_hint))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = s.sourceLanguage,
                        onValueChange = { s = s.copy(sourceLanguage = it) },
                        label = { Text(stringResource(R.string.translate_source)) },
                        placeholder = { Text(stringResource(R.string.lang_auto)) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = s.targetLanguage,
                        onValueChange = { s = s.copy(targetLanguage = it) },
                        label = { Text(stringResource(R.string.translate_target)) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        isError = s.targetLanguage.isBlank(),
                    )
                }

                if (ChineseConverter.variantOf(s.targetLanguage) != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.translate_to_traditional))
                            Hint(stringResource(R.string.translate_to_traditional_hint))
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = s.convertToTraditional,
                            onCheckedChange = { s = s.copy(convertToTraditional = it) },
                        )
                    }
                }

                IntSlider(
                    label = stringResource(R.string.translate_batch, s.batchSize),
                    hint = stringResource(R.string.translate_batch_hint),
                    value = s.batchSize,
                    range = 1..TranslateSettings.MAX_BATCH,
                ) { s = s.copy(batchSize = it) }

                Column {
                    OutlinedTextField(
                        value = s.instructions,
                        onValueChange = { s = s.copy(instructions = it) },
                        label = { Text(stringResource(R.string.translate_instructions)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 96.dp),
                        maxLines = 6,
                    )
                    Hint(stringResource(R.string.translate_instructions_hint))
                }
            }
        },
        // Asks for local network access now, when it is clear why, rather than at the first translation.
        confirmButton = {
            TextButton(onClick = { val chosen = s; localNetworkAccess(chosen.baseUrl) { onConfirm(chosen) } }) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** A free-text model id, with the server's models to pick from once they have been listed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelField(model: String, models: List<String>, onChange: (String) -> Unit, modifier: Modifier) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded && models.isNotEmpty(),
        onExpandedChange = { expanded = it },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = model,
            onValueChange = onChange,
            label = { Text(stringResource(R.string.translate_model)) },
            singleLine = true,
            isError = model.isBlank(),
            trailingIcon = { if (models.isNotEmpty()) ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(
            expanded = expanded && models.isNotEmpty(),
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 320.dp),
        ) {
            models.forEach { id ->
                DropdownMenuItem(
                    text = { Text(id, style = MaterialTheme.typography.bodyMedium) },
                    onClick = {
                        onChange(id)
                        expanded = false
                    },
                )
            }
        }
    }
}
