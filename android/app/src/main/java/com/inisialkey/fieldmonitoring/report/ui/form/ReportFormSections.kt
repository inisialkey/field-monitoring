package com.inisialkey.fieldmonitoring.report.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.inisialkey.fieldmonitoring.R
import com.inisialkey.fieldmonitoring.core.ui.components.PhotoGrid
import com.inisialkey.fieldmonitoring.core.ui.components.SectionCard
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
internal fun PhotosSection(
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
internal fun LocationSection(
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
internal fun CategorySection(selected: Category?, error: ReportFieldError?, onSelect: (Category) -> Unit, modifier: Modifier = Modifier) {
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
                    modifier = Modifier.semantics { role = Role.RadioButton },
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
internal fun DetailsSection(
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
internal fun IncidentTimeSection(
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
