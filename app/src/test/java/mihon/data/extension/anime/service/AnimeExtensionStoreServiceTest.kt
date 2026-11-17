package mihon.data.extension.anime.service

import eu.kanade.tachiyomi.network.NetworkHelper
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import mihon.domain.extension.anime.model.AnimeExtensionStore
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AnimeExtensionStoreServiceTest {

    private val service = AnimeExtensionStoreService(
        network = mockk<NetworkHelper>(relaxed = true),
        json = Json { ignoreUnknownKeys = true },
        protoBuf = ProtoBuf,
    )

    @Test
    fun `repository index must use HTTPS`() = runTest {
        val result = service.fetch("http://extensions.example/repo.json")

        assertTrue(result.isFailure)
    }

    @Test
    fun `extension catalog URL must use HTTPS`() = runTest {
        val store = AnimeExtensionStore(
            indexUrl = "https://extensions.example/index.json",
            name = "Test",
            badgeLabel = "",
            signingKey = "NO_SIGNING_KEY",
            contact = AnimeExtensionStore.Contact(
                website = "https://extensions.example",
                discord = null,
            ),
            isLegacy = false,
            extensionListUrl = "http://extensions.example/catalog.json",
        )

        val result = service.getExtensions(store)

        assertTrue(result.isFailure)
    }
}
