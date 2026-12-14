package com.fitnote.app.account

import java.net.URI

object AccountUrl {
    const val DEFAULT_SERVER = "http://192.168.1.180:8088"

    fun normalize(raw: String): Result<String> = runCatching {
        val value = raw.trim().trimEnd('/')
        require(value.isNotEmpty()) { "请输入服务器地址" }
        val uri = URI(value)
        val scheme = uri.scheme?.lowercase()
        require(scheme == "http" || scheme == "https") { "地址必须以 http:// 或 https:// 开头" }
        require(!uri.host.isNullOrBlank()) { "服务器地址缺少主机名" }
        require(uri.userInfo == null) { "服务器地址不能包含用户名或密码" }
        require(uri.query == null && uri.fragment == null) { "服务器地址不能包含查询参数或片段" }
        require(uri.rawPath.isNullOrEmpty() || uri.rawPath == "/") { "服务器地址只需填写协议、主机和端口" }
        require(uri.port == -1 || uri.port in 1..65535) { "服务器端口无效" }
        URI(scheme, null, uri.host, uri.port, null, null, null).toString().trimEnd('/')
    }
}
