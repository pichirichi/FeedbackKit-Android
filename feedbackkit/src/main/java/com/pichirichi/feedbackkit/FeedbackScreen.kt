package com.pichirichi.feedbackkit

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay

// Inlined spacing/corner constants (the host app's DSSpacing/DSCorners are not available here).
private val SpacingXs = 4.dp
private val SpacingSm = 8.dp
private val SpacingMd = 16.dp
private val SpacingLg = 24.dp
private val CornerSmall = 8.dp
private val CornerMedium = 12.dp

/**
 * In-app "Contact Support" / feedback form. Drop-in entry point for any host app.
 *
 * @param onBack invoked on the back button and after a successful submission.
 * @param cloudFunctionUrl the backend to POST reports to. Required — the library ships no default
 *   backend, so each app supplies its own endpoint.
 * @param tintColor accent color for buttons and highlights; defaults to the host's primary.
 * @param additionalContext app-specific key/value pairs merged into the report's
 *   `additionalContext` (the library adds `"platform": "Android"` itself).
 * @param updateUrl where "Update App" goes if the backend rejects this FeedbackKit version.
 *   Defaults to this app's Google Play page.
 * @param appCheckTokenProvider returns a Firebase App Check token, sent as the
 *   `X-Firebase-AppCheck` header. FeedbackKit has no Firebase dependency; the host fetches the
 *   token, e.g. `{ Firebase.appCheck.getAppCheckToken(false).await().token }`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackScreen(
    onBack: () -> Unit,
    cloudFunctionUrl: String,
    modifier: Modifier = Modifier,
    tintColor: Color = MaterialTheme.colorScheme.primary,
    additionalContext: Map<String, String> = emptyMap(),
    updateUrl: String? = null,
    appCheckTokenProvider: (suspend () -> String?)? = null,
) {
    val context = LocalContext.current
    val viewModel: FeedbackViewModel = viewModel(
        factory = FeedbackViewModel.provideFactory(context, cloudFunctionUrl, additionalContext, appCheckTokenProvider),
    )

    val state by viewModel.state.collectAsStateWithLifecycle()
    var showNoEmailConfirmation by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri -> uri?.let { viewModel.loadImage(it) } }

    BackHandler(enabled = state.submissionState is SubmissionState.Submitting) { /* block back while submitting */ }

    LaunchedEffect(state.submissionState) {
        if (state.submissionState is SubmissionState.Success) {
            delay(1_500)
            onBack()
        }
    }

    if (showNoEmailConfirmation) {
        AlertDialog(
            onDismissRequest = { showNoEmailConfirmation = false },
            title = { Text(stringResource(R.string.FEEDBACK_NO_EMAIL_TITLE)) },
            text = { Text(stringResource(R.string.FEEDBACK_NO_EMAIL_MESSAGE)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.submit()
                    showNoEmailConfirmation = false
                }) {
                    Text(stringResource(R.string.FEEDBACK_NO_EMAIL_SEND))
                }
            },
            dismissButton = {
                TextButton(onClick = { showNoEmailConfirmation = false }) {
                    Text(stringResource(R.string.FEEDBACK_NO_EMAIL_ADD))
                }
            },
        )
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.FEEDBACK_TITLE)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        enabled = state.submissionState !is SubmissionState.Submitting,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = SpacingMd,
                end = SpacingMd,
                top = padding.calculateTopPadding() + SpacingMd,
                bottom = SpacingLg,
            ),
            verticalArrangement = Arrangement.spacedBy(SpacingLg),
        ) {
            // ── Type selection ────────────────────────────────────────────────
            item {
                FeedbackSection {
                    var typeExpanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                        expanded = typeExpanded,
                        onExpandedChange = { typeExpanded = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(SpacingMd),
                    ) {
                        OutlinedTextField(
                            value = stringResource(state.selectedType.labelResId),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.FEEDBACK_TYPE_LABEL)) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeExpanded) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = tintColor,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(
                            expanded = typeExpanded,
                            onDismissRequest = { typeExpanded = false },
                        ) {
                            FeedbackType.entries.forEach { type ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(type.labelResId)) },
                                    onClick = {
                                        viewModel.setType(type)
                                        typeExpanded = false
                                    },
                                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                                )
                            }
                        }
                    }
                }
            }

            // ── Message ───────────────────────────────────────────────────────
            item {
                FeedbackSection {
                    Column(modifier = Modifier.padding(SpacingMd)) {
                        OutlinedTextField(
                            value = state.message,
                            onValueChange = viewModel::setMessage,
                            placeholder = { Text(stringResource(R.string.FEEDBACK_MESSAGE_PLACEHOLDER)) },
                            minLines = 4,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (state.showValidationError && !state.isMessageValid) {
                            Text(
                                text = stringResource(R.string.FEEDBACK_MESSAGE_TOO_SHORT),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = SpacingXs),
                            )
                        }
                    }
                }
            }

            // ── Email (optional) ──────────────────────────────────────────────
            item {
                FeedbackSection {
                    Column(modifier = Modifier.padding(SpacingMd)) {
                        OutlinedTextField(
                            value = state.replyEmail,
                            onValueChange = viewModel::setReplyEmail,
                            label = { Text(stringResource(R.string.FEEDBACK_EMAIL_LABEL)) },
                            placeholder = { Text(stringResource(R.string.FEEDBACK_EMAIL_PLACEHOLDER)) },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                capitalization = KeyboardCapitalization.None,
                            ),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (!state.isEmailValid) {
                            Text(
                                text = stringResource(R.string.FEEDBACK_EMAIL_INVALID),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = SpacingXs),
                            )
                        }
                        Text(
                            text = stringResource(R.string.FEEDBACK_EMAIL_FOOTER),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = SpacingXs),
                        )
                    }
                }
            }

            // ── Image attachment ──────────────────────────────────────────────
            item {
                FeedbackSection {
                    val bitmap = state.attachedBitmap
                    if (bitmap != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(SpacingMd),
                        ) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = stringResource(R.string.FEEDBACK_IMAGE_ATTACHED),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(RoundedCornerShape(CornerSmall)),
                            )
                            Text(
                                text = stringResource(R.string.FEEDBACK_IMAGE_ATTACHED),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = SpacingMd),
                            )
                            IconButton(onClick = viewModel::removeImage) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = stringResource(R.string.FEEDBACK_REMOVE_IMAGE),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        TextButton(
                            onClick = {
                                imagePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SpacingXs),
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                            Spacer(Modifier.width(SpacingSm))
                            Text(stringResource(R.string.FEEDBACK_ATTACH_IMAGE))
                        }
                    }
                }
            }

            // ── What we include ───────────────────────────────────────────────
            item {
                var expanded by remember { mutableStateOf(false) }
                FeedbackSection {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expanded = !expanded }
                            .padding(SpacingMd),
                    ) {
                        Text(
                            text = stringResource(R.string.FEEDBACK_WHAT_WE_COLLECT),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (expanded) {
                        Text(
                            text = stringResource(R.string.FEEDBACK_COLLECTED_INFO),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(
                                start = SpacingMd,
                                end = SpacingMd,
                                bottom = SpacingMd,
                            ),
                        )
                    }
                }
            }

            // ── Submit ────────────────────────────────────────────────────────
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = SpacingSm),
                ) {
                    when (val sub = state.submissionState) {
                        is SubmissionState.UpgradeRequired -> {
                            Text(
                                text = stringResource(R.string.FEEDBACK_UPGRADE_REQUIRED),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .padding(bottom = SpacingSm)
                                    .semantics { liveRegion = LiveRegionMode.Polite },
                            )
                            Button(
                                onClick = { openUpdatePage(context, updateUrl) },
                                colors = ButtonDefaults.buttonColors(containerColor = tintColor),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.FEEDBACK_UPDATE_APP))
                            }
                        }
                        is SubmissionState.Idle, is SubmissionState.Failure -> {
                            Button(
                                onClick = {
                                    if (state.replyEmail.isBlank()) {
                                        showNoEmailConfirmation = true
                                    } else {
                                        viewModel.submit()
                                    }
                                },
                                enabled = state.canSubmit,
                                colors = ButtonDefaults.buttonColors(containerColor = tintColor),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.FEEDBACK_SUBMIT_BUTTON))
                            }
                            if (sub is SubmissionState.Failure) {
                                Text(
                                    text = stringResource(R.string.FEEDBACK_ERROR_MESSAGE),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier
                                        .padding(top = SpacingXs)
                                        .semantics { liveRegion = LiveRegionMode.Polite },
                                )
                            }
                        }
                        is SubmissionState.Submitting -> {
                            Button(
                                onClick = {},
                                enabled = false,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(SpacingSm))
                                Text(stringResource(R.string.FEEDBACK_SENDING))
                            }
                        }
                        is SubmissionState.Success -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(SpacingMd),
                            ) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = tintColor,
                                )
                                Spacer(Modifier.width(SpacingSm))
                                Text(
                                    text = stringResource(R.string.FEEDBACK_SUCCESS_TOAST),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tintColor,
                                )
                            }
                        }
                    }
                }
            }

            // ── Kit version ───────────────────────────────────────────────────
            // Lets support (and testers) see which kit built the report at a glance.
            item {
                Text(
                    text = "FeedbackKit ${FeedbackKitVersion.CURRENT}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = SpacingSm, bottom = SpacingMd),
                )
            }
        }
    }
}

@Composable
private fun FeedbackSection(
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        shape = RoundedCornerShape(CornerMedium),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
        content = { Column(modifier = Modifier.fillMaxWidth(), content = content) },
    )
}

private val FeedbackType.labelResId: Int
    get() = when (this) {
        FeedbackType.Bug -> R.string.FEEDBACK_TYPE_BUG
        FeedbackType.Feature -> R.string.FEEDBACK_TYPE_FEATURE
        FeedbackType.Help -> R.string.FEEDBACK_TYPE_HELP
        FeedbackType.Other -> R.string.FEEDBACK_TYPE_OTHER
    }

/** Opens [updateUrl], or this app's Play Store listing (store app first, then the web page). */
private fun openUpdatePage(context: android.content.Context, updateUrl: String?) {
    val pkg = context.packageName
    val candidates = listOfNotNull(
        updateUrl,
        "market://details?id=$pkg",
        "https://play.google.com/store/apps/details?id=$pkg",
    )
    for (url in candidates) {
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
            return
        } catch (_: android.content.ActivityNotFoundException) {
            // try the next candidate
        }
    }
}
