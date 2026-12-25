package com.fitnote.app.community

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fitnote.app.account.AccountUrl
import com.fitnote.app.account.AndroidAccountSettingsStore
import com.fitnote.app.account.SessionState
import com.fitnote.app.data.AppDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class TemplateSquareViewModel(app: Application) : AndroidViewModel(app) {
    private val initialServer: String = AccountUrl.normalize(
        AndroidAccountSettingsStore(app).readServerUrl()
    ).getOrDefault(AccountUrl.DEFAULT_SERVER)
    private val _sourceServer = MutableStateFlow(initialServer)
    val sourceServer: StateFlow<String> = _sourceServer.asStateFlow()

    private val api = HttpTemplateSquareApi()
    private val community = RoomTemplateCommunityOperations(
        api = api,
        db = AppDatabase.get(app),
        favoriteStore = AndroidTemplateFavoriteStore(app),
        importLinks = AndroidTemplateImportLinkStore(app)
    )
    private val controller = TemplateSquareController(
        api = api,
        cache = AndroidTemplateSquareCache(app),
        serverUrl = initialServer,
        community = community
    )
    private var started = false
    private var observedAccountServer: String? = null

    val state = controller.state

    /**
     * 每次进入 / 切回模板广场时调用：首次正常加载，之后后台静默刷新第一页。
     * 模板广场已无刷新按钮，靠这里替代手动刷新。
     */
    fun onSquareShown() {
        viewModelScope.launch {
            if (!started) {
                started = true
                controller.load()
            } else {
                controller.silentRefresh()
            }
        }
    }

    fun bindAccount(accountServerUrl: String, session: SessionState) {
        val firstObservation = observedAccountServer == null
        val serverChanged = !firstObservation && observedAccountServer != accountServerUrl
        observedAccountServer = accountServerUrl
        val currentServer = _sourceServer.value
        val targetServer = if (serverChanged) accountServerUrl else currentServer
        val accessToken = (session as? SessionState.Authenticated)
            ?.session
            ?.takeIf { it.serverUrl == targetServer && accountServerUrl == targetServer }
            ?.accessToken
        val userId = (session as? SessionState.Authenticated)
            ?.session
            ?.takeIf { it.serverUrl == targetServer && accountServerUrl == targetServer }
            ?.user
            ?.let { it.id?.takeIf(String::isNotBlank) ?: it.username.takeIf(String::isNotBlank) }
        if (serverChanged) {
            _sourceServer.value = targetServer
            controller.updateSource(targetServer, accessToken, userId)
            if (started) viewModelScope.launch { controller.load() }
        } else if (accountServerUrl == currentServer) {
            // The same server can gain/lose a session without refetching the public list.
            controller.updateSource(currentServer, accessToken, userId)
        }
    }

    fun search(keyword: String) = viewModelScope.launch { controller.search(keyword) }
    fun selectTag(tagId: Long?) = viewModelScope.launch { controller.selectTag(tagId) }
    fun refresh() = viewModelScope.launch { controller.refresh() }
    fun loadMore() = viewModelScope.launch { controller.loadMore() }
    fun retryTags() = viewModelScope.launch { controller.retryTags() }
    fun openDetail(id: Long) = viewModelScope.launch { controller.openDetail(id) }
    fun openDetailByCode(shareCode: String) = viewModelScope.launch { controller.openDetailByCode(shareCode) }
    fun retryDetail() = viewModelScope.launch { controller.retryDetail() }
    fun closeDetail() = controller.closeDetail()
    fun requestReport(id: Long, name: String) = controller.requestReport(id, name)
    fun cancelReport() = controller.cancelReport()
    fun submitReport(reason: Int, detail: String) = viewModelScope.launch { controller.submitReport(reason, detail) }
    fun clearReportMessage() = controller.clearReportMessage()
    fun clearShareLinkError() = controller.clearShareLinkError()
    fun requestImport() = viewModelScope.launch { controller.requestImport() }
    fun confirmImport() = viewModelScope.launch { controller.confirmImport() }
    fun cancelImport() = controller.cancelImport()
    fun clearImportMessage() = controller.clearImportMessage()
}
