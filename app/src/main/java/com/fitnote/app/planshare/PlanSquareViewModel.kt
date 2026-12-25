package com.fitnote.app.planshare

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

class PlanSquareViewModel(app: Application) : AndroidViewModel(app) {
    private val initialServer: String = AccountUrl.normalize(
        AndroidAccountSettingsStore(app).readServerUrl()
    ).getOrDefault(AccountUrl.DEFAULT_SERVER)
    private val _sourceServer = MutableStateFlow(initialServer)
    val sourceServer: StateFlow<String> = _sourceServer.asStateFlow()

    private val api = HttpPlanApi()
    private val operations = RoomPlanImportCoordinator(AppDatabase.get(app))
    private val controller = PlanSquareController(
        api = api,
        community = api,
        operations = operations,
        cache = AndroidPlanSquareCache(app),
        serverUrl = initialServer
    )
    private var started = false
    private var observedAccountServer: String? = null

    val state = controller.state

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
