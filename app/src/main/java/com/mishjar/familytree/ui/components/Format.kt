package com.mishjar.familytree.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.mishjar.familytree.R
import com.mishjar.familytree.data.Person

@Composable
fun personsLabel(count: Int): String = when (count) {
    1 -> "فرد واحد"
    2 -> "فردان"
    else -> stringResource(R.string.persons_count, count)
}

@Composable
fun generationsLabel(count: Int): String = when (count) {
    1 -> "جيل واحد"
    2 -> "جيلان"
    else -> stringResource(R.string.generations_count, count)
}

@Composable
fun childrenLabel(count: Int): String = when (count) {
    0 -> stringResource(R.string.no_children)
    1 -> "ابن واحد"
    2 -> "ابنان"
    else -> stringResource(R.string.children_count, count)
}

@Composable
fun uiYearsLabel(person: Person): String = when {
    person.birthYear != null && person.deathYear != null -> "${person.birthYear} – ${person.deathYear}"
    person.birthYear != null -> stringResource(R.string.born, person.birthYear)
    person.deathYear != null -> stringResource(R.string.died, person.deathYear)
    else -> stringResource(R.string.no_dates)
}
