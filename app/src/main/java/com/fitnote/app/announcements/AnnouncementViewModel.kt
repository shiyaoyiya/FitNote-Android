package com.fitnote.app.announcements

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fitnote.app.account.AccountUrl
import com.fitnote.app.account.AndroidAccountSettingsStore
import kotlinx.coroutines.launch

class AnnouncementViewModel(app: Application) : AndroidViewModel(app) {
    private val serverUrl = AccountUrl.normalize(
        AndroidAccountSettingsStore(app).readServerUrl()
    ).getOrDefault(AccountUrl.DEFAULT_SERVER)

    private val controller = AnnouncementController(
        api = HttpAnnouncementApi(),
        cache = AndroidAnnouncementCache(app),
        serverUrl = serverUrl
    )

    val state = controller.state
    val sourceServer: String = serverUrl

    init {
        viewModelScope.launch {
            controller.selectCategory(AnnouncementCategory.ALL)
        }
    }

    fun selectCategory(category: AnnouncementCategory) = viewModelScope.launch {
        controller.selectCategory(category)
    }

    fun refresh() = viewModelScope.launch { controller.refresh() }
    fun loadMore() = viewModelScope.launch { controller.loadMore() }
    fun openDetail(id: Long) = viewModelScope.launch { controller.openDetail(id) }
    fun retryDetail() = viewModelScope.launch { controller.retryDetail() }
    fun closeDetail() = controller.closeDetail()
}
