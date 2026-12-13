package io.github.howard20181.hyperos.fcmlive

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

// Public GitHub display names. Use the login when no display name is published.
private data class Contributor(val login: String, val name: String = login, val avatar: Int? = null)

private val contributors = listOf(
    Contributor("miaonai", "MiaoNai", R.drawable.avatar_miaonai),
    Contributor("Howard20181", "Howard Wu"),
    Contributor("zuohl"),
    Contributor("793354162"),
    Contributor("E3N-glotm", "E3N"),
)

private data class Project(val name: String, val repository: String, val license: ProjectLicense)

private val libraries = listOf(
    Project("MIUIX", "compose-miuix-ui/miuix", ProjectLicense.Apache),
    Project("libxposed API", "libxposed/api", ProjectLicense.Apache),
    Project("libxposed Service", "libxposed/service", ProjectLicense.Apache),
    Project("AndroidX · Jetpack Compose", "androidx/androidx", ProjectLicense.Apache),
    Project("Compose Multiplatform", "JetBrains/compose-multiplatform", ProjectLicense.Apache),
    Project("Kotlin", "JetBrains/kotlin", ProjectLicense.Apache),
    Project("kotlinx.coroutines", "Kotlin/kotlinx.coroutines", ProjectLicense.Apache),
    Project("kotlinx.serialization", "Kotlin/kotlinx.serialization", ProjectLicense.Apache),
    Project("MaterialKolor", "jordond/MaterialKolor", ProjectLicense.Mit),
    Project("Material Color Utilities", "material-foundation/material-color-utilities", ProjectLicense.Apache),
)

private val references = listOf(
    Project("InstallerX-Revived", "wxxsfxyzm/InstallerX-Revived", ProjectLicense.Gpl),
    Project("Sui", "XiaoTong6666/Sui", ProjectLicense.Gpl),
    Project("fcmfix", "kooritea/fcmfix", ProjectLicense.Mit),
    Project("REAREye", "killerprojecte/REAREye", ProjectLicense.Gpl),
)

private val upstream = listOf(
    Project("Howard20181/HyperOS_FCM_Live", "Howard20181/HyperOS_FCM_Live", ProjectLicense.Gpl),
    Project("billtv/HyperOS_FCM_Live", "billtv/HyperOS_FCM_Live", ProjectLicense.Gpl),
)

@Composable
internal fun CreditsPage(
    back: () -> Unit,
    showContributors: () -> Unit,
    showLicense: (ProjectLicense) -> Unit,
    open: (External) -> Unit,
) {
    Page(stringResource(R.string.credits), back) {
        item {
            Card(group) {
                ArrowPreference(title = stringResource(R.string.contributors), onClick = showContributors)
            }
        }
        item {
            SmallTitle(stringResource(R.string.third_party_licenses))
            Card(group) {
                ProjectLicense.entries.forEach { license ->
                    ArrowPreference(title = license.title, onClick = { showLicense(license) })
                }
            }
        }
        projects(R.string.projects, libraries, open)
        projects(R.string.thanks, references, open)
        projects(R.string.upstream, upstream, open)
    }
}

private fun LazyListScope.projects(label: Int, entries: List<Project>, open: (External) -> Unit) {
    item(key = label, contentType = "heading") { SmallTitle(stringResource(label)) }
    itemsIndexed(entries, key = { _, entry -> entry.repository }, contentType = { _, _ -> "project" }) { index, project ->
        val top = if (index == 0) CardDefaults.CornerRadius else 0.dp
        val last = index == entries.lastIndex
        val bottom = if (last) CardDefaults.CornerRadius else 0.dp
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = if (last) 12.dp else 0.dp)
            .clip(RoundedCornerShape(top, top, bottom, bottom))
            .background(MiuixTheme.colorScheme.surfaceContainer)) {
            ArrowPreference(
                title = project.name,
                summary = project.license.title,
                onClick = { open(External.GitHub(project.repository)) },
            )
        }
    }
}

@Composable
internal fun ContributorsPage(back: () -> Unit, open: (External) -> Unit) {
    Page(stringResource(R.string.contributors), back) {
        item {
            Card(group) {
                contributors.forEach { person ->
                    ArrowPreference(
                        title = person.name,
                        summary = "@${person.login}",
                        startAction = person.avatar?.let { avatar ->
                            @Composable {
                                Image(painterResource(avatar), null,
                                    Modifier.padding(end = 6.dp).size(44.dp).clip(CircleShape))
                            }
                        },
                        onClick = { open(External.GitHub(person.login)) },
                    )
                }
            }
        }
    }
}
