package com.kalogsc.feedbil.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kalogsc.feedbil.R
import com.kalogsc.feedbil.domain.TagInputError
import com.kalogsc.feedbil.domain.TagInputValidator

/**
 * Live-search input with a circular add button. Shared by the feed form's tag
 * picker and the tags page so both behave identically.
 */
@Composable
fun TagSearchField(
    value: String,
    error: TagInputError?,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val errorText = tagErrorText(error)
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            label = { Text(stringResource(R.string.tag_search_label)) },
            singleLine = true,
            enabled = enabled,
            isError = error != null,
            supportingText = errorText?.let { { Text(it) } },
        )
        Spacer(Modifier.width(8.dp))
        val addLabel = stringResource(R.string.tag_add)
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .clickable(enabled = enabled, role = Role.Button, onClick = onAdd)
                .semantics { contentDescription = addLabel },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
fun tagErrorText(error: TagInputError?): String? = when (error) {
    TagInputError.BLANK_NAME -> stringResource(R.string.tag_name_blank)
    TagInputError.NAME_TOO_LONG ->
        stringResource(R.string.tag_name_too_long, TagInputValidator.MAX_NAME_LENGTH)
    null -> null
}
