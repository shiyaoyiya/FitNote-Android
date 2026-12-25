package com.fitnote.app.community

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fitnote.app.account.AccountUrl
import com.fitnote.app.account.AndroidAccountSettingsStore
import com.fitnote.app.account.SessionState
import com.fitnote.app.data.AppDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class TemplateSharingViewModel(app: Application) : AndroidViewModel(app) {
    private val initialServer = AccountUrl.normalize(
        AndroidAccountSettingsStore(app).readServerUrl()
    ).getOrDefault(AccountUrl.DEFAULT_SERVER)
    private val _sourceServer = MutableStateFlow(initialServer)
    val sourceServer = _sourceServer.asStateFlow()

    private val controller = TemplateSharingController(
        api = HttpTemplateSharingApi(),
        localSource = RoomTemplateShareSource(AppDatabase.get(app)),
        serverUrl = initialServer
    )
    private var started = false
    private var activeIdentity = "$initialServer|"
    private var loadedIdentity: String? = null

    val state = controller.state

    fun start() {
        if (started) return
        started = true
        loadedIdentity = activeIdentity
        viewModelScope.launch { controller.load() }
    }

    fun bindAccount(accountServerUrl: String, session: SessionState) {
        val authenticated = session as? SessionState.Authenticated
        val token = authenticated?.session
            ?.takeIf { it.serverUrl == accountServerUrl }
            ?.accessToken
        val identity = "$accountServerUrl|${token.orEmpty()}"
        activeIdentity = identity
        _sourceServer.value = accountServerUrl
        controller.updateSource(accountServerUrl, token)
        if (started && loadedIdentity != identity) {
            loadedIdentity = identity
            viewModelScope.launch { controller.load() }
        }
    }

    fun reload() = viewModelScope.launch { controller.load() }
    fun refresh() = viewModelScope.launch { controller.refresh() }
    fun search(keyword: String) = viewModelScope.launch { controller.search(keyword) }
    fun loadMore() = viewModelScope.launch { controller.loadMore() }
    fun beginPublish(templateId: String) = controller.beginPublish(templateId)
    fun beginEdit(recordId: Long) = controller.beginEdit(recordId)
    fun updateFields(
        name: String,
        description: String,
        coverColor: String,
        tagIds: List<Long>
    ) = controller.updateFields(name, description, coverColor, tagIds)
    fun cancelForm() = controller.cancelForm()
    fun submitForm() = viewModelScope.launch { controller.submitForm() }
    fun resubmit(recordId: Long) = viewModelScope.launch { controller.resubmit(recordId) }
    fun requestOffline(recordId: Long) = controller.requestOffline(recordId)
    fun cancelOffline() = controller.cancelOffline()
    fun confirmOffline() = viewModelScope.launch { controller.confirmOffline() }
    fun shareText(recordId: Long): String? = controller.shareText(recordId)
    fun dismissMessage() = controller.dismissMessage()
    fun sharePrivateLink(templateId: String) = viewModelScope.launch { controller.sharePrivateLink(templateId) }
    fun dismissPrivateShare() = controller.dismissPrivateShare()
    fun privateShareText(): String? = controller.privateShareText()
    fun revokePrivateLink() = viewModelScope.launch { controller.revokePrivateLink() }
    fun regeneratePrivateLink() = viewModelScope.launch { controller.regeneratePrivateLink() }
    fun publishRecord(recordId: Long) = viewModelScope.launch { controller.publishRecord(recordId) }
    fun revokeRecord(recordId: Long) = viewModelScope.launch { controller.revokeRecord(recordId) }
    fun regenerateRecordLink(recordId: Long) = viewModelScope.launch { controller.regenerateRecordLink(recordId) }
}
