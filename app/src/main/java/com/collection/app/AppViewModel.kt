package com.collection.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.collection.app.data.Activity
import com.collection.app.data.Catalog
import com.collection.app.data.ItemState
import com.collection.app.data.Member
import com.collection.app.data.Repository
import com.collection.app.data.Section
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Message affiché en bas de l'écran après une action, avec possibilité d'annuler. */
data class UndoMessage(val text: String, val undo: () -> Unit)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val catalog = Catalog.load(app)
    private val repo = Repository()
    private val prefs = app.getSharedPreferences("collection", Context.MODE_PRIVATE)

    var userName by mutableStateOf(prefs.getString("name", "") ?: "")
        private set
    var code by mutableStateOf(prefs.getString("code", null))
        private set

    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)

    private val _state = MutableStateFlow<Map<String, Map<String, ItemState>>>(emptyMap())
    val state: StateFlow<Map<String, Map<String, ItemState>>> = _state

    private val _activity = MutableStateFlow<List<Activity>>(emptyList())
    val activity: StateFlow<List<Activity>> = _activity

    private val _members = MutableStateFlow<List<Member>>(emptyList())
    val members: StateFlow<List<Member>> = _members

    private val _messages = MutableSharedFlow<UndoMessage>(extraBufferCapacity = 4)
    val messages: SharedFlow<UndoMessage> = _messages

    private var listeners: List<Job> = emptyList()

    init {
        code?.let { startListening(it) }
    }

    private fun startListening(code: String) {
        listeners.forEach { it.cancel() }
        _state.value = emptyMap()
        _activity.value = emptyList()
        _members.value = emptyList()
        listeners = listOf(
            viewModelScope.launch {
                runCatching { repo.ensureSignedIn() }
                launch { repo.stateFlow(code).collect { _state.value = it } }
                launch { repo.activityFlow(code).collect { _activity.value = it } }
                launch { repo.membersFlow(code).collect { _members.value = it } }
            },
        )
    }

    private fun saveSession(name: String, newCode: String) {
        prefs.edit().putString("name", name).putString("code", newCode).apply()
        userName = name
        code = newCode
        startListening(newCode)
    }

    fun createCollection(name: String) = runSetup {
        val newCode = repo.createCollection(name.trim(), Catalog.seed(getApplication()))
        saveSession(name.trim(), newCode)
    }

    fun joinCollection(name: String, rawCode: String) = runSetup {
        val c = rawCode.trim().uppercase()
        if (repo.joinCollection(c, name.trim())) saveSession(name.trim(), c)
        else error = "Aucune collection ne correspond au code « $c »."
    }

    private fun runSetup(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                block()
            } catch (e: Exception) {
                error = "Connexion impossible. Vérifie ta connexion internet et réessaie.\n(${e.message})"
            } finally {
                busy = false
            }
        }
    }

    fun leaveCollection() {
        listeners.forEach { it.cancel() }
        listeners = emptyList()
        prefs.edit().remove("code").apply()
        code = null
    }

    // --- Lecture de l'état

    fun item(section: Section, id: String): ItemState =
        _state.value[section.key]?.get(id) ?: ItemState()

    fun ownedCount(state: Map<String, Map<String, ItemState>>, section: Section): Int {
        val s = state[section.key] ?: return 0
        return catalog.ids(section).count { s[it]?.owned == true }
    }

    // --- Actions

    fun toggle(section: Section, id: String) {
        val c = code ?: return
        val wasOwned = item(section, id).owned
        val label = catalog.label(section, id)
        val act = repo.setOwned(c, section, id, !wasOwned, userName, label)
        _messages.tryEmit(
            UndoMessage(if (wasOwned) "$label retiré" else "$label ajouté") {
                repo.setOwned(c, section, id, wasOwned, userName, null)
                act?.let { repo.deleteActivity(it) }
            },
        )
    }

    fun changeDoubles(section: Section, id: String, delta: Long) {
        val c = code ?: return
        if (delta < 0 && item(section, id).doubles <= 0) return
        repo.changeDoubles(c, section, id, delta)
    }

    fun setText(section: Section, id: String, field: String, value: String) {
        val c = code ?: return
        repo.setText(c, section, id, field, value.trim())
    }
}
