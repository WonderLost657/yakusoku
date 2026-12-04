package eu.kanade.presentation.more.onboarding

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import kotlinx.coroutines.launch
import mihon.domain.extension.anime.interactor.AddAnimeExtensionStore
import mihon.domain.extension.anime.interactor.GetAnimeExtensionStores
import mihon.domain.extension.anime.interactor.RemoveAnimeExtensionStore
import mihon.domain.extension.anime.interactor.UpdateAnimeExtensionStores
import mihon.domain.extension.anime.model.AnimeExtensionStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

data class SuggestedExtensionStore(
    val name: String,
    val maintainer: String,
    val description: String,
    val status: String,
    val extensionType: String,
    val indexUrl: String,
)

val CURATED_SUGGESTED_STORES = listOf(
    SuggestedExtensionStore(
        name = "Aniyomi Community Extensions",
        maintainer = "Community Contributors",
        description = "Community-maintained anime extensions repository for Aniyomi and Yakusoku.",
        status = "Community",
        extensionType = "Anime Extensions",
        indexUrl = "https://raw.githubusercontent.com/aniyomiorg/aniyomi-extensions/repo/index.min.json",
    ),
)

@Composable
fun ExtensionStoreSetupStep(
    onNext: () -> Unit,
) {
    val getAnimeExtensionStores = remember { Injekt.get<GetAnimeExtensionStores>() }
    val addAnimeExtensionStore = remember { Injekt.get<AddAnimeExtensionStore>() }
    val removeAnimeExtensionStore = remember { Injekt.get<RemoveAnimeExtensionStore>() }
    val updateAnimeExtensionStores = remember { Injekt.get<UpdateAnimeExtensionStores>() }
    val extensionManager = remember { Injekt.get<AnimeExtensionManager>() }

    val stores by getAnimeExtensionStores.subscribe().collectAsState(emptyList())

    val scope = rememberCoroutineScope()
    var customUrlText by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isAdding by remember { mutableStateOf(false) }

    fun addRepositoryUrl(url: String) {
        val trimmed = url.trim()
        if (trimmed.isBlank()) {
            errorMessage = "Repository URL cannot be empty."
            return
        }
        if (!trimmed.startsWith("https://", ignoreCase = true)) {
            errorMessage = "Repository URL must use HTTPS."
            return
        }
        if (stores.any { it.indexUrl.equals(trimmed, ignoreCase = true) }) {
            errorMessage = "Repository is already added."
            return
        }

        isAdding = true
        errorMessage = null
        scope.launch {
            try {
                val result = addAnimeExtensionStore(trimmed)
                result.getOrThrow()
                updateAnimeExtensionStores()
                extensionManager.findAvailableExtensions()
                customUrlText = ""
            } catch (e: Exception) {
                errorMessage = e.message ?: "Failed to add repository."
            } finally {
                isAdding = false
            }
        }
    }

    fun removeRepositoryUrl(indexUrl: String) {
        errorMessage = null
        scope.launch {
            try {
                removeAnimeExtensionStore(indexUrl)
                updateAnimeExtensionStores()
                extensionManager.findAvailableExtensions()
            } catch (e: Exception) {
                errorMessage = e.message ?: "Failed to remove repository."
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            Spacer(modifier = Modifier.size(32.dp))

            Text(
                text = "Find your sources",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = "Configure extension stores to discover and install community-maintained anime extensions.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
            )

            if (errorMessage != null) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    Text(
                        text = errorMessage ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.weight(1f)
            ) {
                // Section 1: Suggested Stores
                item {
                    Text(
                        text = "Suggested Stores",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = CinematicTokens.AccentGold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                items(CURATED_SUGGESTED_STORES) { suggested ->
                    val isAdded = stores.any { it.indexUrl.equals(suggested.indexUrl, ignoreCase = true) }

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = suggested.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Text(
                                    text = suggested.status,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .background(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                            shape = MaterialTheme.shapes.extraSmall
                                        )
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }

                            Text(
                                text = "By ${suggested.maintainer} • ${suggested.extensionType}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.padding(top = 2.dp)
                            )

                            Text(
                                text = suggested.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f),
                                modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
                            )

                            if (isAdded) {
                                OutlinedButton(
                                    onClick = {},
                                    enabled = false,
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Added")
                                }
                            } else {
                                Button(
                                    onClick = { addRepositoryUrl(suggested.indexUrl) },
                                    enabled = !isAdding,
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Add Store")
                                }
                            }
                        }
                    }
                }

                // Section 2: Configured Stores
                item {
                    Text(
                        text = "Configured Stores (${stores.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = CinematicTokens.AccentGold,
                        modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
                    )
                }

                if (stores.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No extension stores configured yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(stores, key = { it.indexUrl }) { store ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = store.name.ifBlank { "Extension Store" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = store.indexUrl,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                }

                                IconButton(
                                    onClick = { removeRepositoryUrl(store.indexUrl) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "Remove Repository",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                // Section 3: Add Custom Repository
                item {
                    Text(
                        text = "Add Custom Repository",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = CinematicTokens.AccentGold,
                        modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
                    )

                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customUrlText,
                            onValueChange = { customUrlText = it },
                            label = { Text("Repository Index URL (HTTPS)") },
                            placeholder = { Text("https://example.com/repo/index.min.json") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = { addRepositoryUrl(customUrlText) },
                            enabled = customUrlText.isNotBlank() && !isAdding,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Add Custom Repository")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onNext,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = "Continue", modifier = Modifier.padding(vertical = 8.dp))
            }

            Text(
                text = "Extension stores are optional. You can configure repositories later in Settings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            )
        }
    }
}
