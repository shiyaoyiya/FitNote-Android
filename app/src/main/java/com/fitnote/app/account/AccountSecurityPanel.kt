package com.fitnote.app.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.fitnote.app.ui.Panel

@Composable
internal fun AccountSecurityPanel(
    vm: AccountViewModel,
    state: AccountUiState,
    session: AccountSession
) {
    var nextEmail by remember(session.user.id, session.user.emailBound) { mutableStateOf("") }
    var currentEmail by remember(session.user.id, session.user.emailBound) { mutableStateOf("") }
    var nextUsername by remember(session.user.id, session.user.username) { mutableStateOf("") }
    var usernameEmail by remember(session.user.id) { mutableStateOf("") }
    var passwordEmail by remember(session.user.id) { mutableStateOf("") }
    var nextPassword by remember(session.user.id) { mutableStateOf("") }
    var confirmPassword by remember(session.user.id) { mutableStateOf("") }
    val emailBound = session.user.emailBound

    LaunchedEffect(state.securityCompletionSerial) {
        when (state.lastSecurityCompletion) {
            AccountSecurityOperation.UPDATE_EMAIL -> {
                nextEmail = ""
                currentEmail = ""
            }
            AccountSecurityOperation.UPDATE_USERNAME -> {
                nextUsername = ""
                usernameEmail = ""
            }
            AccountSecurityOperation.UPDATE_PASSWORD -> {
                passwordEmail = ""
                nextPassword = ""
                confirmPassword = ""
            }
            else -> Unit
        }
    }

    Panel(Modifier.fillMaxWidth().testTag("account-security-panel")) {
        Text("账号安全", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "敏感操作只会向当前服务器提交；失败时保留原登录态和资料，不会把本机输入当作已保存。",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text("绑定邮箱", fontWeight = FontWeight.SemiBold)
        Text(
            if (emailBound) {
                "当前邮箱：${session.user.emailMasked.ifBlank { "已绑定" }}。更换时必须填写当前完整邮箱验证身份。"
            } else {
                "当前未绑定邮箱。首次绑定无需原邮箱；绑定后才能修改用户名或密码。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (emailBound) {
            OutlinedTextField(
                value = currentEmail,
                onValueChange = { currentEmail = it },
                modifier = Modifier.fillMaxWidth().testTag("account-security-old-email-input"),
                label = { Text("当前绑定的完整邮箱") },
                singleLine = true,
                enabled = !state.busy
            )
        }
        OutlinedTextField(
            value = nextEmail,
            onValueChange = { nextEmail = it },
            modifier = Modifier.fillMaxWidth().testTag("account-security-new-email-input"),
            label = { Text(if (emailBound) "新邮箱" else "邮箱") },
            singleLine = true,
            enabled = !state.busy
        )
        Button(
            onClick = { vm.bindEmail(nextEmail, if (emailBound) currentEmail else "") },
            enabled = !state.busy,
            modifier = Modifier.testTag("account-security-bind-email")
        ) { Text(if (emailBound) "验证原邮箱并更换" else "绑定邮箱") }

        Text("修改登录用户名", fontWeight = FontWeight.SemiBold)
        if (emailBound) {
            Text(
                "用户名即登录账号，仅支持 3-30 个中英文、数字或下划线；需输入完整绑定邮箱确认身份。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = nextUsername,
                onValueChange = { nextUsername = it },
                modifier = Modifier.fillMaxWidth().testTag("account-security-new-username-input"),
                label = { Text("新用户名") },
                singleLine = true,
                enabled = !state.busy
            )
            OutlinedTextField(
                value = usernameEmail,
                onValueChange = { usernameEmail = it },
                modifier = Modifier.fillMaxWidth().testTag("account-security-username-email-input"),
                label = { Text("绑定邮箱验证") },
                singleLine = true,
                enabled = !state.busy
            )
            OutlinedButton(
                onClick = { vm.changeUsername(nextUsername, usernameEmail) },
                enabled = !state.busy,
                modifier = Modifier.testTag("account-security-change-username")
            ) { Text("修改用户名") }
        } else {
            Text(
                "请先绑定邮箱，再修改登录用户名。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Text("修改登录密码", fontWeight = FontWeight.SemiBold)
        if (emailBound) {
            Text(
                "新密码为 6-30 个字符；需输入完整绑定邮箱确认身份。修改成功后当前会话保持登录。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = passwordEmail,
                onValueChange = { passwordEmail = it },
                modifier = Modifier.fillMaxWidth().testTag("account-security-password-email-input"),
                label = { Text("绑定邮箱验证") },
                singleLine = true,
                enabled = !state.busy
            )
            OutlinedTextField(
                value = nextPassword,
                onValueChange = { nextPassword = it },
                modifier = Modifier.fillMaxWidth().testTag("account-security-new-password-input"),
                label = { Text("新密码（6-30 字符）") },
                singleLine = true,
                enabled = !state.busy,
                visualTransformation = PasswordVisualTransformation()
            )
            OutlinedTextField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it },
                modifier = Modifier.fillMaxWidth().testTag("account-security-confirm-password-input"),
                label = { Text("确认新密码") },
                singleLine = true,
                enabled = !state.busy,
                visualTransformation = PasswordVisualTransformation()
            )
            OutlinedButton(
                onClick = { vm.changePassword(passwordEmail, nextPassword, confirmPassword) },
                enabled = !state.busy,
                modifier = Modifier.testTag("account-security-change-password")
            ) { Text("修改密码") }
        } else {
            Text(
                "请先绑定邮箱，再修改登录密码。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
internal fun PasswordRecoveryPanel(
    vm: AccountViewModel,
    state: AccountUiState
) {
    var lookupUsername by remember { mutableStateOf(state.passwordRecoveryHint?.username.orEmpty()) }
    var verifiedEmail by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    val hint = state.passwordRecoveryHint?.takeIf { it.username == lookupUsername.trim() }

    LaunchedEffect(state.securityCompletionSerial) {
        if (state.lastSecurityCompletion == AccountSecurityOperation.RESET_PASSWORD) {
            lookupUsername = ""
            verifiedEmail = ""
            newPassword = ""
            confirmPassword = ""
        }
    }
    LaunchedEffect(state.passwordRecoveryHint?.username) {
        state.passwordRecoveryHint?.username?.let { lookupUsername = it }
    }

    Panel(Modifier.fillMaxWidth().testTag("account-password-recovery-panel")) {
        Text(
            "忘记密码",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("account-recovery-title")
        )
        Text(
            "先查询账号并查看脱敏邮箱提示，再填写完整绑定邮箱和新密码。未绑定邮箱的账号不能自助找回。",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = lookupUsername,
            onValueChange = { lookupUsername = it },
            modifier = Modifier.fillMaxWidth().testTag("account-recovery-username-input"),
            label = { Text("要找回的用户名") },
            singleLine = true,
            enabled = !state.busy
        )
        OutlinedButton(
            onClick = { vm.precheckPasswordRecovery(lookupUsername) },
            enabled = !state.busy,
            modifier = Modifier.testTag("account-recovery-precheck")
        ) { Text("查询账号") }

        if (hint != null && hint.emailBound) {
            Text(
                "账号 ${hint.username} 的绑定邮箱：${hint.maskedEmail}",
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("account-recovery-email-hint")
            )
            OutlinedTextField(
                value = verifiedEmail,
                onValueChange = { verifiedEmail = it },
                modifier = Modifier.fillMaxWidth().testTag("account-recovery-email-input"),
                label = { Text("完整绑定邮箱") },
                singleLine = true,
                enabled = !state.busy
            )
            OutlinedTextField(
                value = newPassword,
                onValueChange = { newPassword = it },
                modifier = Modifier.fillMaxWidth().testTag("account-recovery-new-password-input"),
                label = { Text("新密码（6-30 字符）") },
                singleLine = true,
                enabled = !state.busy,
                visualTransformation = PasswordVisualTransformation()
            )
            OutlinedTextField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it },
                modifier = Modifier.fillMaxWidth().testTag("account-recovery-confirm-password-input"),
                label = { Text("确认新密码") },
                singleLine = true,
                enabled = !state.busy,
                visualTransformation = PasswordVisualTransformation()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        vm.resetPassword(lookupUsername, verifiedEmail, newPassword, confirmPassword)
                    },
                    enabled = !state.busy,
                    modifier = Modifier.testTag("account-recovery-submit")
                ) { Text("验证邮箱并重置密码") }
            }
        } else if (hint != null && !hint.emailBound) {
            Text(
                "账号 ${hint.username} 尚未绑定邮箱，无法自助找回密码；请联系管理员或绑定邮箱后再试。",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("account-recovery-unbound")
            )
        }
    }
}
