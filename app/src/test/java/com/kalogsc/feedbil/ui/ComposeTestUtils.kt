package com.kalogsc.feedbil.ui

import android.content.Context
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.test.core.app.ApplicationProvider

/** Reads the shipped pt-BR string so assertions do not duplicate its text. */
internal fun appString(id: Int, vararg formatArgs: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id, *formatArgs)

/** Reads the shipped pt-BR plural so assertions do not duplicate its text. */
internal fun appPluralString(id: Int, quantity: Int, vararg formatArgs: Any): String =
    ApplicationProvider.getApplicationContext<Context>().resources
        .getQuantityString(id, quantity, *formatArgs)

internal fun hasRole(role: Role): SemanticsMatcher =
    SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

internal fun hasStateDescription(label: String): SemanticsMatcher =
    SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, label)

internal fun hasHeading(): SemanticsMatcher =
    SemanticsMatcher.expectValue(SemanticsProperties.Heading, Unit)
