package com.nlhaiuy.nlive.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.nlhaiuy.nlive.data.Backup

@Composable
fun BackupItems(onRestored: () -> Unit) {
    val context = LocalContext.current
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)!!.use { it.write(Backup.export(context).toByteArray()) }
        }.onSuccess { toast("已备份") }.onFailure { toast("备份失败：${it.message}") }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            Backup.restore(context, text)
        }.onSuccess {
            onRestored()
            toast("已恢复")
        }.onFailure { toast("恢复失败：${it.message}") }
    }

    ListItem(
        headlineContent = { Text("备份关注和历史") },
        supportingContent = { Text("存成文件，换手机时恢复") },
        trailingContent = { TextButton(onClick = { save.launch("nlive-backup.json") }) { Text("备份") } }
    )
    ListItem(
        headlineContent = { Text("从备份恢复") },
        trailingContent = { TextButton(onClick = { load.launch(arrayOf("*/*")) }) { Text("恢复") } }
    )
}
