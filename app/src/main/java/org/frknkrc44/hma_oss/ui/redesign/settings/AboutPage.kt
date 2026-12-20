package org.frknkrc44.hma_oss.ui.redesign.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import icu.nullptr.hidemyapplist.MyApp.Companion.hmaApp
import icu.nullptr.hidemyapplist.data.AppConstants
import icu.nullptr.hidemyapplist.util.PackageHelper.findEnabledAppComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.components.SectionHeader
import org.frknkrc44.hma_oss.ui.compose.components.SettingRow
import org.frknkrc44.hma_oss.ui.compose.components.SettingRowTrailing
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaNavigator
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberHmaNavigator
import org.json.JSONObject
import org.frknkrc44.hma_oss.common.BuildConfig as CommonBuildConfig

private data class Contributor(
    @param:DrawableRes val avatar: Int,
    val name: String,
    @param:StringRes val role: Int,
    val url: String? = null,
    val sponsorUrl: String? = null,
)

private data class OpenSourceLibrary(val name: String, @param:StringRes val license: Int, val url: String)

private const val GITHUB_URL = "https://github.com/frknkrc44/HMA-OSS"
private const val TELEGRAM_URL = "https://t.me/aerathfuns"

private val hmaOssContributors = listOf(
    Contributor(R.drawable.cont_fk, "frknkrc44", R.string.about_v2_role_hma_oss_developer, "https://github.com/frknkrc44", "https://github.com/sponsors/frknkrc44"),
    Contributor(R.drawable.cont_oukaromf, "OukaroMF", R.string.about_v2_role_hma_oss_icon_designer, "https://github.com/OukaroMF"),
    Contributor(R.drawable.cont_chunqiu, "longze", R.string.about_v2_role_hma_oss_contributor),
    Contributor(R.drawable.cont_zaptyp, "Silvarkyy", R.string.about_v2_role_hma_oss_contributor, "https://github.com/Zaptyp"),
)

private val hmaContributors = listOf(
    Contributor(R.drawable.cont_nullptr, "nullptr", R.string.about_v2_role_hma_developer, "https://github.com/Dr-TSNG"),
    Contributor(R.drawable.cont_k, "Ketal", R.string.about_v2_role_hma_collaborator, "https://github.com/keta1"),
    Contributor(R.drawable.cont_aviraxp, "aviraxp", R.string.about_v2_role_hma_collaborator, "https://github.com/aviraxp"),
    Contributor(R.drawable.cont_icon_designer, "辉少菌", R.string.about_v2_role_hma_icon_designer, "http://www.coolapk.com/u/1560270"),
    Contributor(R.drawable.cont_cpp_master, "LoveSy", R.string.about_v2_role_hma_idea_provider, "https://github.com/yujincheng08"),
)

private val libraries = listOf(
    OpenSourceLibrary("ZygoteLoader (fork)", R.string.about_v2_license_mit, "https://github.com/aerath-stuff/ZygoteLoader"),
    OpenSourceLibrary("AndroidVMTools (fork)", R.string.about_v2_license_mit, "https://github.com/aerath-stuff/AndroidVMTools"),
    OpenSourceLibrary("PanamaPort (fork)", R.string.about_v2_license_mit, "https://github.com/aerath-stuff/PanamaPort"),
    OpenSourceLibrary("Coil", R.string.about_v2_license_apache, "https://github.com/coil-kt/coil"),
)

/** Name to avatar URL from the generated `translators.json` asset, sorted case-insensitively. */
private fun readTranslators(): List<Pair<String, String>> = runCatching {
    val json = JSONObject(hmaApp.assets.open("translators.json").use { String(it.readBytes()) })
    json.keys().asSequence()
        .sortedWith { a, b -> a.lowercase().compareTo(b.lowercase()) }
        .map { it to json.getString(it) }
        .toList()
}.getOrDefault(emptyList())

