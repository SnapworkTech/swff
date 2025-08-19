package io.swff.android.backup


import com.squareup.moshi.JsonAdapter
import io.swff.android.data.Parser.moshi
import io.swff.android.data.Toggle
import io.swff.android.data.SwffContext
import io.swff.android.data.SwffState
import io.swff.android.logger.Logger
import io.swff.android.swffScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class BackupState(val contextId: String, val toggles: Map<String, Toggle>)

/**
 * Local backup of the last state of the Swff SDK.
 *
 * Because it only keeps the last state, it also saves the context id, and uses it to verify the context
 * is the same when loading the state from disc.
 */
class LocalBackup(
    private val localDir: File,
    private var lastContext: SwffContext? = null
) {
    companion object {
        private const val TAG = "LocalBackup"
        internal const val STATE_BACKUP_FILE = "swff_state.json"
    }
    private val backupAdapter: JsonAdapter<BackupState> = moshi.adapter(BackupState::class.java)

    fun subscribeTo(state: Flow<SwffState>) {
        swffScope.launch {
            withContext(Dispatchers.IO) {
                state.collect {
                    if (it.context != lastContext) {
                        lastContext = it.context
                        writeToDisc(it)
                    } else {
                        Logger.d(TAG,"Context unchanged, not writing to disc")
                    }
                }
            }
        }
    }

    private fun writeToDisc(state: SwffState) {
        try {
            // write only the last state
            val contextBackup = File(localDir.absolutePath, STATE_BACKUP_FILE)
            contextBackup.writeBytes(
                backupAdapter.toJson(
                    BackupState(
                        id(state.context),
                        state.toggles
                    )
                ).toByteArray(Charsets.UTF_8)
            )
            Logger.d(TAG,"Written state to ${contextBackup.absolutePath}")
        } catch (e: Exception) {
            Logger.i(TAG,"Error writing to disc", e)
        }
    }

    fun loadFromDisc(context: SwffContext): SwffState? {
        val stateBackup = File(localDir.absolutePath, STATE_BACKUP_FILE)
        try {
            if (stateBackup.exists()) {
                val backupState =
                    backupAdapter.fromJson(stateBackup.readText(Charsets.UTF_8)) ?: return null
                if (backupState.contextId != id(context)) {
                    Logger.i(TAG,"Context id mismatch, ignoring backup for context id ${backupState.contextId}")
                    return null
                }
                return SwffState(context, backupState.toggles)
            } else {
                Logger.d(TAG,"No backup found at ${stateBackup.absolutePath}")
            }
        } catch (e: Exception) {
            Logger.w(TAG,"Error loading from disc ${stateBackup.absolutePath}", e)
        }
        return null
    }

    private fun id(context: SwffContext): String {
        return context.hashCode().toString()
    }
}
