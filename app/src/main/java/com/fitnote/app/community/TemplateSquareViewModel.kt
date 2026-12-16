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

    fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            controller.load()
            controller.refreshFavorites()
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
            if (started) viewModelScope.launch {
                controller.load()
                controller.refreshFavorites()
            }
        } else if (accountServerUrl == currentServer) {
            // The same server can gain/lose a session without refetching the public list.
            controller.updateSource(currentServer, accessToken, userId)
            viewModelScope.launch { controller.refreshFavorites() }
        }
    }

    fun search(keyword: String) = viewModelScope.launch { controller.search(keyword) }
    fun selectTag(tagId: Long?) = viewModelScope.launch { controller.selectTag(tagId) }
    fun selectSort(sort: SquareSort) = viewModelScope.launch { controller.selectSort(sort) }
    fun refresh() = viewModelScope.launch { controller.refresh() }
    fun loadMore() = viewModelScope.launch { controller.loadMore() }
    fun retryTags() = viewModelScope.launch { controller.retryTags() }
    fun openDetail(id: Long) = viewModelScope.launch { controller.openDetail(id) }
    fun retryDetail() = viewModelScope.launch { controller.retryDetail() }
    fun closeDetail() = controller.closeDetail()
    fun requestImport() = viewModelScope.launch { controller.requestImport() }
    fun confirmImport() = viewModelScope.launch { controller.confirmImport() }
    fun cancelImport() = controller.cancelImport()
    fun clearImportMessage() = controller.clearImportMessage()
    fun toggleCollection() = viewModelScope.launch { controller.toggleCollection() }
}
