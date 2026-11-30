package com.inisialkey.fieldmonitoring.report.ui.form

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inisialkey.fieldmonitoring.R
import com.inisialkey.fieldmonitoring.core.ui.components.BackButton
import com.inisialkey.fieldmonitoring.core.ui.components.DeleteDialog
import com.inisialkey.fieldmonitoring.core.ui.components.PhotoGrid
import com.inisialkey.fieldmonitoring.core.ui.components.SectionCard
import com.inisialkey.fieldmonitoring.core.ui.components.contentWidth
import com.inisialkey.fieldmonitoring.core.ui.iconRes
import com.inisialkey.fieldmonitoring.core.ui.labelRes
import com.inisialkey.fieldmonitoring.report.domain.Category
import com.inisialkey.fieldmonitoring.report.domain.FieldError as ReportFieldError
import com.inisialkey.fieldmonitoring.report.domain.GeoPoint
import com.inisialkey.fieldmonitoring.report.domain.Photo
import com.inisialkey.fieldmonitoring.report.domain.ReportField
import com.inisialkey.fieldmonitoring.report.domain.ReportRules
import java.time.Instant

@Composable
fun ReportFormScreen(onBack: () -> Unit, viewModel: ReportFormViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(state.submitted, state.deleted) { if (state.submitted || state.deleted) onBack() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(resources.getString(it))
            viewModel.onMessageShown()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(if (state.isExistingDraft) R.string.form_title_draft else R.string.form_title_new))
                        if (state.saved) {
                            Text(
                                stringResource(R.string.form_autosaved),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (state.saved) {
                        IconButton(onClick = viewModel::onDeleteClick, enabled = !state.processingPhoto) {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.delete_draft))
                        }
                    }
                },
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shadowElevation = 8.dp) {
                Button(
                    onClick = viewModel::onSubmitClick,
                    enabled = !state.loading,
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                        .contentWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .height(56.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_send), contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(
                        stringResource(R.string.submit_report),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (!state.loading) {
            ReportFormContent(
                state = state,
                viewModel = viewModel,
                onMessage = { snackbarHostState.showSnackbar(resources.getString(it)) },
                modifier = Modifier.padding(padding),
            )
        }
    }

    if (state.confirmingDelete) {
        DeleteDialog(
            title = stringResource(R.string.dialog_delete_draft_title),
            message = stringResource(R.string.dialog_delete_draft_message),
            onConfirm = viewModel::onDeleteConfirmed,
            onDismiss = viewModel::onDeleteDismissed,
        )
    }

    if (state.confirmingSubmit) {
        AlertDialog(
            onDismissRequest = viewModel::onSubmitDismissed,
            title = { Text(stringResource(R.string.dialog_submit_title)) },
            text = { Text(stringResource(R.string.dialog_submit_message)) },
            confirmButton = { TextButton(onClick = viewModel::onSubmitConfirmed) { Text(stringResource(R.string.dialog_send)) } },
            dismissButton = { TextButton(onClick = viewModel::onSubmitDismissed) { Text(stringResource(R.string.dialog_review)) } },
        )
    }
}

@Composable
private fun ReportFormContent(
    state: ReportFormUiState,
    viewModel: ReportFormViewModel,
    onMessage: suspend (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val report = state.report
    var showPhotoSource by rememberSaveable { mutableStateOf(false) }
    var showLocationRationale by rememberSaveable { mutableStateOf(false) }
    var cameraUnavailable by remember { mutableStateOf(false) }
    val sections = remember { ReportField.entries.associateWith { BringIntoViewRequester() } }
    val focus = remember { ReportField.entries.associateWith { FocusRequester() } }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture(), viewModel::onCameraResult)
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), viewModel::onPhotoPicked)
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val fine = result[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarse = result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val permanentlyDenied = !fine && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION)
        viewModel.onLocationPermissionResult(fine, approximateOnly = coarse && !fine, permanentlyDenied = permanentlyDenied)
    }
    val requestLocation = {
        if (context.hasFineLocation()) viewModel.captureLocation() else showLocationRationale = true
    }
    val openSettings = {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    LaunchedEffect(Unit) {
        if (!state.isExistingDraft && report.location == null && context.hasFineLocation()) viewModel.captureLocation()
    }
    LaunchedEffect(state.submitAttempt) {
        val first = state.errors.keys.firstOrNull() ?: return@LaunchedEffect
        if (first in TEXT_FIELDS) focus.getValue(first).requestFocus() else sections.getValue(first).bringIntoView()
    }
    LaunchedEffect(cameraUnavailable) {
        if (cameraUnavailable) {
            onMessage(R.string.camera_unavailable)
            cameraUnavailable = false
        }
    }

    val current = report.copy(
        title = viewModel.title.text.toString(),
        description = viewModel.description.text.toString(),
        locationNote = viewModel.locationNote.text.toString(),
    )
    val total = ReportField.entries.size
    val filled = total - current.validate(Instant.now()).size

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .contentWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CompletenessCard(filled = filled, total = total)

        PhotosSection(
            photos = report.photos,
            processing = state.processingPhoto,
            error = state.errors[ReportField.PHOTOS],
            onAdd = { showPhotoSource = true },
            onRemove = viewModel::onRemovePhoto,
            modifier = Modifier.bringIntoViewRequester(sections.getValue(ReportField.PHOTOS)),
        )

        LocationSection(
            status = state.location,
            location = report.location,
            resolvingPlace = state.resolvingPlace,
            online = state.online,
            note = viewModel.locationNote,
            noteError = state.errors[ReportField.LOCATION_NOTE],
            noteFocus = focus.getValue(ReportField.LOCATION_NOTE),
            onRequest = requestLocation,
            onOpenSettings = openSettings,
        )

        CategorySection(
            selected = report.category,
            error = state.errors[ReportField.CATEGORY],
            onSelect = viewModel::onCategorySelected,
            modifier = Modifier.bringIntoViewRequester(sections.getValue(ReportField.CATEGORY)),
        )

        DetailsSection(
            title = viewModel.title,
            description = viewModel.description,
            titleError = state.errors[ReportField.TITLE],
            descriptionError = state.errors[ReportField.DESCRIPTION],
            titleFocus = focus.getValue(ReportField.TITLE),
            descriptionFocus = focus.getValue(ReportField.DESCRIPTION),
        )

        IncidentTimeSection(
            incidentAt = report.incidentAt,
            offsetMinutes = report.incidentOffsetMinutes,
            error = state.errors[ReportField.INCIDENT_TIME],
            onChange = viewModel::onIncidentTimeChange,
            modifier = Modifier.bringIntoViewRequester(sections.getValue(ReportField.INCIDENT_TIME)),
        )
    }

    if (showPhotoSource) {
        PhotoSourceSheet(
            onDismiss = { showPhotoSource = false },
            onTakePhoto = {
                showPhotoSource = false
                try {
                    camera.launch(viewModel.cameraTarget())
                } catch (e: ActivityNotFoundException) {
                    viewModel.onCameraResult(false)
                    cameraUnavailable = true
                }
            },
            onPickPhoto = {
                showPhotoSource = false
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
        )
    }

    if (showLocationRationale) {
        LocationRationaleSheet(
            onDismiss = { showLocationRationale = false },
            onContinue = {
                showLocationRationale = false
                locationPermission.launch(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                )
            },
            onManual = {
                showLocationRationale = false
                focus.getValue(ReportField.LOCATION_NOTE).requestFocus()
            },
        )
    }
}

