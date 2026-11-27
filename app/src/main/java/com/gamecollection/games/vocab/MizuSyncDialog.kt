package com.gamecollection.games.vocab

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun MizuSyncDialog(
    sync: MizuVocabSync,
    selectedBookId: String?,
    pendingWords: Int,
    fileLoading: Boolean,
    fileError: String?,
    onSignIn: (String, String, String, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit,
    onOpenBook: (MizuCloudBook) -> Unit,
    onImportFile: () -> Unit,
    onMerge: (MizuCloudBook) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var keep by remember { mutableStateOf(true) }
    var configError by remember { mutableStateOf<String?>(null) }
    val configPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            try {
                val imported = withContext(Dispatchers.IO) {
                    MizuFirebaseConfig.parse(readVocabText(context, uri, 12_000)).asJson().toString(2)
                }
                config = imported
                configError = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                configError = "无法导入配置，请选择 Mizu 使用的网页 Firebase 配置文件。"
            }
        }
    }
    val identity = sync.session
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Firebase 词本同步") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (sync.busy || fileLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                sync.error?.let { Text(it, color = colors.error) }
                sync.notice?.let { Text(it, color = colors.primary) }
                if (identity == null) {
                    Text("导入 Mizu Web 使用的 firebaseConfig，再用同一 Firebase 邮箱和密码登录。")
                    OutlinedTextField(
                        value = config,
                        onValueChange = { if (it.length <= 12_000) config = it },
                        label = { Text("网页 firebaseConfig") },
                        enabled = !sync.busy,
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = { configPicker.launch("*/*") }, enabled = !sync.busy) {
                        Text("导入配置文件")
                    }
                    configError?.let { Text(it, color = colors.error) }
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Firebase 邮箱") },
                        enabled = !sync.busy,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("密码") },
                        enabled = !sync.busy,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = keep, onCheckedChange = { keep = it }, enabled = !sync.busy)
                        Text("在此设备保持登录")
                    }
                } else {
                    Text(identity.email)
                    Text(identity.config.projectId, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onRefresh, enabled = !sync.busy) { Text("立即同步") }
                        TextButton(onClick = onSignOut, enabled = !sync.busy) { Text("退出登录") }
                    }
                    sync.library?.customBooksMessage?.let {
                        Text("网页自建词本暂不可用。$it", color = colors.error)
                    }
                    TextButton(onClick = onImportFile, enabled = !sync.busy && !fileLoading) { Text("选择词库文件") }
                    fileError?.let { Text(it, color = colors.error) }
                    if (pendingWords > 0) Text("已选择 $pendingWords 条词条，请选择要合并的云端词本。")
                    sync.library?.books.orEmpty().forEach { book ->
                        HorizontalDivider()
                        Text(book.name + " · " + book.words.size + " 词", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onOpenBook(book) }, enabled = !fileLoading) {
                                Text(if (book.id == selectedBookId) "继续使用" else "使用词本")
                            }
                            if (pendingWords > 0) {
                                TextButton(onClick = { onMerge(book) }, enabled = !sync.busy && !fileLoading) { Text("合并导入") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (identity == null) {
                TextButton(
                    enabled = !sync.busy && config.isNotBlank() && email.isNotBlank() && password.isNotEmpty(),
                    onClick = {
                        val enteredPassword = password
                        password = ""
                        onSignIn(config, email, enteredPassword, keep)
                    }
                ) { Text("登录") }
            } else {
                TextButton(onClick = onDismiss) { Text("完成") }
            }
        },
        dismissButton = {
            if (identity == null) TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}
