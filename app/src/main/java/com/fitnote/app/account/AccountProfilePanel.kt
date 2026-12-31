package com.fitnote.app.account

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fitnote.app.ui.Panel
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.GlassDialogV4
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AvatarDialogMode { CHANGE, SAVE }

@Composable
internal fun AccountProfilePanel(
    vm: AccountViewModel,
    snapshot: AccountProfileSnapshot?,
    trainingTotals: ProfileTrainingTotals,
    busy: Boolean,
    editable: Boolean = true,
    logoutEnabled: Boolean = true,
    onLogout: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pickError by remember { mutableStateOf<String?>(null) }
    var showAvatarDialog by remember { mutableStateOf(false) }
    var avatarMode by remember { mutableStateOf(AvatarDialogMode.CHANGE) }
    var avatarSaveMessage by remember { mutableStateOf<String?>(null) }
    var showNicknameDialog by remember { mutableStateOf(false) }
    var nicknameDraft by remember { mutableStateOf("") }
    var showUsernameDialog by remember { mutableStateOf(false) }
    var newUsername by remember { mutableStateOf("") }
    var usernameEmail by remember { mutableStateOf("") }
    var showEmailDialog by remember { mutableStateOf(false) }
    var currentEmail by remember { mutableStateOf("") }
    var nextEmail by remember { mutableStateOf("") }
    var passwordExpanded by remember { mutableStateOf(false) }
    var passwordEmail by remember { mutableStateOf("") }
    var nextPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val picked = runCatching { withContext(Dispatchers.IO) { readAvatar(context, uri) } }
                picked.onSuccess {
                    pickError = null
                    vm.uploadAvatar(it.bytes, it.contentType, it.filename)
                    showAvatarDialog = false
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
                Box(
                    Modifier
                        .clip(CircleShape)
                        .then(
                            if (editable) {
                                Modifier
                                    .clickable(enabled = !busy) {
                                        avatarMode = AvatarDialogMode.CHANGE
                                        avatarSaveMessage = null
                                        showAvatarDialog = true
                                    }
                                    .testTag("account-avatar-open")
                            } else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    AvatarImage(snapshot.avatarBytes, "${profile.displayName} 的头像")
                }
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
            if (editable) {
                Text(
                    "点击头像可放大预览、修改头像或保存到相册；点击下方资料可修改。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ProfileInfoRow(
                    label = "用户名",
                    value = profile.username,
                    enabled = !busy,
                    tag = "account-profile-username",
                    onClick = {
                        newUsername = ""
                        usernameEmail = ""
                        showUsernameDialog = true
                    }
                )
                ProfileInfoRow(
                    label = "昵称",
                    value = profile.nickname.ifBlank { "未设置（显示用户名）" },
                    enabled = !busy,
                    tag = "account-profile-nickname",
                    onClick = {
                        nicknameDraft = profile.nickname
                        showNicknameDialog = true
                    }
                )
                ProfileInfoRow(
                    label = "邮箱",
                    value = if (profile.emailBound) {
                        profile.emailMasked.ifBlank { "已绑定" }
                    } else "未绑定",
                    enabled = !busy,
                    tag = "account-profile-email",
                    onClick = {
                        currentEmail = ""
                        nextEmail = ""
                        showEmailDialog = true
                    }
                )
            } else {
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
            }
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
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassButton(
                        text = if (passwordExpanded) "收起修改密码" else "修改登录密码",
                        onClick = { passwordExpanded = !passwordExpanded },
                        compact = true,
                        modifier = Modifier.weight(1f).testTag("account-password-toggle")
                    )
                    if (onLogout != null) {
                        LiquidGlassButton(
                            text = "退出账号",
                            onClick = onLogout,
                            enabled = logoutEnabled,
                            compact = true,
                            contentColor = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f).testTag("account-logout")
                        )
                    }
                }
                if (passwordExpanded) {
                    Column(
                        modifier = Modifier.fillMaxWidth().testTag("account-password-expanded"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            if (profile.emailBound) {
                                "需输入完整绑定邮箱确认身份；新密码为 6-30 个字符，修改成功后当前会话保持登录。"
                            } else {
                                "请先绑定邮箱，再修改登录密码。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (profile.emailBound) {
                            OutlinedTextField(
                                value = passwordEmail,
                                onValueChange = { passwordEmail = it },
                                modifier = Modifier.fillMaxWidth().testTag("account-security-password-email-input"),
                                label = { Text("绑定邮箱验证") },
                                singleLine = true,
                                enabled = !busy
                            )
                            OutlinedTextField(
                                value = nextPassword,
                                onValueChange = { nextPassword = it },
                                modifier = Modifier.fillMaxWidth().testTag("account-security-new-password-input"),
                                label = { Text("新密码（6-30 字符）") },
                                singleLine = true,
                                enabled = !busy,
                                visualTransformation = PasswordVisualTransformation()
                            )
                            OutlinedTextField(
                                value = confirmPassword,
                                onValueChange = { confirmPassword = it },
                                modifier = Modifier.fillMaxWidth().testTag("account-security-confirm-password-input"),
                                label = { Text("确认新密码") },
                                singleLine = true,
                                enabled = !busy,
                                visualTransformation = PasswordVisualTransformation()
                            )
                            LiquidGlassButton(
                                text = "修改密码",
                                onClick = {
                                    vm.changePassword(passwordEmail, nextPassword, confirmPassword)
                                    passwordEmail = ""
                                    nextPassword = ""
                                    confirmPassword = ""
                                },
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth().testTag("account-security-change-password")
                            )
                        }
                    }
                }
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

    // 头像大图预览：选择“修改头像”或“保存头像到本地”。
    if (showAvatarDialog) {
        GlassDialogV4(visible = true, onDismissRequest = { showAvatarDialog = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp).testTag("account-avatar-dialog"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 标题行：标题 + 右上角 × 关闭（底部不再保留「关闭」文字按钮）。
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "头像",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    DialogCloseIcon(
                        onClick = { showAvatarDialog = false },
                        modifier = Modifier.testTag("account-avatar-close")
                    )
                }
                AvatarImage(
                    snapshot?.avatarBytes,
                    snapshot?.profile?.displayName?.let { "${it} 的头像" } ?: "头像预览",
                    size = 220.dp,
                    tag = "account-avatar-preview"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassFilterChip(
                        selected = avatarMode == AvatarDialogMode.CHANGE,
                        onClick = {
                            avatarMode = AvatarDialogMode.CHANGE
                            avatarSaveMessage = null
                        },
                        label = "修改头像",
                        modifier = Modifier.weight(1f).testTag("account-avatar-mode-change")
                    )
                    LiquidGlassFilterChip(
                        selected = avatarMode == AvatarDialogMode.SAVE,
                        onClick = {
                            avatarMode = AvatarDialogMode.SAVE
                            avatarSaveMessage = null
                        },
                        label = "保存头像到本地",
                        modifier = Modifier.weight(1f).testTag("account-avatar-mode-save")
                    )
                }
                if (avatarMode == AvatarDialogMode.CHANGE) {
                    Text(
                        "支持 png、jpg、webp、gif，单个文件不超过 5MB。上传失败时保留上次可用头像。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LiquidGlassButton(
                        text = "选择并上传新头像",
                        onClick = {
                            showAvatarDialog = false
                            picker.launch("image/*")
                        },
                        enabled = !busy,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth().testTag("account-avatar-upload-action")
                    )
                } else {
                    val bytes = snapshot?.avatarBytes
                    Text(
                        if (bytes == null) "当前没有可保存的头像图片"
                        else "将原图保存到手机相册 Pictures/FitNote，不会修改账号头像。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LiquidGlassButton(
                        text = "保存头像到本地",
                        onClick = {
                            if (bytes != null) {
                                scope.launch {
                                    val result = runCatching {
                                        withContext(Dispatchers.IO) { saveAvatarToGallery(context, bytes) }
                                    }
                                    avatarSaveMessage = result.getOrElse {
                                        "保存失败：${it.message ?: "未知错误"}"
                                    }
                                }
                            }
                        },
                        enabled = bytes != null && !busy,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth().testTag("account-avatar-save-action")
                    )
                }
                avatarSaveMessage?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("account-avatar-save-message")
                    )
                }
            }
        }
    }

    // 昵称修改弹窗
    if (showNicknameDialog && snapshot != null) {
        GlassDialogV4(visible = true, onDismissRequest = { showNicknameDialog = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp).testTag("account-nickname-dialog"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("修改昵称", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = nicknameDraft,
                    onValueChange = { nicknameDraft = it },
                    label = { Text("昵称（1-30 字符）") },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().testTag("account-nickname-input")
                )
                Text(
                    "只有服务器明确返回新昵称后才会更新缓存；不会用本地改名伪装保存成功。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiquidGlassButton(
                        text = "取消",
                        onClick = { showNicknameDialog = false },
                        modifier = Modifier.weight(1f)
                    )
                    LiquidGlassButton(
                        text = "保存昵称",
                        onClick = {
                            vm.updateNickname(nicknameDraft)
                            showNicknameDialog = false
                        },
                        enabled = !busy,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).testTag("account-nickname-save")
                    )
                }
            }
        }
    }

    // 用户名修改弹窗（需要绑定邮箱验证）
    if (showUsernameDialog && snapshot != null) {
        GlassDialogV4(visible = true, onDismissRequest = { showUsernameDialog = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp).testTag("account-username-dialog"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("修改用户名", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "用户名即登录账号，仅支持 3-30 个中英文、数字或下划线；需输入完整绑定邮箱确认身份。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = newUsername,
                    onValueChange = { newUsername = it },
                    label = { Text("新用户名") },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().testTag("account-security-new-username-input")
                )
                OutlinedTextField(
                    value = usernameEmail,
                    onValueChange = { usernameEmail = it },
                    label = { Text("绑定邮箱验证") },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().testTag("account-security-username-email-input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiquidGlassButton(
                        text = "取消",
                        onClick = { showUsernameDialog = false },
                        modifier = Modifier.weight(1f)
                    )
                    LiquidGlassButton(
                        text = "修改用户名",
                        onClick = {
                            vm.changeUsername(newUsername, usernameEmail)
                            showUsernameDialog = false
                        },
                        enabled = !busy,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).testTag("account-security-change-username")
                    )
                }
            }
        }
    }

    // 邮箱修改弹窗
    if (showEmailDialog && snapshot != null) {
        val emailBound = snapshot.profile.emailBound
        GlassDialogV4(visible = true, onDismissRequest = { showEmailDialog = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp).testTag("account-email-dialog"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    if (emailBound) "更换邮箱" else "绑定邮箱",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (emailBound) {
                        "当前邮箱：${snapshot.profile.emailMasked.ifBlank { "已绑定" }}。更换时必须填写当前完整邮箱验证身份。"
                    } else {
                        "首次绑定无需原邮箱；绑定后才能修改用户名或密码。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (emailBound) {
                    OutlinedTextField(
                        value = currentEmail,
                        onValueChange = { currentEmail = it },
                        label = { Text("当前绑定的完整邮箱") },
                        singleLine = true,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().testTag("account-security-old-email-input")
                    )
                }
                OutlinedTextField(
                    value = nextEmail,
                    onValueChange = { nextEmail = it },
                    label = { Text(if (emailBound) "新邮箱" else "邮箱") },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().testTag("account-security-new-email-input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiquidGlassButton(
                        text = "取消",
                        onClick = { showEmailDialog = false },
                        modifier = Modifier.weight(1f)
                    )
                    LiquidGlassButton(
                        text = if (emailBound) "验证原邮箱并更换" else "绑定邮箱",
                        onClick = {
                            vm.bindEmail(nextEmail, if (emailBound) currentEmail else "")
                            showEmailDialog = false
                        },
                        enabled = !busy,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).testTag("account-security-bind-email")
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileInfoRow(
    label: String,
    value: String,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 9.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.weight(1f))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "  ›",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AvatarImage(
    bytes: ByteArray?,
    description: String,
    size: Dp = 82.dp,
    tag: String = "account-profile-avatar"
) {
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
                modifier = Modifier.size(size).testTag(tag)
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

private fun saveAvatarToGallery(context: Context, bytes: ByteArray): String {
    val (mime, ext) = when {
        bytes.size >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() -> "image/png" to "png"
        bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() -> "image/jpeg" to "jpg"
        bytes.size >= 12 && bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() -> "image/webp" to "webp"
        bytes.size >= 4 && bytes[0] == 'G'.code.toByte() -> "image/gif" to "gif"
        else -> "image/png" to "png"
    }
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "fitnote-avatar-${System.currentTimeMillis()}.$ext")
        put(MediaStore.Images.Media.MIME_TYPE, mime)
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/FitNote")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: error("无法创建相册文件")
    try {
        resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("无法写入相册文件")
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
    } catch (error: Throwable) {
        runCatching { resolver.delete(uri, null, null) }
        throw error
    }
    return "头像已保存到相册 Pictures/FitNote"
}

private fun formatRegisterTime(value: String): String =
    value.takeIf { it.isNotBlank() }?.replace('T', ' ')?.take(19) ?: "未提供"

private fun formatProfileNumber(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else "%.2f".format(value)