@Composable
private fun PhotosSection(
    photos: List<Photo>,
    processing: Boolean,
    error: ReportFieldError?,
    onAdd: () -> Unit,
    onRemove: (Photo) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(
        number = 1,
        title = stringResource(R.string.field_photos),
        trailing = stringResource(R.string.photo_counter, photos.size, ReportRules.MAX_PHOTOS),
        error = error?.let { errorText(ReportField.PHOTOS, it) },
        modifier = modifier,
    ) {
        PhotoGrid(
            photos = photos,
            canAdd = photos.size < ReportRules.MAX_PHOTOS,
            processing = processing,
            onAdd = onAdd,
            onRemove = onRemove,
        )
    }
}

@Composable
private fun LocationSection(
    status: LocationStatus,
    location: GeoPoint?,
    resolvingPlace: Boolean,
    online: Boolean,
    note: TextFieldState,
    noteError: ReportFieldError?,
    noteFocus: FocusRequester,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    SectionCard(number = 2, title = stringResource(R.string.field_location)) {
        LocationField(
            status = status,
            location = location,
            resolvingPlace = resolvingPlace,
            online = online,
            onRequest = onRequest,
            onOpenSettings = onOpenSettings,
        )
        FormTextField(
            state = note,
            label = stringResource(
                if (location == null) R.string.field_location_note_required else R.string.field_location_note,
            ),
            error = noteError?.let { errorText(ReportField.LOCATION_NOTE, it) },
            supporting = if (location == null) stringResource(R.string.location_note_required_supporting) else null,
            placeholder = stringResource(R.string.location_note_placeholder),
            maxLength = ReportRules.LOCATION_NOTE_MAX,
            focusRequester = noteFocus,
        )
    }
}

