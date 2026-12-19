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

/** 登录页内嵌的找回密码表单；默认收起，仅点击“忘记密码”小字后展开。 */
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

    Column(
        modifier = Modifier.fillMaxWidth().testTag("account-password-recovery-panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            "找回密码",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("account-recovery-title")
        )
        Text(
            "先查询账号并查看脱敏邮箱提示，再填写完整绑定邮箱和新密码。",
            style = MaterialTheme.typography.bodySmall,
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