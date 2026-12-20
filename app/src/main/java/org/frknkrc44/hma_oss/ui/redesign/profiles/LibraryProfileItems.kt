package org.frknkrc44.hma_oss.ui.redesign.profiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import icu.nullptr.hidemyapplist.common.JsonConfig
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.components.ProfileRow
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaIcons
import org.frknkrc44.hma_oss.ui.redesign.library.ListNameDialog
import org.frknkrc44.hma_oss.ui.redesign.library.resolveJoined
import org.frknkrc44.hma_oss.ui.redesign.shell.EditFeedback
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaNavigator
import org.frknkrc44.hma_oss.ui.redesign.shell.LocalReadOnly

/** A profile row of the Library: summary, usage and the out-of-sync warning. */
@Composable
fun LibraryProfileRow(item: ProfileItem, navigator: HmaNavigator?, selected: Boolean = false) {
    val resources = LocalResources.current
    ProfileRow(
        name = item.name,
        selected = selected,
        summary = ProfilesLogic.rowSubtitle(item.summary).resolveJoined(resources),
        usage = profileUsageText(item),
        warning = ProfilesLogic.outOfSyncWarning(item)?.resolve(resources),
        onClickLabel = stringResource(R.string.profiles_open, item.name),
        onClick = {
            navigator?.navigate(R.id.nav_profile_detail, ProfileDetailFragmentArgs(name = item.name).toBundle())
        },
    )
}

/**
 * Opt-in suggestion "N apps share the same setup — create a profile?". Creating asks for a name,
 * creates the profile from the first app and links the others: two repository writes (two undo
 * entries), reverted together by the snackbar's single Undo.
 */
@Composable
fun ProfileSuggestionCard(
    group: Set<String>,
    config: JsonConfig,
    feedback: EditFeedback,
    viewModel: LibraryProfilesViewModel = viewModel(),
) {
    val resources = LocalResources.current
    val readOnly = LocalReadOnly.current
    var askName by rememberSaveable { mutableStateOf(false) }
    val setup = remember(group, config, resources) {
        config.scope[group.first()]?.let { ProfilesLogic.rowSubtitle(ProfilesLogic.summaryOf(it, config)).resolveJoined(resources) }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(HmaIcons.Profile),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    resources.getQuantityString(R.plurals.profiles_suggestion_title, group.size, group.size),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() },
                )
            }
            Text(stringResource(R.string.profiles_suggestion_body), style = MaterialTheme.typography.bodyMedium)
            if (setup != null) {
                Text(stringResource(R.string.profiles_suggestion_setup, setup), style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { ProfileSuggestionSession.dismiss(group) }) {
                    Text(stringResource(R.string.profiles_suggestion_dismiss))
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { askName = true }, enabled = !readOnly) {
                    Text(stringResource(R.string.profiles_suggestion_create))
                }
            }
        }
    }

    if (askName) {
        val initial = remember(config) {
            ProfilesLogic.freeName(config.profiles.keys) { n -> resources.getString(R.string.profiles_suggestion_default_name, n) }
        }
        ListNameDialog(
            title = stringResource(R.string.profiles_suggestion_name_title),
            initialName = initial,
            confirmLabel = stringResource(R.string.profiles_suggestion_create),
            validate = viewModel::validateProfileName,
            onConfirm = { name ->
                askName = false
                viewModel.createFromGroup(name, group, feedback) { stored ->
                    resources.getQuantityString(R.plurals.profiles_suggestion_created, group.size, group.size, stored)
                }
            },
            onDismiss = { askName = false },
        )
    }
}