@Composable
private fun CategorySection(selected: Category?, error: ReportFieldError?, onSelect: (Category) -> Unit, modifier: Modifier = Modifier) {
    SectionCard(
        number = 3,
        title = stringResource(R.string.field_category),
        error = error?.let { errorText(ReportField.CATEGORY, it) },
        modifier = modifier,
    ) {
        FlowRow(modifier = Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Category.entries.forEach { category ->
                val isSelected = selected == category
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelect(category) },
                    label = { Text(stringResource(category.labelRes())) },
                    leadingIcon = {
                        Icon(
                            painterResource(if (isSelected) R.drawable.ic_check else category.iconRes()),
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun DetailsSection(
    title: TextFieldState,
    description: TextFieldState,
    titleError: ReportFieldError?,
    descriptionError: ReportFieldError?,
    titleFocus: FocusRequester,
    descriptionFocus: FocusRequester,
) {
    SectionCard(number = 4, title = stringResource(R.string.section_details)) {
        FormTextField(
            state = title,
            label = stringResource(R.string.field_title),
            placeholder = stringResource(R.string.title_placeholder),
            error = titleError?.let { errorText(ReportField.TITLE, it) },
            maxLength = ReportRules.TITLE_MAX,
            showCounter = true,
            focusRequester = titleFocus,
        )
        FormTextField(
            state = description,
            label = stringResource(R.string.field_description),
            placeholder = stringResource(R.string.description_placeholder),
            error = descriptionError?.let { errorText(ReportField.DESCRIPTION, it) },
            maxLength = ReportRules.DESCRIPTION_MAX,
            showCounter = true,
            singleLine = false,
            focusRequester = descriptionFocus,
        )
    }
}

@Composable
private fun IncidentTimeSection(
    incidentAt: Instant,
    offsetMinutes: Int,
    error: ReportFieldError?,
    onChange: (Instant) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(
        number = 5,
        title = stringResource(R.string.field_incident_time),
        error = error?.let { errorText(ReportField.INCIDENT_TIME, it) },
        modifier = modifier,
    ) {
        IncidentTimeField(incidentAt, offsetMinutes, onChange)
    }
}

@Composable
private fun errorText(field: ReportField, error: ReportFieldError): String = when (error) {
    ReportFieldError.REQUIRED -> when (field) {
        ReportField.PHOTOS -> stringResource(R.string.error_photos_required)
        else -> stringResource(R.string.error_required)
    }
    ReportFieldError.TOO_MANY -> stringResource(R.string.error_too_many_photos, ReportRules.MAX_PHOTOS)
    ReportFieldError.IN_FUTURE -> stringResource(R.string.error_future_time)
    ReportFieldError.TOO_LONG -> stringResource(
        R.string.error_too_long,
        when (field) {
            ReportField.TITLE -> ReportRules.TITLE_MAX
            ReportField.DESCRIPTION -> ReportRules.DESCRIPTION_MAX
            else -> ReportRules.LOCATION_NOTE_MAX
        },
    )
}

private val TEXT_FIELDS = setOf(ReportField.TITLE, ReportField.DESCRIPTION, ReportField.LOCATION_NOTE)

private fun Context.hasFineLocation(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
