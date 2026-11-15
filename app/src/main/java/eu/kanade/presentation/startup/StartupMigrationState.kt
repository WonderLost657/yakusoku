package eu.kanade.presentation.startup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.CancellationException
import mihon.core.migration.Migrator

/** This waiter belongs to composition; the migration belongs to the application. */
@Composable
internal fun rememberStartupMigration(awaitMigration: suspend () -> Boolean = { Migrator.await() }): Result<Boolean>? {
    val result by produceState<Result<Boolean>?>(null) {
        try {
            value = Result.success(awaitMigration())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            value = Result.failure(e)
        }
    }
    return result
}