/** Credits and links, ported from the legacy About screen. */
@Composable
fun AboutPage(internetEnabled: Boolean, padding: PaddingValues) {
    val navigator = rememberHmaNavigator()
    var showOriginal by rememberSaveable { mutableStateOf(false) }
    val translators by produceState(emptyList<Pair<String, String>>()) {
        value = withContext(Dispatchers.IO) { readTranslators() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding),
    ) {
        AboutHeader(navigator)

        AboutText(stringResource(R.string.title_about), stringResource(R.string.about_description))
        AboutText(stringResource(R.string.title_about_fork), stringResource(R.string.about_fork_description))

        SectionHeader(stringResource(R.string.about_developer))
        hmaOssContributors.forEach { ContributorRow(it, navigator) }
        SettingRow(
            title = stringResource(R.string.about_v2_original_developers),
            trailing = SettingRowTrailing.None,
            onClickLabel = stringResource(
                if (showOriginal) R.string.about_v2_hide_original_developers else R.string.about_v2_show_original_developers,
            ),
            onClick = { showOriginal = !showOriginal },
            icon = painterResource(R.drawable.keyboard_arrow_down_24px),
        )
        if (showOriginal) hmaContributors.forEach { ContributorRow(it, navigator) }

        if (translators.isNotEmpty()) {
            SectionHeader(stringResource(R.string.about_translator))
            translators.forEach { (name, avatarUrl) ->
                PersonRow(
                    name = name,
                    role = null,
                    avatar = {
                        if (internetEnabled) {
                            AsyncImage(
                                model = avatarUrl,
                                contentDescription = null,
                                placeholder = painterResource(R.drawable.outline_info_24),
                                modifier = Modifier
                                    .size(HmaDimens.AppIconSize)
                                    .clip(CircleShape),
                            )
                        }
                    },
                )
            }
        }

        SectionHeader(stringResource(R.string.about_open_source))
        libraries.forEach { library ->
            SettingRow(
                title = library.name,
                summary = stringResource(library.license),
                onClick = { navigator?.openUri(library.url.toUri()) },
            )
        }
    }
}

@Composable
private fun AboutHeader(navigator: HmaNavigator?) {
    val context = LocalContext.current
    val iconRes = findEnabledAppComponent(context)?.let { component ->
        AppConstants.allAppIcons.firstOrNull { it.second == component.className }?.first
    } ?: R.mipmap.ic_launcher
    Column(
        Modifier
            .fillMaxWidth()
            .padding(HmaDimens.ScreenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        rememberDrawableBitmap(iconRes, 72.dp)?.let {
            Image(bitmap = it, contentDescription = null, modifier = Modifier.size(72.dp))
        }
        Text(
            stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            CommonBuildConfig.APP_VERSION_NAME,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.about_support),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 8.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { navigator?.openUri(GITHUB_URL.toUri()) }) {
                Text(stringResource(R.string.about_v2_link_github))
            }
            FilledTonalButton(onClick = { navigator?.openUri(TELEGRAM_URL.toUri()) }) {
                Text(stringResource(R.string.about_v2_link_telegram))
            }
        }
    }
}

@Composable
private fun AboutText(title: String, body: String) {
    SectionHeader(title)
    Text(
        body.trim(),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(horizontal = HmaDimens.ScreenPadding, vertical = 4.dp),
    )
}

@Composable
private fun ContributorRow(contributor: Contributor, navigator: HmaNavigator?) {
    PersonRow(
        name = contributor.name,
        role = stringResource(contributor.role),
        avatar = {
            Image(
                painter = painterResource(contributor.avatar),
                contentDescription = null,
                modifier = Modifier
                    .size(HmaDimens.AppIconSize)
                    .clip(CircleShape),
            )
        },
        trailing = {
            contributor.sponsorUrl?.let { url ->
                IconButton(onClick = { navigator?.openUri(url.toUri()) }) {
                    Icon(
                        painter = painterResource(R.drawable.volunteer_activism_24px),
                        contentDescription = stringResource(R.string.about_v2_sponsor, contributor.name),
                    )
                }
            }
            contributor.url?.let { url ->
                IconButton(onClick = { navigator?.openUri(url.toUri()) }) {
                    Icon(
                        painter = painterResource(R.drawable.outline_info_24),
                        contentDescription = stringResource(R.string.about_v2_open_profile, contributor.name),
                    )
                }
            }
        },
    )
}

@Composable
private fun PersonRow(
    name: String,
    role: String?,
    avatar: @Composable () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = HmaDimens.RowMinHeightOneLine)
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(HmaDimens.AppIconSize), contentAlignment = Alignment.Center) { avatar() }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            if (role != null) {
                Text(role, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        trailing()
    }
}
