package com.fitnote.app.account

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fitnote.app.ui.Panel
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun AccountProfilePanel(
    vm: AccountViewModel,
    snapshot: AccountProfileSnapshot?,
    trainingTotals: ProfileTrainingTotals,
    busy: Boolean,
    editable: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pickError by remember { mutableStateOf<String?>(null) }
    var nickname by remember(snapshot?.profile?.userId, snapshot?.profile?.nickname) {
        mutableStateOf(snapshot?.profile?.nickname.orEmpty())
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val picked = runCatching { withContext(Dispatchers.IO) { readAvatar(context, uri) } }
                picked.onSuccess {
                    pickError = null
                    vm.uploadAvatar(it.bytes, it.contentType, it.filename)
                }.onFailure { pickError = it.message ?: "无法读取所选图片" }
            }
        }
    }

    Panel(Modifier.fillMaxWidth().testTag("account-profile-panel")) {
        Text("个人资料", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (snapshot == null) {
            Text(
                "尚未取得服务器资料；离线时不会用其他账号或本机训练档案冒充账号资料。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("account-profile-empty")
            )
        } else {
            val profile = snapshot.profile
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AvatarImage(snapshot.avatarBytes, "${profile.displayName} 的头像")
                Column(Modifier.weight(1f)) {
                    Text(
                        profile.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("account-profile-name")
                    )
                    Text(
                        if (snapshot.isCached) "离线缓存 · 上次可用资料" else "已与服务器同步",
                        color = if (snapshot.isCached) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("account-profile-source")
                    )
                }
            }
            Text("用户名：${profile.username}", modifier = Modifier.testTag("account-profile-username"))
            Text(
                "昵称：${profile.nickname.ifBlank { "未单独设置（显示用户名）" }}",
                modifier = Modifier.testTag("account-profile-nickname")
            )
            Text(
                if (profile.emailBound) {
                    "邮箱：${profile.emailMasked.ifBlank { "已绑定" }}"
                } else {
                    "邮箱：未绑定"
                },
                modifier = Modifier.testTag("account-profile-email")
            )
            Text(
                "注册时间：${formatRegisterTime(profile.registerTime)}",
                modifier = Modifier.testTag("account-profile-registered")
            )
            Text(
                "累计训练 ${trainingTotals.trainingDays} 天 · ${formatProfileNumber(trainingTotals.volumeKg)} kg",
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("account-profile-training-totals")
            )
            Text(
                "累计成果由本机已保存的有效力量事实计算，不依赖登录；修改或删除记录会同步重算。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (editable) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { picker.launch("image/*") },
                        enabled = !busy,
                        modifier = Modifier.testTag("account-avatar-pick")
                    ) { Text("选择并上传头像") }
                    TextButton(
                        onClick = vm::refreshProfile,
                        enabled = !busy,
                        modifier = Modifier.testTag("account-profile-refresh")
                    ) { Text("刷新资料") }
                }
                Text(
                    "支持 png、jpg、webp、gif，单个文件不超过 5MB。上传失败时保留上次可用头像。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = nickname,
                    onValueChange = { nickname = it },
                    label = { Text("昵称（1-30 字符）") },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().testTag("account-nickname-input")
                )
                Button(
                    onClick = { vm.updateNickname(nickname) },
                    enabled = !busy,
                    modifier = Modifier.testTag("account-nickname-save")
                ) { Text("保存昵称") }
                Text(
                    "只有服务器明确返回新昵称后才会更新缓存；不会用本地改名伪装保存成功。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    "会话需重新验证，当前仅展示只读离线缓存；重新登录后才能刷新、上传或修改。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("account-profile-readonly")
                )
            }
        }
        pickError?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("account-avatar-pick-error"))
        }
    }
}

@Composable
private fun AvatarImage(bytes: ByteArray?, description: String, size: Dp = 82.dp) {
    val bitmap = remember(bytes) {
        bytes?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }
    }
    Box(
        Modifier.size(size).clip(CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = description,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).testTag("account-profile-avatar")
            )
        } else {
            Text(
                description.take(1),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.testTag("account-profile-avatar-placeholder")
            )
        }
    }
}

private fun readAvatar(context: Context, uri: Uri): AvatarUpload {
    val resolver = context.contentResolver
    val bytes = resolver.openInputStream(uri)?.use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > AccountProfileValidation.MAX_AVATAR_BYTES + 1) break
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    } ?: error("无法打开所选图片")
    val filename = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "avatar"
    return AvatarUpload(
        bytes = bytes,
        contentType = resolver.getType(uri)?.lowercase().orEmpty(),
        filename = filename
    )
}

private fun formatRegisterTime(value: String): String =
    value.takeIf { it.isNotBlank() }?.replace('T', ' ')?.take(19) ?: "未提供"

private fun formatProfileNumber(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else "%.2f".format(value)
