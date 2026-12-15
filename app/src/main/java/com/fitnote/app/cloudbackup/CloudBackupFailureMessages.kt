package com.fitnote.app.cloudbackup

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult

internal fun isMissingCloudTarget(failure: ApiResult.Failure): Boolean =
    failure.httpStatus == 404 ||
        failure.message.contains("不存在或已被清理") ||
        failure.message.contains("备份记录不存在")

internal fun cloudDownloadFailureMessage(failure: ApiResult.Failure): String = when {
    failure.kind == ApiFailureKind.UNAUTHORIZED ->
        "下载失败：登录状态已失效，请重新登录后再试；本地数据未改变。"
    isMissingCloudTarget(failure) ->
        "下载失败：这份云端备份不存在或已被清理，无需继续重试；本地数据未改变。"
    failure.kind == ApiFailureKind.NETWORK || failure.kind == ApiFailureKind.TIMEOUT ->
        "下载失败：${failure.message}。请检查网络、服务器状态或页面上方的服务器地址；本地数据未改变，可重试。"
    failure.kind == ApiFailureKind.INVALID_ADDRESS ->
        "下载失败：服务器地址不可用（${failure.message}）；本地数据未改变。"
    else -> "下载失败：${failure.message}。本地数据未改变，可重试或刷新列表。"
}

internal fun cloudDeleteFailureMessage(failure: ApiResult.Failure): String = when {
    failure.kind == ApiFailureKind.UNAUTHORIZED ->
        "删除失败：登录状态已失效，请重新登录后再试；本地训练和本地备份未改变。"
    isMissingCloudTarget(failure) ->
        "删除失败：这份云端备份已不存在或已被清理，本地训练和本地备份未改变。"
    else ->
        "删除失败：${failure.message}。云端记录可能仍存在，请重试或稍后刷新列表；本地训练和本地备份未改变。"
}

internal fun cloudUploadFailureMessage(failure: ApiResult.Failure): String = when (failure.kind) {
    ApiFailureKind.UNAUTHORIZED ->
        "上传失败：登录状态已失效，请重新登录后再上传；本地数据未改变。"
    ApiFailureKind.NETWORK, ApiFailureKind.TIMEOUT ->
        "上传失败：${failure.message}。请检查网络、服务器状态或页面上方的服务器地址；本地数据未改变，可重试。"
    ApiFailureKind.INVALID_ADDRESS ->
        "上传失败：自定义服务器地址不可用（${failure.message}）。请在页面上方检查并保存可用地址；本地数据未改变。"
    else ->
        "上传失败：${failure.message}。请稍后重试或检查服务器；本地数据未改变。"
}
