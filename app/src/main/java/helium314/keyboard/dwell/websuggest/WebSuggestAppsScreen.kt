// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.websuggest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import helium314.keyboard.dwell.learnedwords.AppIcon
import helium314.keyboard.dwell.learnedwords.ContextApp
import helium314.keyboard.dwell.learnedwords.ContextScaffold
import helium314.keyboard.dwell.learnedwords.ContextSearch
import helium314.keyboard.dwell.learnedwords.rememberContextApps
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.prefs

/** Same layout as a learning context's app list, so picking apps works the same way in both places. */
@Composable
fun WebSuggestAppsScreen(onClickBack: () -> Unit) {
    val prefs = LocalContext.current.prefs()
    var query by rememberSaveable { mutableStateOf("") }
    var retry by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf(WebSuggestApps.get(prefs)) }
    val loaded = rememberContextApps(retry = retry)
    val term = query.trim()
    // Sections are re-split only when the search changes, so a row doesn't jump away when toggled.
    var sectionPackages by rememberSaveable { mutableStateOf(ArrayList(selected)) }
    val sections = remember(loaded.apps, sectionPackages, term) {
        val known = loaded.apps.associateBy { it.packageName }
        val all = loaded.apps + sectionPackages.filterNot(known::containsKey).sorted().map { ContextApp(it) }
        val matching = all.filter { it.name.contains(term, true) || it.packageName.contains(term, true) }
        val chosen = sectionPackages.toHashSet()
        matching.partition { it.packageName in chosen }
    }
    val duplicatedNames = remember(loaded.apps) {
        loaded.apps.groupingBy { it.name.lowercase() }.eachCount().filterValues { it > 1 }.keys
    }

    fun toggle(app: ContextApp) {
        val latest = WebSuggestApps.get(prefs)
        val updated = if (app.packageName in latest) latest - app.packageName else latest + app.packageName
        WebSuggestApps.set(prefs, updated)
        selected = updated
    }

    ContextScaffold(stringResource(R.string.dwell_web_suggest_apps), onClickBack) { insets ->
        Column(Modifier.fillMaxSize().padding(insets)) {
            Text(
                stringResource(R.string.dwell_web_suggest_apps_summary),
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ContextSearch(query, { query = it; sectionPackages = ArrayList(selected) },
                stringResource(R.string.dwell_learning_context_search_apps))
            Text(
                pluralStringResource(R.plurals.dwell_learning_context_app_count, selected.size, selected.size),
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(Modifier.weight(1f)) {
                if (loaded.loading) item { Text(stringResource(R.string.dwell_learning_context_apps_loading), Modifier.padding(16.dp)) }
                if (loaded.failed) item {
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.dwell_learning_context_apps_failed))
                        TextButton(onClick = { retry++ }) { Text(stringResource(R.string.dwell_context_retry)) }
                    }
                }
                if (sections.first.isEmpty() && sections.second.isEmpty() && !loaded.loading && !loaded.failed) item {
                    Text(
                        stringResource(if (term.isEmpty()) R.string.dwell_learning_context_no_available_apps
                            else R.string.dwell_learning_context_no_matching_apps),
                        Modifier.padding(16.dp),
                    )
                }
                listOf(R.string.dwell_web_suggest_apps_chosen to sections.first,
                    R.string.dwell_learning_context_other_apps to sections.second).forEach { (headingId, apps) ->
                    if (apps.isNotEmpty()) {
                        item(key = headingId) {
                            Text(
                                stringResource(headingId), Modifier.padding(16.dp).semantics { heading() },
                                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        items(apps, key = { it.packageName }) { app ->
                            val checked = app.packageName in selected
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                    .toggleable(checked, role = Role.Switch) { toggle(app) }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AppIcon(app)
                                Column(Modifier.weight(1f)) {
                                    Text(app.name, style = MaterialTheme.typography.bodyLarge)
                                    if (app.name != app.packageName && (term.isNotEmpty() || app.name.lowercase() in duplicatedNames)) {
                                        Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                Switch(checked = checked, onCheckedChange = null)
                            }
                        }
                    }
                }
            }
        }
    }
}
