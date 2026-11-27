package com.cqc.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.cqc.ui.theme.MizuTheme
import com.cqc.ui.theme.CiyiColors
import com.cqc.update.DownloadedUpdate
import com.cqc.update.CiyiRelease
import com.cqc.update.CiyiUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun CiyiSettings(theme: MizuTheme, onTheme: (MizuTheme) -> Unit, onBack: () -> Unit) {
    val p = CiyiColors
    Column(Modifier.fillMaxSize().background(p.page).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
            Text("设置", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SettingsCard {
                Text("颜色主题", style = MaterialTheme.typography.titleMedium)
                MizuTheme.entries.forEach { item ->
                    Surface(onClick = { onTheme(item) }, color = if (theme == item) p.subtle else p.surface,
                        shape = RoundedCornerShape(12.dp)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(22.dp).background(item.palette.page, CircleShape))
                            Spacer(Modifier.width(10.dp))
                            Text(item.label, Modifier.weight(1f))
                            RadioButton(selected = theme == item, onClick = null)
                        }
                    }
                }
            }
            SettingsCard { UpdateSettings() }
            Text("Designed by 小程\nchengshaozhe1@gmail.com", color = p.quiet,
                style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    val p = CiyiColors
    Surface(shape = RoundedCornerShape(18.dp), color = p.surface, border = BorderStroke(1.dp, p.line)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun UpdateSettings() {
    val context = LocalContext.current
    val p = CiyiColors
    val updater = remember(context) { CiyiUpdater(context.applicationContext) }
    val version = remember(updater) { updater.versionName }
    val scope = rememberCoroutineScope()
    var available by remember { mutableStateOf<CiyiRelease?>(null) }
    var downloaded by remember { mutableStateOf<DownloadedUpdate?>(null) }
    var progress by remember { mutableFloatStateOf(-1f) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf(false) }
    val currentDownload by rememberUpdatedState(downloaded)
    DisposableEffect(Unit) { onDispose { currentDownload?.file?.delete() } }

    fun runOperation(task: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = false
        message = null
        scope.launch {
            try {
                task()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: IllegalStateException) {
                error = true
                message = failure.message ?: "更新失败，请重试。"
            } catch (_: Exception) {
                error = true
                message = "更新暂不可用，请检查网络或稍后重试。"
            } finally {
                progress = -1f
                busy = false
            }
        }
    }

    fun install() {
        val update = downloaded ?: return
        runOperation {
            updater.install(update)
            downloaded = null
            message = "已交给 Android 安装。如出现确认窗口，请按系统提示操作。"
        }
    }

    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { install() }
    val installPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (updater.canInstall()) message = "安装权限已开启，可继续安装。"
    }
    Text("软件更新", style = MaterialTheme.typography.titleMedium)
    Text("当前版本 " + version, color = p.quiet, style = MaterialTheme.typography.bodySmall)
    if (busy && progress >= 0) {
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        Text("下载中 " + (progress * 100).toInt() + "%", color = p.quiet)
    } else if (busy) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    message?.let { Text(it, color = if (error) p.danger else p.quiet, style = MaterialTheme.typography.bodySmall) }
    OutlinedButton(enabled = !busy, onClick = {
        runOperation {
            downloaded?.file?.delete()
            downloaded = null
            available = updater.check()
            message = available?.let { "发现 " + it.tag } ?: "当前已是最新版本。"
        }
    }) { Text("检查更新") }
    val release = available
    if (release != null && downloaded == null) {
        Button(enabled = !busy, onClick = {
            runOperation {
                progress = 0f
                downloaded = updater.download(release) { progress = it }
                message = "下载和签名校验完成。"
            }
        }) { Text("下载 " + release.tag) }
    }
    if (downloaded != null) {
        Button(enabled = !busy, onClick = {
            if (!updater.canInstall()) {
                runCatching { installPermission.launch(updater.installerPermission()) }
                    .onFailure { message = "请在系统设置中允许词弈安装应用。"; error = true }
            } else if (Build.VERSION.SDK_INT >= 33 && context is Activity &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                install()
            }
        }) { Text("安装并打开新版") }
    }
}

