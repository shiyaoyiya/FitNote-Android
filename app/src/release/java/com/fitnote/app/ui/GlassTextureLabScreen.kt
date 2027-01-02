package com.fitnote.app.ui

import androidx.compose.runtime.Composable

/** 正式包/性能包不含玻璃质感调试页，仅保留路由占位；调试包使用 debug 源集里的真实实现。 */
@Composable
fun GlassTextureLabScreen(dark: Boolean, onBack: () -> Unit) {
}
