package eu.kanade.presentation.more.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.presentation.theme.CinematicOutlinedButton
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicOutlinedTextFieldColors
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.extension.InstallStep
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import kotlinx.coroutines.launch
import mihon.domain.extension.anime.interactor.GetAnimeExtensionStores
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
fun ExtensionInstallationStep(
    onNext: () -> Unit,
    onGoToStoreSetup: () -> Unit,
) {
    val extensionManager = remember { Injekt.get<AnimeExtensionManager>() }
    val getAnimeExtensionStores = remember { Injekt.get<GetAnimeExtensionStores>() }

    val installedExtensions by extensionManager.installedExtensionsFlow.collectAsState()
    val availableExtensions by extensionManager.availableExtensionsFlow.collectAsState()
    val untrustedExtensions by extensionManager.untrustedExtensionsFlow.collectAsState()
    val stores by getAnimeExtensionStores.subscribe().collectAsState(emptyList())

    var searchQuery by remember { mutableStateOf("") }
    var selectedLang by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val installSteps = remember { mutableStateMapOf<String, InstallStep>() }
    val scope = rememberCoroutineScope()

    val allLanguages = remember(availableExtensions, installedExtensions) {
        val langs = (availableExtensions.map { it.lang } + installedExtensions.map { it.lang })
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
        listOf("all") + langs
    }

    val filteredAvailable = remember(availableExtensions, searchQuery, selectedLang) {
        availableExtensions.filter { ext ->
            val matchesQuery = searchQuery.isBlank() ||
                ext.name.contains(searchQuery, ignoreCase = true) ||
                ext.pkgName.contains(searchQuery, ignoreCase = true)
            val matchesLang = selectedLang == null ||
                selectedLang == "all" ||
                ext.lang.equals(selectedLang, ignoreCase = true)
            matchesQuery && matchesLang
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CinematicTokens.Canvas)
            .padding(24.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            Spacer(modifier = Modifier.size(20.dp))

            Text(
                text = "Install extensions",
                style = CinematicTokens.HeadlineMediumStyle,
                fontWeight = FontWeight.Bold,
                color = CinematicTokens.TextPrimary,
            )

            Text(
                text = "Discover and install community extensions to connect sources to Yakusoku.",
                style = CinematicTokens.BodyLargeStyle,
                color = CinematicTokens.TextSecondary,
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
            )

            if (errorMessage != null) {
                Surface(
                    shape = CinematicTokens.ShapeCard,
                    color = CinematicTokens.Surface,
                    border = BorderStroke(1.dp, CinematicTokens.Error.copy(alpha = 0.5f)),
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                ) {
                    Text(
                        text = errorMessage ?: "",
                        style = CinematicTokens.BodyMediumStyle,
                        color = CinematicTokens.Error,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search extensions...") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "Search",
                        tint = CinematicTokens.TextSecondary,
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Outlined.Clear,
                                contentDescription = "Clear search",
                                tint = CinematicTokens.TextSecondary,
                            )
                        }
                    }
                },
                singleLine = true,
                colors = cinematicOutlinedTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
            )

            // Language Filter Chips
            if (allLanguages.size > 1) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                ) {
                    items(allLanguages) { lang ->
                        val isSelected = (lang == "all" && selectedLang == null) || selectedLang == lang
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedLang = if (lang == "all") null else lang
                            },
                            label = { Text(if (lang == "all") "All Languages" else lang.uppercase()) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinematicTokens.AccentGold,
                                selectedLabelColor = CinematicTokens.OnAccent,
                                containerColor = CinematicTokens.Surface,
                                labelColor = CinematicTokens.TextSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = CinematicTokens.Divider,
                                selectedBorderColor = CinematicTokens.AccentGold,
                            ),
                        )
                    }
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                // Section 1: Installed Extensions
                item {
                    Text(
                        text = "Installed Extensions (${installedExtensions.size + untrustedExtensions.size})",
                        style = CinematicTokens.TitleMediumStyle.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = CinematicTokens.AccentGold,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }

                if (installedExtensions.isEmpty() && untrustedExtensions.isEmpty()) {
                    item {
                        Surface(
                            shape = CinematicTokens.ShapeCard,
                            color = CinematicTokens.Surface,
                            border = BorderStroke(1.dp, CinematicTokens.Divider),
                            shadowElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "No anime extensions currently installed.",
                                style = CinematicTokens.BodyMediumStyle,
                                color = CinematicTokens.TextSecondary,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    items(installedExtensions, key = { "installed_${it.pkgName}" }) { installed ->
                        Surface(
                            shape = CinematicTokens.ShapeCard,
                            color = CinematicTokens.Surface,
                            border = BorderStroke(1.dp, CinematicTokens.Divider),
                            shadowElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(CinematicTokens.ElevatedSurface),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_extension_24dp),
                                        contentDescription = null,
                                        tint = CinematicTokens.AccentGold,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 12.dp),
                                ) {
                                    Text(
                                        text = installed.name,
                                        style = CinematicTokens.AnimeTitleSmallStyle,
                                        fontWeight = FontWeight.SemiBold,
                                        color = CinematicTokens.TextPrimary,
                                    )
                                    Text(
                                        text = "v${installed.versionName} • ${installed.lang.uppercase()}",
                                        style = CinematicTokens.BodySmallStyle.copy(fontFeatureSettings = "tnum"),
                                        color = CinematicTokens.TextSecondary,
                                    )
                                }

                                Text(
                                    text = "Installed",
                                    style = CinematicTokens.LabelTagStyle,
                                    color = CinematicTokens.AccentGold,
                                    modifier = Modifier
                                        .background(
                                            CinematicTokens.AccentGold.copy(alpha = 0.14f),
                                            shape = CinematicTokens.ShapeSmall,
                                        )
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    items(untrustedExtensions, key = { "untrusted_${it.pkgName}" }) { untrusted ->
                        Surface(
                            shape = CinematicTokens.ShapeCard,
                            color = CinematicTokens.Surface,
                            border = BorderStroke(1.dp, CinematicTokens.Error.copy(alpha = 0.45f)),
                            shadowElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = untrusted.name,
                                        style = CinematicTokens.AnimeTitleSmallStyle,
                                        fontWeight = FontWeight.SemiBold,
                                        color = CinematicTokens.TextPrimary,
                                    )
                                    Text(
                                        text = "v${untrusted.versionName} • Untrusted Extension",
                                        style = CinematicTokens.BodySmallStyle.copy(fontFeatureSettings = "tnum"),
                                        color = CinematicTokens.Error,
                                    )
                                }

                                CinematicPrimaryButton(
                                    text = "Trust",
                                    onClick = {
                                        scope.launch {
                                            try {
                                                extensionManager.trust(untrusted)
                                            } catch (e: Exception) {
                                                errorMessage = e.message ?: "Failed to trust extension."
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

                // Section 2: Available Extensions / Store Extensions
                item {
                    Text(
                        text = "Available Extensions (${filteredAvailable.size})",
                        style = CinematicTokens.TitleMediumStyle.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = CinematicTokens.AccentGold,
                        modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
                    )
                }

                if (stores.isEmpty()) {
                    item {
                        Surface(
                            shape = CinematicTokens.ShapeCard,
                            color = CinematicTokens.Surface,
                            border = BorderStroke(1.dp, CinematicTokens.Divider),
                            shadowElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "No extension stores configured.",
                                    style = CinematicTokens.AnimeTitleSmallStyle,
                                    fontWeight = FontWeight.Bold,
                                    color = CinematicTokens.TextPrimary,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text =
                                    "Add an extension store repository to discover and install available " +
                                        "extensions.",
                                    style = CinematicTokens.BodySmallStyle,
                                    color = CinematicTokens.TextSecondary,
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                CinematicOutlinedButton(
                                    text = "Set Up Extension Store",
                                    onClick = onGoToStoreSetup,
                                )
                            }
                        }
                    }
                } else if (filteredAvailable.isEmpty()) {
                    item {
                        Surface(
                            shape = CinematicTokens.ShapeCard,
                            color = CinematicTokens.Surface,
                            border = BorderStroke(1.dp, CinematicTokens.Divider),
                            shadowElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text =
                                if (searchQuery
                                        .isNotBlank()
                                ) {
                                    "No extensions found matching " +
                                        "'$searchQuery'."
                                } else {
                                    "No available extensions found in configured " +
                                        "stores."
                                },
                                style = CinematicTokens.BodyMediumStyle,
                                color = CinematicTokens.TextSecondary,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    items(filteredAvailable, key = { "available_${it.pkgName}" }) { available ->
                        val isAlreadyInstalled = installedExtensions.any { it.pkgName == available.pkgName }
                        val currentStep = installSteps[available.pkgName] ?: InstallStep.Idle

                        Surface(
                            shape = CinematicTokens.ShapeCard,
                            color = CinematicTokens.Surface,
                            border = BorderStroke(1.dp, CinematicTokens.Divider),
                            shadowElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(CinematicTokens.ElevatedSurface),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (available.iconUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = available.iconUrl,
                                            contentDescription = available.name,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.size(32.dp),
                                        )
                                    } else {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_extension_24dp),
                                            contentDescription = null,
                                            tint = CinematicTokens.AccentGold,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 12.dp),
                                ) {
                                    Text(
                                        text = available.name,
                                        style = CinematicTokens.AnimeTitleSmallStyle,
                                        fontWeight = FontWeight.SemiBold,
                                        color = CinematicTokens.TextPrimary,
                                    )
                                    Text(
                                        text =
                                        "v${available.versionName} • ${available.lang.uppercase()} • " +
                                            "${available.store.name}",
                                        style = CinematicTokens.BodySmallStyle.copy(fontFeatureSettings = "tnum"),
                                        color = CinematicTokens.TextSecondary,
                                    )
                                }

                                when {
                                    isAlreadyInstalled || currentStep == InstallStep.Installed -> {
                                        CinematicOutlinedButton(
                                            text = "Installed",
                                            icon = Icons.Outlined.Check,
                                            onClick = {},
                                            enabled = false,
                                        )
                                    }
                                    currentStep == InstallStep.Pending ||
                                        currentStep == InstallStep.Downloading ||
                                        currentStep == InstallStep.Installing -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = CinematicTokens.AccentGold,
                                            )
                                            Spacer(modifier = Modifier.size(8.dp))
                                            Text(
                                                text = when (currentStep) {
                                                    InstallStep.Downloading -> "Downloading"
                                                    InstallStep.Installing -> "Installing"
                                                    else -> "Pending"
                                                },
                                                style = CinematicTokens.BodySmallStyle,
                                                color = CinematicTokens.AccentGold,
                                            )
                                        }
                                    }
                                    else -> {
                                        CinematicPrimaryButton(
                                            text = "Install",
                                            icon = Icons.Outlined.Download,
                                            onClick = {
                                                errorMessage = null
                                                scope.launch {
                                                    installSteps[available.pkgName] = InstallStep.Pending
                                                    try {
                                                        extensionManager.installExtension(available).collect { step ->
                                                            installSteps[available.pkgName] = step
                                                        }
                                                    } catch (e: Exception) {
                                                        installSteps[available.pkgName] = InstallStep.Error
                                                        errorMessage = e.message
                                                            ?: "Failed to install ${available.name}"
                                                    }
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            CinematicPrimaryButton(
                text = "Continue",
                onClick = onNext,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = "Extensions are optional. You can install extensions later in Extensions tab.",
                style = CinematicTokens.BodySmallStyle,
                color = CinematicTokens.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
        }
    }
}
