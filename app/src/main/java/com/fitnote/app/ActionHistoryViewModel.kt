package com.fitnote.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fitnote.app.data.ActionHistoryService
import com.fitnote.app.data.ActionHistoryCommandResult
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ActionHistoryViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.get(application)
    private val dao = db.dao()
    private val service = ActionHistoryService(db)

    val actions: StateFlow<List<ActionEntity>> = dao.observeActions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val days: StateFlow<List<DayEntity>> = dao.observeDays()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val dayTemplates: StateFlow<List<DayTemplateEntity>> = dao.observeDayTemplates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val entries: StateFlow<List<EntryEntity>> = dao.observeEntries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val stages: StateFlow<List<StageEntity>> = dao.observeStages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val message = MutableStateFlow<String?>(null)

    fun clearMessage() {
        message.value = null
    }

    fun renameAction(actionId: String, newName: String) = viewModelScope.launch {
        val result: ActionHistoryCommandResult = withContext(Dispatchers.IO) {
            service.renameAction(actionId, newName)
        }
        message.value = result.message
    }
}
