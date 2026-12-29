package com.fitnote.app.account

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import com.fitnote.app.ui.components.FitCheckbox
import androidx.compose.ui.semantics.Role
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitnote.app.R
import com.fitnote.app.ui.Panel
import com.fitnote.app.ui.ScreenTitle
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect

@Composable
fun AccountConnectionScreen(
    vm: AccountViewModel,
    onBack: () -> Unit,
    onOpenCloudBackup: () -> Unit
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val trainingTotals by vm.trainingTotals.collectAsStateWithLifecycle()
    val rememberMe by vm.rememberMe.collectAsStateWithLifecycle()
    val rememberPassword by vm.rememberPassword.collectAsStateWithLifecycle()
    val savedCredential by vm.savedCredential.collectAsStateWithLifecycle()
    var registerMode by remember { mutableStateOf(false) }
    var showForgotPassword by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var registerEmail by remember { mutableStateOf("") }
    val authenticated = state.session as? SessionState.Authenticated
    var passwordAutoFilledFor by remember { mutableStateOf<String?>(null) }

    // 进入账号页时检查令牌是否临期/过期并自动续期；冷启动断网后停在“待重新验证”的会话也会在此重试恢复。
    LaunchedEffect(Unit) { vm.ensureSessionFresh() }

    // 手动退出登录 / 冷启动处于未登录态时：勾选“记住我”则回填用户名，并（在勾选“记住密码”时）回填密码。
    val signedOut = state.session is SessionState.SignedOut
    LaunchedEffect(signedOut) {
        if (signedOut) {
            val saved = vm.savedCredential.value
            passwordAutoFilledFor = null
            if (vm.rememberMe.value && saved != null) {
                username = saved.username
                password = if (vm.rememberPassword.value) saved.password.orEmpty() else ""
                if (password.isNotEmpty()) passwordAutoFilledFor = saved.username
            } else {
                username = ""
                password = ""
            }
        }
    }

    // “记住密码”：用户名输入到与已保存账号一致时，自动补全密码。
    LaunchedEffect(username, rememberPassword, savedCredential, registerMode) {
        val saved = savedCredential
        if (!registerMode && rememberPassword && saved?.password != null) {
            val input = username.trim()
            if (input == saved.username && passwordAutoFilledFor != saved.username) {
                password = saved.password
                passwordAutoFilledFor = saved.username
            } else if (input != saved.username) {
                passwordAutoFilledFor = null
            }
        }
    }

    LaunchedEffect(authenticated?.session?.accessToken) {
        if (authenticated != null) {
            password = ""
            confirmPassword = ""
            registerEmail = ""
            showForgotPassword = false
            vm.refreshProfile()
        }
    }

    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), overscrollEffect = pageOverscrollEffect)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GlassBackButton(onClick = onBack, modifier = Modifier.testTag("account-back"))
            Spacer(Modifier.weight(1f))
        }
        ScreenTitle("个人资料与账号", "本地训练是默认模式，账号为可选能力")
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        when (val session = state.session) {
            SessionState.Restoring -> {
                Panel(Modifier.fillMaxWidth()) {
                    Text(
                        "正在从加密存储恢复会话…",
                        modifier = Modifier.testTag("account-restoring")
                    )
                }
            }
            is SessionState.Authenticated -> {
                AccountProfilePanel(
                    vm = vm,
                    snapshot = state.profile,
                    trainingTotals = trainingTotals,
                    busy = state.busy,
                    editable = true,
                    logoutEnabled = !state.busy,
                    onLogout = vm::logout
                )
                state.message?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp).testTag("account-message")
                    )
                }
            }
            is SessionState.SignedOut -> {
                Panel(Modifier.fillMaxWidth()) {
                    Text("登录 / 注册", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    session.reason?.let {
                        Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.testTag("account-reason"))
                    }
                    state.profile?.takeIf { it.isCached }?.let {
                        Spacer(Modifier.height(8.dp))
                        AccountProfilePanel(
                            vm = vm,
                            snapshot = it,
                            trainingTotals = trainingTotals,
                            busy = true,
                            editable = false
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LiquidGlassFilterChip(
                            selected = !registerMode,
                            onClick = {
                                registerMode = false
                            },
                            label = "登录",
                            role = Role.RadioButton
                        )
                        LiquidGlassFilterChip(
                            selected = registerMode,
                            onClick = {
                                registerMode = true
                                showForgotPassword = false
                            },
                            label = "注册",
                            role = Role.RadioButton
                        )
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
                    if (!registerMode) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FitCheckbox(
                                checked = rememberMe,
                                onCheckedChange = vm::setRememberMe,
                                modifier = Modifier.testTag("account-remember-me")
                            )
                            Text("记住我", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.width(12.dp))
                            FitCheckbox(
                                checked = rememberPassword,
                                onCheckedChange = vm::setRememberPassword,
                                modifier = Modifier.testTag("account-remember-password")
                            )
                            Text("记住密码", style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            "记住我：手动退出后自动回填账号和密码；记住密码：输入已保存的用户名后自动补全密码。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (registerMode) {
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it },
                            modifier = Modifier.fillMaxWidth().testTag("account-confirm-password"),
                            label = { Text("确认密码") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation()
                        )
                        OutlinedTextField(
                            value = registerEmail,
                            onValueChange = { registerEmail = it },
                            modifier = Modifier.fillMaxWidth().testTag("account-register-email"),
                            label = { Text("邮箱（必填，用于找回密码）") },
                            singleLine = true
                        )
                    }
                    // 加载中按钮（#77）：宽度保持不变，文字隐藏改为居中转圈并禁止重复点击。
                    Box(Modifier.fillMaxWidth().testTag("account-submit"), contentAlignment = Alignment.Center) {
                        Button(
                            onClick = {
                                if (registerMode) {
                                    vm.register(username, password, confirmPassword, registerEmail)
                                } else {
                                    vm.login(username, password)
                                }
                            },
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (registerMode) "注册并登录" else "登录", color = androidx.compose.ui.graphics.Color.Transparent.takeIf { state.busy } ?: androidx.compose.material3.LocalContentColor.current) }
                        if (state.busy) {
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                    state.message?.let {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("account-message")
                        )
                    }
                    if (!registerMode) {
                        TextButton(
                            onClick = { showForgotPassword = !showForgotPassword },
                            modifier = Modifier.testTag("account-recovery-toggle")
                        ) { Text("忘记密码") }
                        if (showForgotPassword) {
                            PasswordRecoveryPanel(vm = vm, state = state)
                        }
                    }
                }
            }
        }

        // 云端备份只在底部「备份」页的「云端备份」分段统一管理，这里仅保留一行轻量入口。
        Panel(Modifier.fillMaxWidth().testTag("account-cloud-backup-entry-panel")) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenCloudBackup)
                    .testTag("account-cloud-backup-entry"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_tab_backup),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("云端备份", fontWeight = FontWeight.SemiBold)
                    Text(
                        "在「备份」页管理 · 查看、恢复与删除云端备份",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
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
