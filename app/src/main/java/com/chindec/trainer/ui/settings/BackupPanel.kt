package com.chindec.trainer.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.chindec.trainer.AppContainer
import com.chindec.trainer.R
import com.chindec.trainer.data.BackupException
import com.chindec.trainer.data.BackupInfo
import com.chindec.trainer.data.LoadedBackup
import com.chindec.trainer.ui.components.Panel
import com.chindec.trainer.ui.components.fmtDateTime
import com.chindec.trainer.ui.theme.AppTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val BACKUP_MIME = "application/octet-stream"
private const val RESTART_DELAY_MS = 1500L

/** Saves everything to one file (Drive, Downloads…) and restores it after a reinstall or on a new phone. */
@Composable
fun BackupPanel(container: AppContainer, lastBackupAt: Long) {
    val app = LocalContext.current.applicationContext
    var busy by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf<LoadedBackup?>(null) }

    fun toast(@StringRes res: Int) = Toast.makeText(app, res, Toast.LENGTH_LONG).show()

    // In the app scope: leaving the screen or turning the phone must not cut a backup in half.
    fun work(block: suspend () -> Unit) {
        busy = true
        container.appScope.launch(Dispatchers.Main) {
            try {
                block()
            } finally {
                busy = false
            }
        }
    }

    fun pick(@StringRes failure: Int, launch: () -> Unit) {
        try {
            launch()
        } catch (e: ActivityNotFoundException) {
            toast(failure)
        }
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_MIME)) { uri ->
        if (uri != null) {
            work {
                val ok = try {
                    container.backup.write { app.contentResolver.openOutputStream(uri) }
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    false
                }
                toast(if (ok) R.string.backup_saved else R.string.backup_failed)
            }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            work {
                try {
                    loaded = container.backup.read { app.contentResolver.openInputStream(uri) }
                } catch (e: BackupException) {
                    toast(
                        when (e.reason) {
                            BackupException.Reason.NOT_A_BACKUP -> R.string.restore_not_backup
                            BackupException.Reason.NEWER_VERSION -> R.string.restore_newer
                            BackupException.Reason.READ_FAILED -> R.string.restore_read_failed
                        },
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    toast(R.string.restore_failed)
                }
            }
        }
    }

    BackupPanelContent(
        lastBackupAt = lastBackupAt,
        busy = busy,
        onRestore = { pick(R.string.restore_read_failed) { open.launch(arrayOf("*/*")) } },
        onBackup = { pick(R.string.backup_failed) { save.launch(backupFileName()) } },
    )

    loaded?.let { backup ->
        RestoreDialog(
            info = backup.info,
            onConfirm = {
                loaded = null
                work {
                    try {
                        container.backup.restore(backup)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        toast(R.string.restore_failed)
                        return@work
                    }
                    toast(R.string.restore_done)
                    delay(RESTART_DELAY_MS)
                    restartApp(app)
                }
            },
            onDismiss = { loaded = null },
        )
    }
}

@Composable
fun BackupPanelContent(lastBackupAt: Long, busy: Boolean, onRestore: () -> Unit, onBackup: () -> Unit) {
    Panel(title = stringResource(R.string.backup_title)) {
        Text(stringResource(R.string.backup_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            if (lastBackupAt > 0) stringResource(R.string.backup_last, fmtDateTime(lastBackupAt)) else stringResource(R.string.backup_never),
            style = MaterialTheme.typography.bodySmall,
        )
        if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRestore, enabled = !busy, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.action_restore))
            }
            Button(onClick = onBackup, enabled = !busy, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.action_backup))
            }
        }
    }
}

@Composable
fun RestoreDialog(info: BackupInfo, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.restore_title)) },
        text = {
            Text(
                stringResource(
                    R.string.restore_text,
                    info.createdAt?.let { fmtDateTime(it) } ?: "?",
                    info.appVersion ?: "?",
                    info.profileNames.joinToString(", "),
                    info.sessions,
                    info.pulls,
                    info.customRoutines,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_restore), color = AppTheme.colors.bad) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

private fun backupFileName(): String =
    "chindec_backup_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date()) + ".chindec"

/** Starts the app afresh, so no screen keeps the replaced data in memory. */
private fun restartApp(context: Context) {
    val main = context.packageManager.getLaunchIntentForPackage(context.packageName)?.component
    if (main != null) runCatching { context.startActivity(Intent.makeRestartActivityTask(main)) }
    Runtime.getRuntime().exit(0)
}
