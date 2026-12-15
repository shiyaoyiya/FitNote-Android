package com.fitnote.app.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitnote.app.cloudbackup.CloudBackupPanel
import com.fitnote.app.cloudbackup.CloudBackupViewModel
import com.fitnote.app.ui.Panel
import com.fitnote.app.ui.ScreenTitle

@Composable
fun AccountConnectionScreen(
    vm: AccountViewModel,
    onBack: () -> Unit,
    focusCloudBackupId: Long? = null,
    focusCloudBackupLabel: String = ""
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val trainingTotals by vm.trainingTotals.collectAsStateWithLifecycle()
    val cloudVm: CloudBackupViewModel = viewModel()
    val cloudState by cloudVm.state.collectAsStateWithLifecycle()
    var serverInput by remember { mutableStateOf(state.serverUrl) }
    LaunchedEffect(state.serverUrl) { serverInput = state.serverUrl }
    LaunchedEffect(state.serverUrl, state.session) {
        cloudVm.syncAccount(state.serverUrl, state.session) { expected, reason ->
            vm.invalidateCloudSession(expected, reason)
        }
    }
    LaunchedEffect(focusCloudBackupId, focusCloudBackupLabel, state.session) {
        if (focusCloudBackupId != null && state.session is SessionState.Authenticated) {
            cloudVm.focusRecord(focusCloudBackupLabel)
        }
    }
    var registerMode by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    val authenticated = state.session as? SessionState.Authenticated

    LaunchedEffect(authenticated?.session?.accessToken) {
        if (authenticated != null) {
            password = ""
            confirmPassword = ""
            vm.refreshProfile()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("返回") }
            Spacer(Modifier.weight(1f))
        }
        ScreenTitle("账号与连接", "本地训练是默认模式，账号和服务器均为可选能力")
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        Panel(Modifier.fillMaxWidth()) {
            Text("服务器连接", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "地址只影响云端请求，不会创建、覆盖或迁移本地数据库。原版后端默认端口为 8088。",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = serverInput,
                onValueChange = { serverInput = it },
                modifier = Modifier.fillMaxWidth().testTag("account-server-url"),
                label = { Text("服务器地址") },
                supportingText = {
                    Text(
                        if (serverInput.startsWith("http://", ignoreCase = true)) {
                            "HTTP 仅适用于受信任的本地网络；公网请使用 HTTPS。"
                        } else {
                            "示例：https://fitnote.example.com"
                        }
                    )
                },
                singleLine = true
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { vm.saveServer(serverInput) },
                    enabled = !state.busy,
                    modifier = Modifier.weight(1f).testTag("account-save-server")
                ) { Text("保存地址") }
                Button(
                    onClick = { vm.saveAndCheck(serverInput) },
                    enabled = !state.busy,
                    modifier = Modifier.weight(1f).testTag("account-check-server")
                ) { Text(if (state.connection is ConnectionState.Checking) "检测中…" else "保存并检测") }
            }
            ConnectionBadge(state.connection)
            Text(
                "当前模式：${if (authenticated == null) "本地模式" else "本地数据 + 已连接账号"}",
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("account-mode")
            )
        }

        Panel(Modifier.fillMaxWidth()) {
            Text("账号会话", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            when (val session = state.session) {
                SessionState.Restoring -> Text(
                    "正在从加密存储恢复会话…",
                    modifier = Modifier.testTag("account-restoring")
                )
                is SessionState.Authenticated -> {
                    Text(
                        "已登录：${session.session.user.username.ifBlank { "账号用户" }}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("account-authenticated")
                    )
                    if (session.session.user.id != null) {
                        Text("账号 ID：${session.session.user.id}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (session.session.user.emailBound) {
                        Text("邮箱：${session.session.user.emailMasked.ifBlank { "已绑定" }}")
                    } else {
                        Text("邮箱：未绑定", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        "登录不会自动上传或覆盖本地训练。令牌只保存在 Android 加密存储中，退出会清除实时会话。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AccountProfilePanel(
                        vm = vm,
                        snapshot = state.profile,
                        trainingTotals = trainingTotals,
                        busy = state.busy
                    )
                    AccountSecurityPanel(
                        vm = vm,
                        state = state,
                        session = session.session
                    )
                    OutlinedButton(
                        onClick = vm::logout,
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth().testTag("account-logout")
                    ) { Text("退出账号") }
                }
                is SessionState.SignedOut -> {
                    session.reason?.let {
                        Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.testTag("account-reason"))
                    }
                    state.profile?.takeIf { it.isCached }?.let {
                        AccountProfilePanel(
                            vm = vm,
                            snapshot = it,
                            trainingTotals = trainingTotals,
                            busy = true,
                            editable = false
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!registerMode, { registerMode = false }, label = { Text("登录") })
                        FilterChip(registerMode, { registerMode = true }, label = { Text("注册") })
                    }
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        modifier = Modifier.fillMaxWidth().testTag("account-username"),
                        label = { Text("用户名（3-30 字符）") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth().testTag("account-password"),
                        label = { Text("密码（6-30 字符）") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                    if (registerMode) {
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it },
                            modifier = Modifier.fillMaxWidth().testTag("account-confirm-password"),
                            label = { Text("确认密码") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation()
                        )
                    }
                    Button(
                        onClick = {
                            if (registerMode) {
                                vm.register(username, password, confirmPassword)
                            } else {
                                vm.login(username, password)
                            }
                        },
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth().testTag("account-submit")
                    ) { Text(if (registerMode) "注册并登录" else "登录") }
                    PasswordRecoveryPanel(vm = vm, state = state)
                }
            }
            state.message?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("account-message")
                )
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            CloudBackupPanel(
                state = cloudState,
                onRefresh = cloudVm::refresh,
                onSearch = cloudVm::search,
                onNextPage = cloudVm::nextPage,
                onPreviousPage = cloudVm::previousPage,
                onUpload = cloudVm::upload,
                onUploadIncremental = cloudVm::uploadIncremental,
                onRetryUpload = cloudVm::retryUpload,
                onDownload = cloudVm::download,
                onConfirmRestore = cloudVm::confirmRestore,
                onCancelRestore = cloudVm::cancelRestore,
                onRetryRestore = cloudVm::retryRestore,
                onRequestDelete = cloudVm::requestDelete,
                onConfirmDelete = cloudVm::confirmDelete,
                onCancelDelete = cloudVm::cancelDelete,
                onRetryDelete = cloudVm::retryDelete
            )
        }

        Panel(Modifier.fillMaxWidth()) {
            Text("离线保证", fontWeight = FontWeight.SemiBold)
            Text(
                "未登录、断网、服务器离线或退出账号时，本地训练录入、历史、统计与本地备份仍完整可用。切换服务器或退出账号不会删除本地事实。",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun ConnectionBadge(connection: ConnectionState) {
    val (label, color) = when (connection) {
        ConnectionState.Idle -> "尚未检测" to MaterialTheme.colorScheme.onSurfaceVariant
        ConnectionState.Checking -> "检测中…" to MaterialTheme.colorScheme.primary
        is ConnectionState.Online -> "在线 · ${connection.latencyMs} ms" to MaterialTheme.colorScheme.primary
        is ConnectionState.Offline -> "离线 · ${connection.reason}" to MaterialTheme.colorScheme.error
    }
    Surface(
        color = color.copy(alpha = .12f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}
            .testTag("account-connection")
    ) {
        Text(label, Modifier.padding(horizontal = 12.dp, vertical = 9.dp), color = color, fontWeight = FontWeight.SemiBold)
    }
}
