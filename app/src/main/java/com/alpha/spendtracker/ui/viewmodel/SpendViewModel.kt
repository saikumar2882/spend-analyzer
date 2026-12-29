/**
 * ViewModel that manages spend data and analytics for the UI components.
 */
package com.alpha.spendtracker.ui.viewmodel

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.alpha.spendtracker.data.*
import com.alpha.spendtracker.ui.components.APP_PRESETS
import com.alpha.spendtracker.ui.components.toDraft
import com.alpha.spendtracker.ui.components.toNewSpend
import com.alpha.spendtracker.util.activeAppLocale
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

/** One log of a batch save. The uuid is chosen by the caller so the whole batch can be undone. */
data class SpendDraft(
    val uuid: String,
    val appName: String,
    val amount: Double,
    val purpose: String,
    val category: String,
    val notes: String,
    val timestamp: Long
)

enum class TimeFilter {
    DAY, WEEK, MONTH, YEAR, ALL, CUSTOM
}

sealed class AiHistoryStatus {
    object Idle : AiHistoryStatus()
    object Analyzing : AiHistoryStatus()
    data class Error(val message: String, val type: AiErrorType) : AiHistoryStatus()
}

enum class AiErrorType {
    SERVER_RATE_LIMIT,
    CLIENT_RATE_LIMIT,
    API_KEY_MISSING,
    GENERIC
}

/**
 * Which chat error a failed history call is shown as. [LlmClient] has already retried (and failed
 * over to the other provider), so this is only the final verdict: a busy service or a quota is
 * "try again in a few minutes", a missing or rejected key is a configuration problem, and
 * everything else (bad request, empty answer, no connection) is the generic apology.
 */
internal fun historyErrorType(kind: LlmException.Kind?): AiErrorType = when (kind) {
    LlmException.Kind.RATE_LIMIT, LlmException.Kind.UNAVAILABLE -> AiErrorType.SERVER_RATE_LIMIT
    LlmException.Kind.NO_KEY, LlmException.Kind.AUTH -> AiErrorType.API_KEY_MISSING
    else -> AiErrorType.GENERIC
}

/**
 * Main ViewModel to manage Spending Tracker operations, analytics, and states
 */
@HiltViewModel
class SpendViewModel @Inject constructor(
    private val repository: SpendRepository,
    private val aiPrefsRepository: AiPreferencesRepository,
    private val llmClient: LlmClient,
    private val aiTransactionProcessor: AiTransactionProcessor,
    private val aiCorrectionRepository: AiCorrectionRepository,
    private val subscriptionDismissalRepository: SubscriptionDismissalRepository,
) : ViewModel() {

    private val auth = FirebaseAuth.getInstance()

    /**
     * Where the derived analytics (filter/group/sort over the whole spend list) and the history
     * context are computed. They used to run on the main thread on every data change and every
     * filter tap, which made the Dashboard stutter when switching Day/Week/Month. Declared before
     * the flows that use it: properties initialise in declaration order. Results are only ever
     * published through `stateIn` or returned from `withContext`; no shared state is mutated here.
     */
    private val cpuDispatcher: CoroutineDispatcher = Dispatchers.Default

    companion object {
        private const val TAG = "SpendViewModel"
        private const val DAY_MS = 24L * 60 * 60 * 1000

        /** Longest question sent to the model; a pasted essay is neither a finance question nor worth the tokens. */
        private const val MAX_QUESTION_CHARS = 600

        /** [askedScopeText] is pruned to the live conversation once it grows past this. */
        private const val MAX_REMEMBERED_QUESTIONS = 32

        /**
         * Day the trend chart's week buckets start on. Deliberately Monday rather than the locale's
         * `firstDayOfWeek` (Sunday in en-IN): the buckets are read as "the working week", and a
         * Sunday start splits every weekend across two bars.
         */
        private const val TREND_WEEK_START = Calendar.MONDAY

        /**
         * A custom range longer than this switches from one bar per day to one bar per week. Below
         * it, weekly buckets would collapse a range into two or three bars and say nothing.
         */
        private const val CUSTOM_TREND_DAILY_MAX_DAYS = 14

        private val MONTH_ABBREVIATIONS = listOf(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
        )
    }

    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val uid = firebaseAuth.currentUser?.uid
        if (uid != null) {
            _userId.value = uid
            repository.startSync(uid, viewModelScope)
            initializeChatSession(uid)
        } else {
            _userId.value = "anonymous"
            repository.stopSync()
        }
    }

    private val _userId = MutableStateFlow(auth.currentUser?.uid ?: "anonymous")
    private var aiJob: Job? = null
    private var historyJob: Job? = null

    private var currentSessionId: String = ""

    /**
     * What [HistoryQuery] read for each question asked in this process (message uuid → scope text).
     * A suggestion chip's chat bubble shows a localized label while its scope came from an English
     * sentence, so a later follow-up resolves against this, not the stored message text. Lost on
     * process death, when the stored text is used instead.
     */
    private val askedScopeText = HashMap<String, String>()

    /**
     * Health of the background push to Firestore, straight from the repository. Surfaced so the UI
     * can tell the user their changes are only on this device — cloud write failures used to go
     * nowhere but Logcat.
     */
    val syncStatus: StateFlow<SyncStatus> = repository.syncStatus

    /**
     * Runs a repository mutation and hands the outcome back to the caller.
     *
     * Every mutation goes through here so no screen can report success for a write that failed —
     * which is what happened while these methods returned Unit and the UI showed its confirmation
     * unconditionally.
     */
    private fun mutate(onResult: (Result<Unit>) -> Unit, block: suspend () -> Result<Unit>) {
        viewModelScope.launch { onResult(block()) }
    }

    private val _isBiometricAuthenticated = MutableStateFlow(value = false)
    val isBiometricAuthenticated: StateFlow<Boolean> = _isBiometricAuthenticated

    fun setBiometricAuthenticated(authenticated: Boolean) {
        _isBiometricAuthenticated.value = authenticated
    }

    private val _isInitialLoading = MutableStateFlow(true)
    val isInitialLoading: StateFlow<Boolean> = _isInitialLoading.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    /** Combined loading state for initial app launch and pull-to-refresh */
    val isLoading: StateFlow<Boolean> = combine(_isInitialLoading, _isRefreshing) { initial, refreshing ->
        initial || refreshing
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true
    )

    /**
     * Triggers a manual refresh and re-sync of all spend data, notes, and recurring bills.
     */
    fun refreshData(onComplete: ((Boolean) -> Unit)? = null) {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            var success = true
            try {
                val uid = _userId.value
                if (uid.isNotBlank() && uid != "anonymous") {
                    repository.startSync(uid, viewModelScope)
                }
                // Smooth animation delay for pull-to-refresh UI feedback
                delay(1200L)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to refresh data", e)
                success = false
            } finally {
                _isRefreshing.value = false
                onComplete?.invoke(success)
            }
        }
    }

    init {
        // Display skeleton UI on startup while initial data loads
        viewModelScope.launch {
            delay(1000L)
            _isInitialLoading.value = false
        }

        // Start sync if user is already logged in
        auth.currentUser?.let { user ->
            _userId.value = user.uid
            repository.startSync(user.uid, viewModelScope)
            initializeChatSession(user.uid)
        }

        // Listen to auth changes to start/stop sync. Held in a field so it can be removed in
        // onCleared() — otherwise the FirebaseAuth singleton pins this ViewModel across every
        // Activity recreation, leaking a sync listener each time.
        auth.addAuthStateListener(authListener)

        // Periodic cleanup of old chat messages (12h TTL)
        viewModelScope.launch {
            auth.currentUser?.uid?.let { uid ->
                repository.cleanupOldChatMessages(uid, 12)
                    .onFailure { Log.w(TAG, "Chat cleanup failed: ${it.message}") }
            }
        }

        // Cleanup old history (30 days)
        viewModelScope.launch {
            auth.currentUser?.uid?.let { uid ->
                repository.cleanupOldHistory(uid, 30)
                    .onFailure { Log.w(TAG, "History cleanup failed: ${it.message}") }
            }
        }
    }

    override fun onCleared() {
        // Detach from the FirebaseAuth singleton and stop the Firestore sync so this ViewModel
        // (and its repository listeners) can be garbage-collected on Activity recreation.
        auth.removeAuthStateListener(authListener)
        repository.stopSync()
        super.onCleared()
    }

    private fun initializeChatSession(userId: String) {
        viewModelScope.launch {
            val lastSessionId = repository.getLastSessionId(userId).getOrNull()
            currentSessionId = lastSessionId ?: java.util.UUID.randomUUID().toString()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val chatHistory: StateFlow<List<ChatMessage>> = _userId.flatMapLatest { userId ->
        repository.getChatMessages(userId)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val chatClearedAt: StateFlow<Long> = _userId.flatMapLatest { userId ->
        aiPrefsRepository.chatClearedAtFlow(userId)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0L
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val recurringBills: StateFlow<List<RecurringBill>> = _userId.flatMapLatest { userId ->
        repository.getAllRecurringBills(userId)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun addRecurringBill(
        name: String,
        purpose: String,
        category: String,
        appName: String,
        amount: Double,
        dayOfMonth: Int,
        notes: String = "",
        isCreditCard: Boolean = false,
        cardLast4: String = "",
        untilDate: Long? = null,
        frequency: String = "MONTHLY",
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        mutate(onResult) {
            val bill = RecurringBill(
                uuid = java.util.UUID.randomUUID().toString(),
                userId = _userId.value,
                name = name,
                purpose = purpose,
                category = category,
                appName = appName,
                amount = amount,
                dayOfMonth = dayOfMonth,
                notes = notes,
                isCreditCard = isCreditCard,
                cardLast4 = cardLast4,
                untilDate = untilDate,
                frequency = frequency,
                updatedAt = System.currentTimeMillis()
            )
            repository.insertRecurringBill(bill)
        }
    }

    fun updateRecurringBill(bill: RecurringBill, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.updateRecurringBill(bill) }

    fun deleteRecurringBill(bill: RecurringBill, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.deleteRecurringBill(bill) }

    fun markBillAsPaid(bill: RecurringBill, onResult: (Result<Unit>) -> Unit = {}) {
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val now = System.currentTimeMillis()
        val appPreset = APP_PRESETS.find { it.displayName == bill.appName }
            ?: APP_PRESETS.last()
        val category = if (bill.isCreditCardBill) "Credit Card" else appPreset.category.ifBlank { bill.category }
        val spend = Spend(
            uuid = UUID.randomUUID().toString(),
            userId = _userId.value,
            appName = bill.appName.ifBlank { "Other" },
            amount = bill.amount,
            purpose = bill.purpose.ifBlank { bill.name },
            category = category,
            timestamp = now,
            notes = bill.notes ?: "",
            updatedAt = now
        )
        val updatedBill = bill.copy(
            lastNotifiedDate = todayStr,
            updatedAt = now
        )
        mutate(onResult) {
            val res = repository.insert(spend)
            if (res.isSuccess) {
                repository.updateRecurringBill(updatedBill)
            } else {
                res
            }
        }
    }

    // ---- Notes ----
    // Notes are custom collections; noteEntries holds every entry for the user and the UI
    // groups them by noteUuid. Amounts here are intentionally never fed into analytics.

    @OptIn(ExperimentalCoroutinesApi::class)
    val notes: StateFlow<List<Note>> = _userId.flatMapLatest { userId ->
        repository.getAllNotes(userId)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val noteEntries: StateFlow<List<NoteEntry>> = _userId.flatMapLatest { userId ->
        repository.getAllNoteEntries(userId)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun addNote(title: String, colorIndex: Int, uuid: String = UUID.randomUUID().toString(), onResult: (Result<Unit>) -> Unit = {}) {
        mutate(onResult) {
            val now = System.currentTimeMillis()
            val note = Note(
                uuid = uuid,
                userId = _userId.value,
                title = title,
                colorIndex = colorIndex,
                createdAt = now,
                updatedAt = now
            )
            repository.insertNote(note)
        }
    }

    fun updateNote(note: Note, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.updateNote(note) }

    /** Outcome of [logNoteAsTransaction], surfaced so the UI can show the right message. */
    enum class LogNoteResult { EMPTY, CREATED, UPDATED }

    /**
     * Logs a whole note as a single spend in the main transaction log: amount = sum of the
     * note's entry amounts, purpose = note title, appName = the user's default payment app
     * ([defaultApp], "Google Pay" by default), category derived from that app's preset.
     * Upserts by [Note.uuid] — re-logging after adding entries updates the same transaction
     * instead of creating duplicates — so tapping it in History always maps back to one note.
     */
    fun logNoteAsTransaction(
        note: Note,
        defaultApp: String,
        onComplete: (Result<LogNoteResult>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val userId = _userId.value
            val total = noteEntries.value
                .filter { it.noteUuid == note.uuid }
                .sumOf { it.amount }
            if (total <= 0.0) {
                onComplete(Result.success(LogNoteResult.EMPTY))
                return@launch
            }
            val app = defaultApp.ifBlank { "Google Pay" }
            val category = com.alpha.spendtracker.ui.components.APP_PRESETS
                .find { it.displayName == app }?.category ?: "Other"
            val now = System.currentTimeMillis()
            val existing = repository.getActiveSpendByNoteUuid(userId, note.uuid)
                .getOrElse { onComplete(Result.failure(it)); return@launch }
            val spend = (existing ?: Spend(
                uuid = java.util.UUID.randomUUID().toString(),
                userId = userId,
                timestamp = now
            )).copy(
                appName = app,
                amount = total,
                purpose = note.title,
                category = category,
                notes = "",
                noteUuid = note.uuid,
                updatedAt = now
            )
            onComplete(
                repository.insert(spend).map {
                    if (existing != null) LogNoteResult.UPDATED else LogNoteResult.CREATED
                }
            )
        }
    }

    fun deleteNote(note: Note, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.deleteNote(note) }

    /** [deleteNote] for the "Deleted · Undo" banner: yields the bin entry that [restoreNoteHistory] undoes. */
    fun deleteNoteUndoable(note: Note, onResult: (Result<NoteHistory>) -> Unit) {
        viewModelScope.launch { onResult(repository.deleteNoteWithHistory(note)) }
    }

    fun addNoteEntry(
        noteUuid: String,
        label: String,
        amount: Double,
        date: Long,
        detail: String?,
        customFields: List<NoteField>,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        mutate(onResult) {
            val now = System.currentTimeMillis()
            val entry = NoteEntry(
                uuid = java.util.UUID.randomUUID().toString(),
                userId = _userId.value,
                noteUuid = noteUuid,
                label = label,
                amount = amount,
                detail = detail,
                date = date,
                customFields = customFields,
                createdAt = now,
                updatedAt = now
            )
            repository.insertNoteEntry(entry)
        }
    }

    fun updateNoteEntry(entry: NoteEntry, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.updateNoteEntry(entry) }

    fun deleteNoteEntry(entry: NoteEntry, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.deleteNoteEntry(entry) }

    fun deleteNotes(notes: List<Note>, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.deleteNotes(notes) }

    fun moveNoteEntries(entries: List<NoteEntry>, targetNoteUuid: String, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.moveNoteEntries(entries, targetNoteUuid) }

    fun copyNoteEntries(entries: List<NoteEntry>, targetNoteUuid: String, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.copyNoteEntries(entries, targetNoteUuid) }

    fun deleteNoteEntries(entries: List<NoteEntry>, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.deleteNoteEntries(entries) }

    // ---- Notes history (Recycle Bin + Update History) ----

    @OptIn(ExperimentalCoroutinesApi::class)
    val noteDeletedHistory: StateFlow<List<NoteHistory>> = _userId.flatMapLatest { userId ->
        repository.getNoteHistory(userId, HistoryType.DELETED)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val noteUpdatedHistory: StateFlow<List<NoteHistory>> = _userId.flatMapLatest { userId ->
        repository.getNoteHistory(userId, HistoryType.UPDATED)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun restoreNoteHistory(history: NoteHistory, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.restoreNoteFromHistory(history) }

    fun permanentlyDeleteNoteHistory(history: NoteHistory, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.permanentlyDeleteNoteHistory(history) }

    fun emptyNoteTrash(onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.clearNoteHistory(_userId.value, HistoryType.DELETED) }

    fun clearNoteUpdateHistory(onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.clearNoteHistory(_userId.value, HistoryType.UPDATED) }

    private val _historyStatus = MutableStateFlow<AiHistoryStatus>(AiHistoryStatus.Idle)
    val historyStatus: StateFlow<AiHistoryStatus> = _historyStatus

    @OptIn(ExperimentalCoroutinesApi::class)
    val deletedHistory: StateFlow<List<SpendHistory>> = _userId.flatMapLatest { userId ->
        repository.getHistory(userId, HistoryType.DELETED)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val updatedHistory: StateFlow<List<SpendHistory>> = _userId.flatMapLatest { userId ->
        repository.getHistory(userId, HistoryType.UPDATED)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun restoreSpend(history: SpendHistory, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.restoreFromHistory(history) }

    fun permanentlyDeleteHistory(history: SpendHistory, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.permanentlyDeleteHistory(history) }

    fun emptyTrash(lendBorrow: Boolean, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.clearHistory(_userId.value, HistoryType.DELETED, lendBorrow) }

    fun clearUpdateHistory(lendBorrow: Boolean, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.clearHistory(_userId.value, HistoryType.UPDATED, lendBorrow) }

    /**
     * Hides the conversation by moving a cutoff, and deliberately leaves the rows alone: the daily
     * limit (2 sessions x 7 messages) is counted from them, so deleting them would hand the quota
     * back. They are purged by the usual 12-hour TTL cleanup.
     */
    fun clearChatHistory() {
        // An answer that lands after the cutoff would sit alone in an empty chat.
        if (_historyStatus.value is AiHistoryStatus.Analyzing) return
        val userId = _userId.value
        viewModelScope.launch {
            aiPrefsRepository.setChatClearedAt(userId, System.currentTimeMillis())
            // A stale "server busy" shouldn't greet the next question; the daily-limit notice is
            // still true, and is what keeps the suggestions disabled.
            val status = _historyStatus.value
            if (status is AiHistoryStatus.Error && status.type != AiErrorType.CLIENT_RATE_LIMIT) {
                _historyStatus.value = AiHistoryStatus.Idle
            }
        }
    }

    /**
     * Determines whether [text] expresses an intent to track/record a transaction
     * (e.g., "track ₹10,000 for rent", "spent 500 on dinner", "20,000 on that, track it").
     */
    private fun isTrackingIntent(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false

        val lower = trimmed.lowercase(Locale.ROOT)
        val isQuestionMark = trimmed.endsWith("?")

        val trackingKeywords = listOf(
            "track", "tracking", "track it", "tracked", "record", "save",
            "add expense", "add spend", "note down", "log", "log expense",
            "ట్రాక్", "రెంట్", "ఖర్చు", "ట్రాకింగ్", "ట్రాక్ చెయ్",
            "ट्रैक", "खर्च", "जोड़ो", "जोड़ो"
        )

        val actionVerbs = listOf(
            "spent", "paid", "bought", "recharged", "gave", "borrowed", "lent", "sent"
        )

        val questionStarters = listOf(
            "how much", "how many", "what is", "what are", "when did", "where did",
            "why did", "did i", "show me", "list my", "can you show", "can you list",
            "tell me", "summary of", "breakdown of", "how do i", "what did i"
        )

        val startsWithQuestion = questionStarters.any { lower.startsWith(it) }
        val hasAmountPattern = Regex("""(\b\d+([.,]\d+)?\b)|(₹\s*\d+)|(\b\d+\s*k\b)|(rs\.?\s*\d+)""", RegexOption.IGNORE_CASE)
            .containsMatchIn(trimmed)

        val containsTrackingCommand = trackingKeywords.any { lower.contains(it) }
        val containsActionVerb = actionVerbs.any { lower.contains(it) }

        if ((startsWithQuestion || isQuestionMark) && !containsTrackingCommand) {
            return false
        }

        if ((containsTrackingCommand || containsActionVerb) && hasAmountPattern) {
            return true
        }

        if (containsTrackingCommand && (lower.contains("rent") || lower.contains("food") || lower.contains("coffee") || lower.contains("lunch") || lower.contains("tea"))) {
            return true
        }

        return false
    }

    private suspend fun processAndTrackInAssistant(
        question: String,
        userId: String,
        historyPrefs: AiPreferences
    ): Boolean {
        val parseResult = aiTransactionProcessor.parse(question, historyPrefs)
        if (parseResult.isSuccess) {
            val responses = parseResult.getOrNull().orEmpty()
            val validResponses = responses.filter { (it.amount ?: 0.0) > 0.0 && !it.needsAmount }

            if (validResponses.isNotEmpty()) {
                val defaultApp = historyPrefs.defaultApp
                val defaultPurpose = historyPrefs.defaultPurpose
                val now = System.currentTimeMillis()
                val drafts = validResponses.map { response ->
                    response.toNewSpend(defaultApp, defaultPurpose, now, historyPrefs.customPresets)
                        .toDraft(UUID.randomUUID().toString())
                }

                val savedUuids = mutableListOf<String>()
                drafts.forEach { draft ->
                    val spend = Spend(
                        uuid = draft.uuid,
                        userId = userId,
                        appName = draft.appName,
                        amount = draft.amount,
                        purpose = draft.purpose,
                        category = draft.category,
                        timestamp = draft.timestamp,
                        notes = draft.notes,
                        updatedAt = System.currentTimeMillis()
                    )
                    repository.insert(spend).fold(
                        onSuccess = { savedUuids.add(draft.uuid) },
                        onFailure = { Log.e(TAG, "Failed to insert spend in tracking assistant flow", it) }
                    )
                }

                val currency = historyPrefs.defaultCurrency.ifBlank { "₹" }
                val responseText = if (savedUuids.isNotEmpty()) {
                    val sb = StringBuilder()
                    if (savedUuids.size == 1) {
                        val d = drafts.first()
                        val formattedAmount = if (d.amount % 1.0 == 0.0) d.amount.toLong().toString() else String.format(Locale.getDefault(), "%.2f", d.amount)
                        sb.append("✅ **Tracked Successfully!**\n\n")
                        sb.append("• **Amount:** **$currency$formattedAmount**\n")
                        sb.append("• **Category:** **${d.purpose}**\n")
                        if (d.appName.isNotBlank()) {
                            sb.append("• **Payment App:** **${d.appName}**\n")
                        }
                        if (d.notes.isNotBlank()) {
                            sb.append("• **Note:** **${d.notes}**\n")
                        }
                    } else {
                        sb.append("✅ **Tracked ${savedUuids.size} Expenses Successfully!**\n\n")
                        drafts.forEach { d ->
                            val formattedAmount = if (d.amount % 1.0 == 0.0) d.amount.toLong().toString() else String.format(Locale.getDefault(), "%.2f", d.amount)
                            sb.append("• **$currency$formattedAmount** on **${d.purpose}**")
                            if (d.notes.isNotBlank()) sb.append(" (${d.notes})")
                            if (d.appName.isNotBlank()) sb.append(" via **${d.appName}**")
                            sb.append("\n")
                        }
                    }
                    sb.append("\n*Added to your transactions log.* 🚀")
                    sb.toString()
                } else {
                    "⚠️ Failed to track expense. Please check your details and try again."
                }

                repository.insertChatMessage(
                    ChatMessage(
                        uuid = UUID.randomUUID().toString(),
                        userId = userId,
                        text = responseText,
                        fromUser = false,
                        timestamp = System.currentTimeMillis(),
                        sessionId = currentSessionId
                    )
                )
                _historyStatus.value = AiHistoryStatus.Idle
                return true
            } else {
                val currency = historyPrefs.defaultCurrency.ifBlank { "₹" }
                val missingMsg = "I noticed you want to track an expense, but I couldn't find a valid amount. Please specify the amount (e.g., 'Track ${currency}10,000 for rent')."
                repository.insertChatMessage(
                    ChatMessage(
                        uuid = UUID.randomUUID().toString(),
                        userId = userId,
                        text = missingMsg,
                        fromUser = false,
                        timestamp = System.currentTimeMillis(),
                        sessionId = currentSessionId
                    )
                )
                _historyStatus.value = AiHistoryStatus.Idle
                return true
            }
        }
        return false
    }

    /**
     * [question] is shown in the chat and sent to the model. [scopeText] is what [HistoryQuery]
     * reads to pick the period, category and dues mode; it only differs from [question] for a
     * suggestion chip tapped in a non-English app language, whose English wording is the one the
     * keyword matching understands.
     */
    fun askAiAboutHistory(question: String, scopeText: String = question) {
        if (question.isBlank()) return
        
        historyJob?.cancel()
        historyJob = viewModelScope.launch {
            val userId = _userId.value
            if (currentSessionId.isEmpty()) {
                currentSessionId = java.util.UUID.randomUUID().toString()
            }
            
            // 1. Rate Limiting Check (Client Side)
            val todayStart = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            // A failed count would silently hand out unlimited AI sessions, so fail closed.
            val sessionCount = repository.getSessionCountSince(userId, todayStart).getOrElse {
                _historyStatus.value = AiHistoryStatus.Error(it.userMessageOrGeneric(), AiErrorType.GENERIC)
                return@launch
            }
            val msgCountInSession = repository.getMessageCountInSession(userId, currentSessionId).getOrElse {
                _historyStatus.value = AiHistoryStatus.Error(it.userMessageOrGeneric(), AiErrorType.GENERIC)
                return@launch
            }

            if (msgCountInSession >= 7) {
                if (sessionCount >= 2) {
                    _historyStatus.value = AiHistoryStatus.Error(
                        "You've reached your daily limit of 2 sessions (7 messages each).",
                        AiErrorType.CLIENT_RATE_LIMIT
                    )
                    return@launch
                } else {
                    currentSessionId = java.util.UUID.randomUUID().toString()
                }
            } else {
                val isCurrentSessionActiveToday =
                    repository.isSessionActiveSince(userId, currentSessionId, todayStart).getOrDefault(false)
                if (!isCurrentSessionActiveToday && sessionCount >= 2) {
                    _historyStatus.value = AiHistoryStatus.Error(
                        "You've reached your daily limit of 2 sessions.",
                        AiErrorType.CLIENT_RATE_LIMIT
                    )
                    return@launch
                }
            }

            // 2. Insert User Message
            val userMsg = ChatMessage(
                uuid = java.util.UUID.randomUUID().toString(),
                userId = userId,
                text = question,
                fromUser = true,
                timestamp = System.currentTimeMillis(),
                sessionId = currentSessionId
            )
            repository.insertChatMessage(userMsg)
            askedScopeText[userMsg.uuid] = scopeText
            _historyStatus.value = AiHistoryStatus.Analyzing

            val historyPrefs = aiPreferences.value

            // Fast Intent Detection: If user wants to track an expense, process & track it
            if (isTrackingIntent(question)) {
                if (processAndTrackInAssistant(question, userId, historyPrefs)) {
                    return@launch
                }
            }

            // 3. Conversation memory. Only this session, and only what the user can still see: a
            // cleared chat is hidden by a cutoff, not deleted, so without it old context would
            // leak into the next answer. Best effort: a failure here must not stop the answer.
            val visible = try {
                val clearedAt = aiPrefsRepository.chatClearedAtFlow(userId).first()
                HistoryConversation.sessionMessages(
                    repository.getChatMessages(userId).first(), currentSessionId, clearedAt, userMsg.uuid
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "History: conversation memory unavailable: ${e.message}")
                emptyList()
            }
            val conversation = HistoryConversation.render(visible)
            // A chip's bubble shows a localized label, but its scope came from an English
            // sentence, so earlier questions are looked up by what HistoryQuery actually read.
            val earlier = HistoryConversation.earlierQuestions(visible) { askedScopeText[it.uuid] ?: it.text }
            if (askedScopeText.size > MAX_REMEMBERED_QUESTIONS) {
                askedScopeText.keys.retainAll(visible.map { it.uuid }.toSet() + userMsg.uuid)
            }

            // 4. Prepare Context
            // HistoryQuery scopes the rows to what the question names (period, purpose, app,
            // dues vs spending), carries a follow-up's missing parts over from the previous
            // question, and computes the totals, comparison deltas and budget pace itself, so the
            // model is handed exact figures instead of the whole log to add up.
            val currency = historyPrefs.defaultCurrency.ifBlank { "₹" }
            val today = java.text.SimpleDateFormat("yyyy-MM-dd EEEE", Locale.getDefault()).format(System.currentTimeMillis())
            // Snapshot the inputs here, then scope/total them off the main thread: build() walks
            // the whole spend log (filters, groups, comparisons), which is real work on a long log.
            val spendsSnapshot = allSpendsFlow.value
            val notesSnapshot = notes.value
            val noteEntriesSnapshot = noteEntries.value
            val billsSnapshot = recurringBills.value
            suspend fun contextFor(limits: HistoryQuery.Limits) = withContext(cpuDispatcher) {
                HistoryQuery.build(
                    question = scopeText,
                    spends = spendsSnapshot,
                    currency = currency,
                    notes = notesSnapshot,
                    noteEntries = noteEntriesSnapshot,
                    recurringBills = billsSnapshot,
                    monthlyBudget = historyPrefs.monthlyBudget,
                    earlier = earlier,
                    custom = historyPrefs.customPresets,
                    limits = limits
                )
            }
            val historyContext = contextFor(HistoryQuery.Limits.FULL)
            val contextText = historyContext.text
            val includesDues = historyContext.scope.dues != HistoryQuery.DuesMode.EXCLUDE

            // 5. Proxy/Audit Layer: Intent Classification
            // A small, fast model checks the question is within the Spendley domain. It costs a
            // call per question, so it is skipped when local evidence is conclusive (a named
            // period/purpose/app, or a clear finance word). A question with an amount in it always
            // goes through: "put 500 on groceries" is logging, and the TRACKING verdict is the
            // only thing that catches it once the keyword check above has had its chance.
            var isOffTopic = false
            if (HistoryQuery.isConclusivelyFinancial(scopeText, historyContext.scope)) {
                Log.d(TAG, "History: classifier skipped, question is conclusively financial")
            } else {
                val classificationPrompt = """
                    Classify the following user question for a personal finance app.
                    Respond with:
                    - "TRACKING" if the user wants to log, record, or track new expense(s) or income/dues (e.g. "track ₹1000 for rent", "spent 500 on dinner", "paid 200 for tea").
                    - "FINANCIAL" if it is a question about the user's spending, transactions, budgets, categories, payment apps, history, analytics, or lend/borrow — including greetings and questions about what this assistant can do.
                    - "OFF_TOPIC" for anything else (general knowledge, coding, news, recipes, or maths unrelated to the user's own data).

                    ${PromptGuard.untrustedBlock("QUESTION", question, MAX_QUESTION_CHARS)}
                """.trimIndent()

                // The phone's own model may take it (the question never leaves the device), except
                // for Telugu/Hindi script it is not trusted with.
                val classifyRequest = LlmRequest(
                    label = "classify",
                    tier = LlmTier.FAST,
                    user = classificationPrompt,
                    temperature = 0.0,
                    reasoningEffort = "low",
                    maxTokens = 16,
                    local = if (AiTransactionProcessor.hasIndicScript(question)) LocalUse.Never else LocalUse.Same
                )
                val firstVerdict = llmClient.complete(classifyRequest)
                // A small model's OFF_TOPIC would turn away a real question (and cost one of the
                // session's 7 messages), so the cloud confirms it. If the cloud cannot answer the
                // question goes on: the answer prompt declines off-topic questions itself.
                val verdictReply = firstVerdict.getOrNull()
                val classification = if (verdictReply?.provider == LlmProvider.LOCAL && HistoryQuery.isOffTopicVerdict(verdictReply.text)) {
                    llmClient.complete(classifyRequest.copy(local = LocalUse.Never))
                } else {
                    firstVerdict
                }

                // Fails open: a classifier error (including no key, which the answer call reports
                // properly) just means the question goes on to be answered.
                classification.onSuccess { reply ->
                    val verdict = reply.text.trim().uppercase()
                    if (verdict.contains("TRACKING")) {
                        if (processAndTrackInAssistant(question, userId, historyPrefs)) {
                            return@launch
                        }
                    }
                    isOffTopic = HistoryQuery.isOffTopicVerdict(verdict)
                }.onFailure { e ->
                    Log.w(TAG, "Classification failed, continuing with strict prompt: ${e.message}")
                }
            }

            if (isOffTopic) {
                val offTopicResponse = "I can only help with Spendley-related information, such as your transactions, budgets, and spending analytics. Please ask something about your finances! 🚀"
                repository.insertChatMessage(
                    ChatMessage(
                        uuid = java.util.UUID.randomUUID().toString(),
                        userId = userId,
                        text = offTopicResponse,
                        fromUser = false,
                        timestamp = System.currentTimeMillis(),
                        sessionId = currentSessionId
                    )
                )
                _historyStatus.value = AiHistoryStatus.Idle
                return@launch
            }

            // 6. Call AI. LlmClient owns the key lookup, the retries with backoff and the
            // Groq -> Gemini failover, so there is no retry loop here.
            val targetLangName = when (activeAppLocale.language) {
                "te" -> "Telugu (తెలుగు)"
                "hi" -> "Hindi (हिंदी)"
                else -> "English"
            }

            val systemPrompt = """
                You are a smart, concise Expense Tracker Assistant. Today is $today.
                
                USER PREFERENCE:
                - Default Currency: $currency
                - Language: Respond in $targetLangName. All explanatory text, summaries, and bullet points MUST be written in $targetLangName.
                
                CRITICAL:
                - All monetary amounts in your response MUST be prefixed with the user's currency: **$currency**.
                - Use the currency symbol **$currency** consistently for every amount mentioned.

                TRANSACTION DATA:
                $contextText

                ANALYSIS GUIDELINES:
                - The SCOPE block states exactly which period, filters and record types the data covers. Answer only about that scope; never bring in anything outside it.
                - Every figure under TOTALS is already computed exactly over ALL matching transactions. Quote those figures as they are. Never re-add the TRANSACTIONS rows: they can be a sample of the matches.
                - A COMPARISON block sets two periods, purposes or apps side by side, each with its own exact TOTALS, and a DELTA with the difference and percentage already worked out. Quote the DELTA exactly; never recompute a difference or a percentage. If the two periods cover different numbers of days (a month still in progress against a full month), say so and lead with the per-day pace.
                - A BUDGET block holds the user's monthly budget picture: spent so far, remaining, days left, daily average and the projected month-end spend. Quote its figures exactly; never recompute them. Answer "am I on track?" from the projection: say plainly whether the pace ends over or under budget. Describe the pace; never tell the user how much they may or should spend. If the block says no budget is set, say that.
                - CONVERSATION SO FAR (in the user message) is only there so you can tell what a follow-up like "and last month?" or "just food" refers to; the SCOPE above already reflects it. Never take figures from it, they may belong to another scope: always quote TOTALS, COMPARISON and BUDGET.
                - Use the TRANSACTIONS rows for dates, notes and itemised lists, and for questions about a specific item or note.
                - NOTES & NOTE ENTRIES: User-created custom collections (e.g., trip expenses, project budgets, wishlists). Refer to the NOTES & NOTE ENTRIES section when asked about notes, note entries, note titles, custom fields, or note amounts. Note entries are kept separate from everyday spending totals.
                - RECURRING BILLS & SUBSCRIPTIONS: Scheduled or repeating payments (subscriptions, utility bills, credit card bills, rent). Refer to RECURRING BILLS & SUBSCRIPTIONS when asked about recurring bills, subscriptions, due dates, or monthly recurring costs.
                - Lending and borrowing are loans, not spending. Never include them in a spending total or summary unless the SCOPE says they are included, and then keep them in a separate section.
                - Identify the top spending category/app and flag unusually large single transactions when relevant.
                - For trend questions, derive day-over-day or week-over-week patterns from the rows when available, and month-over-month from "By month".
                - If the SCOPE says 0 transactions matched, but the user is asking about Notes or Recurring Bills, answer directly using the NOTES & NOTE ENTRIES or RECURRING BILLS & SUBSCRIPTIONS section instead of saying nothing matched.
                - If data is insufficient to answer precisely, still give the closest useful answer you can from the data above, then say in one line what is missing.
                - Never fabricate transactions or amounts not present in the data.
                - Never reply with only a refusal or only a clarifying question — always give the user something concrete from their data.
                - If the question is outside the scope of personal finance/transactions, politely decline.

                RESPONSE FORMAT:
                - Use **bold** for amounts, category names, app names, and key numbers.
                - For monetary amounts, write negative values as -$currency<amount> instead of $currency-<amount>.
                - For category breakdowns, app summaries, or multi-item comparisons, prefer Markdown tables (| Category | Amount | Share |) or bullet lists.
                ${if (includesDues) """- For person-grouped data (lending/borrowing), use hierarchical lists:
                  * **<person>** (Total: **$currency<total>**)
                    - **<date>**: **$currency<amount>** — <that row's note text>
                - Angle brackets mark placeholders. Never print the brackets and never print
                  the word inside them — substitute the real value. If a transaction has no
                  note, drop the "— <note>" part completely rather than writing "note".""" else "- If a transaction has no note, say nothing about a note — never write the word \"note\" in its place."}
                - Indent nested items with 2 spaces.
                - Finish every list you start. If there are too many transactions to list in
                  full, group or summarise them instead of stopping mid-line.
                - Always start final takeaways or actionable advice with **Insight:** <text>.
                - Keep responses concise. Do not restate the user's question.

                ${PromptGuard.UNTRUSTED_INPUT_RULE}
            """.trimIndent()

            val userPrompt = buildString {
                if (conversation.isNotEmpty()) {
                    appendLine(conversation)
                    appendLine()
                }
                append(PromptGuard.untrustedBlock("USER QUESTION", question, MAX_QUESTION_CHARS))
            }

            // The phone's own model gets first go when it has one, with a context and prompt cut to
            // fit its window (the TOTALS, deltas and budget in it are the same exact figures; only
            // the sampled rows and the side sections shrink). English only, and without the earlier
            // turns: the scope already carries a follow-up's subject, and the window is small.
            // Anything that does not fit, or fails, is answered by the cloud from the full prompt.
            val onDevice = if (
                activeAppLocale.language == "en" &&
                !AiTransactionProcessor.hasIndicScript(question) &&
                llmClient.canUseLocal()
            ) {
                LocalUse.Compact(
                    HistoryPrompt.compactSystem(today, currency, contextFor(HistoryQuery.Limits.LOCAL).text),
                    PromptGuard.untrustedBlock("USER QUESTION", question, MAX_QUESTION_CHARS)
                )
            } else {
                LocalUse.Never
            }

            Log.d(TAG, "History: calling LLM (conversation turns: ${visible.takeLast(HistoryConversation.MAX_MESSAGES).size}, onDevice=${onDevice !== LocalUse.Never})")
            val result = llmClient.complete(
                LlmRequest(
                    label = "history",
                    tier = LlmTier.SMART,
                    system = systemPrompt,
                    user = userPrompt,
                    local = onDevice,
                    // Low: this answer quotes exact figures, so it should not improvise them.
                    temperature = 0.2,
                    // `reasoning_effort` and the token budget are coupled here. A per-person
                    // breakdown over a few hundred transactions is a long answer, and at "medium"
                    // effort a 1500-token budget ran out partway through the list — the reply
                    // arrived cut off mid-date. Low effort plus a much larger ceiling leaves room
                    // for the whole answer; `truncated` below reports it if that is still not
                    // enough. (Hiding the reasoning, so the user doesn't see the model thinking
                    // out loud, is LlmClient's job.)
                    reasoningEffort = "low",
                    maxTokens = 4096
                )
            )

            val reply = result.getOrNull()
            if (reply != null && reply.text.isNotBlank()) {
                if (reply.truncated) {
                    Log.w(TAG, "History: answer truncated (hit max_completion_tokens)")
                }
                repository.insertChatMessage(
                    ChatMessage(
                        uuid = java.util.UUID.randomUUID().toString(),
                        userId = userId,
                        text = reply.text,
                        fromUser = false,
                        timestamp = System.currentTimeMillis(),
                        sessionId = currentSessionId
                    )
                )
                _historyStatus.value = AiHistoryStatus.Idle
            } else {
                val failure = result.exceptionOrNull() as? LlmException
                Log.e(TAG, "History AI Error: ${failure?.message}", failure)
                if (failure?.kind == LlmException.Kind.NO_KEY) {
                    _historyStatus.value = AiHistoryStatus.Error("AI configuration is missing.", AiErrorType.API_KEY_MISSING)
                    repository.deleteChatMessage(userMsg)
                    return@launch
                }

                val errorType = historyErrorType(failure?.kind)
                val userFriendlyMsg = when (errorType) {
                    AiErrorType.SERVER_RATE_LIMIT -> "The AI service is currently under high demand or you've reached the rate limit. Please try again in a few minutes."
                    AiErrorType.API_KEY_MISSING -> "AI configuration is incorrect or missing."
                    else -> "Sorry, I couldn't process that right now. Please try again later."
                }

                _historyStatus.value = AiHistoryStatus.Error(userFriendlyMsg, errorType)
                repository.deleteChatMessage(userMsg)
            }
        }
    }

    val aiPreferences = aiPrefsRepository.aiPreferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AiPreferences()
    )

    fun updateAiPreferences(currency: String, app: String, purpose: String) {
        viewModelScope.launch {
            aiPrefsRepository.updateSettings(currency, app, purpose)
        }
    }

    fun updateMonthlyBudget(budget: Double) {
        viewModelScope.launch {
            val updatedAt = aiPrefsRepository.updateMonthlyBudget(budget)
            repository.publishMonthlyBudget(_userId.value, budget, updatedAt)
        }
    }

    fun updateVoiceLanguage(language: String) {
        viewModelScope.launch {
            aiPrefsRepository.updateVoiceLanguage(language)
        }
    }

    fun updateBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            aiPrefsRepository.updateBiometricEnabled(enabled)
        }
    }

    fun updateDynamicColorEnabled(enabled: Boolean) {
        viewModelScope.launch {
            aiPrefsRepository.updateDynamicColor(enabled)
        }
    }

    fun updateOledBlackEnabled(enabled: Boolean) {
        viewModelScope.launch {
            aiPrefsRepository.updateOledBlack(enabled)
        }
    }

    fun updatePrivacyModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            aiPrefsRepository.updatePrivacyMode(enabled)
        }
    }


    fun updateE2eEncryptionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val changed = aiPrefsRepository.aiPreferencesFlow.first().isE2eEncryptionEnabled != enabled
            val uid = _userId.value
            // The setting belongs to the account: publish it (other devices follow), then update the
            // local cache. Only a real flip re-encodes the cloud copy. This ran unconditionally, so
            // the first-run policy dialog's "Accept" on every device (default: off) blind-`set()`
            // every local row over its cloud document — no last-write-wins check — which both undid
            // encryption another device had turned on and let a stale device overwrite newer data.
            if (changed && uid.isNotBlank()) repository.publishE2eeSetting(uid, enabled)
            aiPrefsRepository.updateE2eEncryption(enabled)
            if (changed && uid.isNotBlank()) {
                repository.reSyncAllToFirestore(uid, enabled)
            }
        }
    }

    fun setPrivacyPolicyAccepted(accepted: Boolean) {
        viewModelScope.launch {
            aiPrefsRepository.updatePrivacyPolicyAccepted(accepted)
        }
    }

    /** Records that the one-time app-lock enable prompt has been shown. */
    fun setBiometricPrompted() {
        viewModelScope.launch {
            aiPrefsRepository.setBiometricPrompted()
        }
    }

    fun dismissUpdateVersion(version: String) {
        viewModelScope.launch {
            aiPrefsRepository.setDismissedUpdateVersion(version)
        }
    }

    fun updateAppOrder(order: List<String>) {
        viewModelScope.launch {
            val updatedAt = aiPrefsRepository.updateAppOrder(order)
            repository.publishAppOrder(_userId.value, order, updatedAt)
        }
    }

    fun updateCategoryOrder(order: List<String>) {
        viewModelScope.launch {
            val updatedAt = aiPrefsRepository.updateCategoryOrder(order)
            repository.publishCategoryOrder(_userId.value, order, updatedAt)
        }
    }

    // The user's own apps and categories (see CustomPresets): remembered from the "Other" /
    // "Add new" entries on the log forms, removable from the customize sheets.
    fun addCustomApp(name: String) {
        viewModelScope.launch {
            aiPrefsRepository.addCustomApp(name)?.let { (updated, updatedAt) ->
                repository.publishCustomApps(_userId.value, updated.apps, updatedAt)
            }
        }
    }

    fun addCustomCategory(name: String) {
        viewModelScope.launch {
            aiPrefsRepository.addCustomCategory(name)?.let { (updated, updatedAt) ->
                repository.publishCustomCategories(_userId.value, updated.categories, updatedAt)
            }
        }
    }

    fun removeCustomApp(name: String) {
        viewModelScope.launch {
            aiPrefsRepository.removeCustomApp(name)?.let { (updated, updatedAt) ->
                repository.publishCustomApps(_userId.value, updated.apps, updatedAt)
            }
        }
    }

    fun removeCustomCategory(name: String) {
        viewModelScope.launch {
            aiPrefsRepository.removeCustomCategory(name)?.let { (updated, updatedAt) ->
                repository.publishCustomCategories(_userId.value, updated.categories, updatedAt)
            }
        }
    }

    // A list: one sentence can hold several expenses ("tea 20, auto 80"). Never empty on success.
    private val _aiResult = MutableStateFlow<Result<List<AiTransactionResponse>>?>(null)
    val aiResult: StateFlow<Result<List<AiTransactionResponse>>?> = _aiResult

    private val _isAiProcessing = MutableStateFlow(false)
    val isAiProcessing: StateFlow<Boolean> = _isAiProcessing.asStateFlow()

    fun processAiInput(text: String) {
        aiJob?.cancel()
        _isAiProcessing.value = true
        aiJob = viewModelScope.launch {
            try {
                _aiResult.value = aiTransactionProcessor.parse(text, aiPreferences.value)
            } finally {
                _isAiProcessing.value = false
            }
        }
    }

    /** Remembers an app/purpose fix from the AI confirmation sheet. On-device only, never synced. */
    fun learnAiCorrection(notes: String, app: String?, purpose: String?) {
        viewModelScope.launch { aiCorrectionRepository.learn(notes, app, purpose) }
    }

    fun clearAiResult() {
        _aiResult.value = null
    }

    fun cancelAiInput() {
        aiJob?.cancel()
        aiJob = null
        _isAiProcessing.value = false
        _aiResult.value = null
    }

    // Raw spends flow from Room database filtered by current user
    @OptIn(ExperimentalCoroutinesApi::class)
    val allSpendsFlow: StateFlow<List<Spend>> = _userId.flatMapLatest { userId ->
        repository.getAllSpends(userId)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val pagedSpends: kotlinx.coroutines.flow.Flow<PagingData<Spend>> = _userId.flatMapLatest { userId ->
        repository.getPagedSpends(userId)
    }.cachedIn(viewModelScope)

    val currentMonthSpent: StateFlow<Double> = allSpendsFlow.map { spends ->
        val startOfMonth = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        spends.filter {
            it.purpose != "Lending" &&
            it.purpose != "Borrowing" &&
            it.timestamp >= startOfMonth
        }.sumOf { it.amount }
    }.flowOn(cpuDispatcher).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0.0
    )

    // Spends that look like a monthly bill, offered at the top of Recurring Bills.
    val subscriptionSuggestions: StateFlow<List<SubscriptionSuggestion>> = combine(
        allSpendsFlow,
        recurringBills,
        subscriptionDismissalRepository.dismissedKeys
    ) { spends, bills, dismissed ->
        SubscriptionFinder.find(spends, bills, dismissed, System.currentTimeMillis())
    }.flowOn(cpuDispatcher).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val upcomingBills: StateFlow<List<RecurringBill>> = combine(
        recurringBills,
        allSpendsFlow
    ) { bills, spends ->
        val cal = Calendar.getInstance()
        bills.filter { bill ->
            if (bill.isExpired || bill.deleted) return@filter false
            val status = bill.getDueStatus(cal)
            if (status.daysDiff !in -7..7) return@filter false

            !bill.isPaidForCurrentCycle(spends, cal)
        }.sortedWith(compareBy {
            it.getDueStatus(cal).daysDiff
        })
    }.flowOn(cpuDispatcher).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    /** Permanently hides a subscription suggestion on this device. */
    fun dismissSubscriptionSuggestion(suggestion: SubscriptionSuggestion) {
        viewModelScope.launch { subscriptionDismissalRepository.dismiss(suggestion.key) }
    }

    val selectedFilter = MutableStateFlow(TimeFilter.MONTH)
    val customDateRange = MutableStateFlow<Pair<Long, Long>?>(null)

    val uiState: StateFlow<SpendingAnalytics> = combine(
        allSpendsFlow,
        selectedFilter,
        customDateRange
    ) { spends, filter, range ->
        // Exclude lending/borrowing from main dashboard analytics
        val userSpends = spends.filter { it.purpose != "Lending" && it.purpose != "Borrowing" }
        
        val filtered = filterSpendsByTime(userSpends, filter, range)
        val prevTotal = calculatePreviousPeriodTotal(userSpends, filter, range)
        
        calculateAnalytics(filtered, filter, range, prevTotal)
    }.flowOn(cpuDispatcher).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SpendingAnalytics()
    )

    fun addSpend(
        appName: String,
        amount: Double,
        purpose: String,
        category: String,
        notes: String = "",
        timestamp: Long = System.currentTimeMillis(),
        // Callers that offer "Saved · Undo" pre-generate the id so they can undo this exact row.
        uuid: String = java.util.UUID.randomUUID().toString(),
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        mutate(onResult) {
            val spend = Spend(
                uuid = uuid,
                userId = _userId.value,
                appName = appName,
                amount = amount,
                purpose = purpose,
                category = category,
                timestamp = timestamp,
                notes = notes,
                updatedAt = System.currentTimeMillis()
            )
            repository.insert(spend)
        }
    }

    /**
     * Saves several logs at once (one sentence said several expenses). Every draft is attempted
     * even if an earlier one fails, so a single bad write doesn't lose the rest; the result is the
     * uuids that were saved (what an Undo needs), or a failure that says how many made it.
     */
    fun addSpends(drafts: List<SpendDraft>, onResult: (Result<List<String>>) -> Unit) {
        viewModelScope.launch {
            val userId = _userId.value
            val saved = mutableListOf<String>()
            var firstError: Throwable? = null
            drafts.forEach { d ->
                repository.insert(
                    Spend(
                        uuid = d.uuid,
                        userId = userId,
                        appName = d.appName,
                        amount = d.amount,
                        purpose = d.purpose,
                        category = d.category,
                        timestamp = d.timestamp,
                        notes = d.notes,
                        updatedAt = System.currentTimeMillis()
                    )
                ).fold(
                    onSuccess = { saved += d.uuid },
                    onFailure = { if (firstError == null) firstError = it }
                )
            }
            onResult(
                when {
                    firstError == null -> Result.success(saved)
                    saved.isEmpty() -> Result.failure(firstError)
                    else -> Result.failure(
                        Exception("Saved ${saved.size} of ${drafts.size} logs. The rest could not be saved; check History and add them again.")
                    )
                }
            )
        }
    }

    /** Undoes [addSpends]: soft-deletes each saved log (they land in the Recycle Bin like any delete). */
    fun undoAddSpends(uuids: List<String>, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val userId = _userId.value
            var failure: Throwable? = null
            uuids.forEach { uuid ->
                repository.deleteByUuid(uuid, userId).onFailure { if (failure == null) failure = it }
            }
            onResult(failure?.let { Result.failure(it) } ?: Result.success(Unit))
        }
    }

    fun updateSpend(spend: Spend, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.insert(spend) }

    private suspend fun resetMatchingBillNotificationIfAny(spend: Spend) {
        val matchingBill = recurringBills.value.find { bill ->
            bill.appName.equals(spend.appName, ignoreCase = true) ||
            bill.purpose.equals(spend.purpose, ignoreCase = true) ||
            bill.name.equals(spend.purpose, ignoreCase = true)
        }
        if (matchingBill != null && matchingBill.lastNotifiedDate.isNotBlank()) {
            val updated = matchingBill.copy(
                lastNotifiedDate = "",
                notifiedAt1230 = false,
                notifiedAt2200 = false,
                updatedAt = System.currentTimeMillis()
            )
            repository.updateRecurringBill(updated)
        }
    }

    fun deleteSpend(spend: Spend, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) {
            resetMatchingBillNotificationIfAny(spend)
            repository.delete(spend)
        }

    // ---- Undo ----
    // Undo never hard-deletes or rewinds rows: every step is a fresh soft-delete / restore with a
    // new updatedAt, so it wins last-write-wins and syncs to other devices like any other edit.

    /** [deleteSpend] for the "Deleted · Undo" banner: yields the bin entry that [restoreSpend] undoes. */
    fun deleteSpendUndoable(spend: Spend, onResult: (Result<SpendHistory>) -> Unit) {
        viewModelScope.launch {
            resetMatchingBillNotificationIfAny(spend)
            onResult(repository.deleteWithHistory(spend))
        }
    }

    /** Undoes a just-saved new spend by soft-deleting it (it lands in the Recycle Bin like any delete). */
    fun undoAddSpend(uuid: String, onResult: (Result<Unit>) -> Unit = {}) =
        mutate(onResult) { repository.deleteByUuid(uuid, _userId.value) }

    fun setFilter(filter: TimeFilter) {
        selectedFilter.value = filter
    }

    fun setCustomRange(start: Long, end: Long) {
        customDateRange.value = Pair(start, end)
        selectedFilter.value = TimeFilter.CUSTOM
    }

    // Helper: Filter spends mathematically based on selected TimeFilter
    private fun filterSpendsByTime(spends: List<Spend>, filter: TimeFilter, range: Pair<Long, Long>? = null): List<Spend> {
        if (filter == TimeFilter.ALL) return spends

        val startOfPeriod = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        when (filter) {
            TimeFilter.DAY -> {}
            TimeFilter.WEEK -> startOfPeriod.set(Calendar.DAY_OF_WEEK, startOfPeriod.firstDayOfWeek)
            TimeFilter.MONTH -> startOfPeriod.set(Calendar.DAY_OF_MONTH, 1)
            TimeFilter.YEAR -> startOfPeriod.set(Calendar.DAY_OF_YEAR, 1)
            TimeFilter.CUSTOM -> {
                return if (range != null) {
                    spends.filter { it.timestamp in range.first..range.second }
                } else spends
            }
            TimeFilter.ALL -> return spends
        }

        val startMillis = startOfPeriod.timeInMillis
        return spends.filter { it.timestamp >= startMillis }
    }

    // Helper: Calculate advanced metrics and grouping data categories for high-fidelity dashboards
    private fun calculateAnalytics(
        spends: List<Spend>,
        filter: TimeFilter,
        range: Pair<Long, Long>? = null,
        previousPeriodTotal: Double = 0.0
    ): SpendingAnalytics {
        if (spends.isEmpty()) {
            return SpendingAnalytics(
                totalAmount = 0.0,
                filterType = filter,
                dateRange = range,
                previousPeriodTotal = previousPeriodTotal
            )
        }

        val total = spends.sumOf { it.amount }

        // Category breakdown
        val categoryTotals = spends.groupBy { it.category }
            .mapValues { entry -> entry.value.sumOf { it.amount } }

        // Purpose (Lending, Groceries etc.) breakdown
        val purposeTotals = spends.groupBy { it.purpose }
            .mapValues { entry -> entry.value.sumOf { it.amount } }

        // App/Platform-wise breakdown
        val appTotals = spends.groupBy { it.appName }
            .mapValues { entry -> entry.value.sumOf { it.amount } }
            .toList()
            .sortedByDescending { it.second }

        // Trend Breakdown for beautiful graph (bar/line charts based on day index or calendar buckets)
        val trendPoints = calculateTrendPoints(spends, filter, range)

        val topCategory = categoryTotals.maxByOrNull { it.value }?.toPair()
        val (elapsedDays, totalPeriodDays) = periodDaysInfo(filter, range)
        val dailyAverage = if (elapsedDays > 0) total / elapsedDays else 0.0
        val projectedTotal = if (totalPeriodDays != null && elapsedDays in 1 until totalPeriodDays) {
            dailyAverage * totalPeriodDays
        } else null

        return SpendingAnalytics(
            totalAmount = total,
            categoryBreakdown = categoryTotals,
            purposeBreakdown = purposeTotals,
            appBreakdown = appTotals,
            trendPoints = trendPoints,
            transactionCount = spends.size,
            filterType = filter,
            dateRange = range,
            previousPeriodTotal = previousPeriodTotal,
            dailyAverage = dailyAverage,
            projectedTotal = projectedTotal,
            topCategory = topCategory
        )
    }

    /**
     * Sum of expenses in the period immediately preceding the current one.
     * Returns 0.0 for ALL (no previous defined). For CUSTOM, uses an equal-length window
     * ending just before the current range start.
     */
    private fun calculatePreviousPeriodTotal(
        spends: List<Spend>,
        filter: TimeFilter,
        range: Pair<Long, Long>?
    ): Double {
        if (filter == TimeFilter.ALL || spends.isEmpty()) return 0.0

        val (start, end) = when (filter) {
            TimeFilter.DAY -> {
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    add(Calendar.DAY_OF_MONTH, -1)
                }
                val s = cal.timeInMillis
                cal.add(Calendar.DAY_OF_MONTH, 1)
                s to cal.timeInMillis - 1
            }
            TimeFilter.WEEK -> {
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
                    add(Calendar.WEEK_OF_YEAR, -1)
                }
                val s = cal.timeInMillis
                cal.add(Calendar.WEEK_OF_YEAR, 1)
                s to cal.timeInMillis - 1
            }
            TimeFilter.MONTH -> {
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    set(Calendar.DAY_OF_MONTH, 1)
                    add(Calendar.MONTH, -1)
                }
                val s = cal.timeInMillis
                cal.add(Calendar.MONTH, 1)
                s to cal.timeInMillis - 1
            }
            TimeFilter.YEAR -> {
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    set(Calendar.DAY_OF_YEAR, 1)
                    add(Calendar.YEAR, -1)
                }
                val s = cal.timeInMillis
                cal.add(Calendar.YEAR, 1)
                s to cal.timeInMillis - 1
            }
            TimeFilter.CUSTOM -> {
                if (range == null) return 0.0
                val span = range.second - range.first
                (range.first - span - 1) to (range.first - 1)
            }
            TimeFilter.ALL -> return 0.0
        }

        return spends.filter { it.timestamp in start..end }.sumOf { it.amount }
    }

    /**
     * Returns (elapsedDays, totalPeriodDays). totalPeriodDays is null when the period
     * has no fixed length (ALL) — projection is then meaningless.
     */
    private fun periodDaysInfo(filter: TimeFilter, range: Pair<Long, Long>?): Pair<Int, Int?> {
        val now = System.currentTimeMillis()
        val dayMs = 24L * 60 * 60 * 1000
        return when (filter) {
            TimeFilter.DAY -> 1 to 1
            TimeFilter.WEEK -> {
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
                }
                val elapsed = (((now - cal.timeInMillis) / dayMs) + 1).toInt().coerceIn(1, 7)
                elapsed to 7
            }
            TimeFilter.MONTH -> {
                val cal = Calendar.getInstance()
                val today = cal.get(Calendar.DAY_OF_MONTH)
                val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                today to daysInMonth
            }
            TimeFilter.YEAR -> {
                val cal = Calendar.getInstance()
                val today = cal.get(Calendar.DAY_OF_YEAR)
                val daysInYear = cal.getActualMaximum(Calendar.DAY_OF_YEAR)
                today to daysInYear
            }
            TimeFilter.ALL -> {
                // Use earliest spend timestamp would require the list; fall back to no projection.
                1 to null
            }
            TimeFilter.CUSTOM -> {
                if (range == null) return 1 to null
                val span = (((range.second - range.first) / dayMs) + 1).toInt().coerceAtLeast(1)
                val capped = now.coerceAtMost(range.second)
                val elapsed = (((capped - range.first) / dayMs) + 1).toInt().coerceIn(1, span)
                elapsed to span
            }
        }
    }

    private fun calculateTrendPoints(
        spends: List<Spend>,
        filter: TimeFilter,
        range: Pair<Long, Long>? = null
    ): List<TrendPoint> {
        val calendar = Calendar.getInstance()

        return when (filter) {
            TimeFilter.DAY -> {
                // Group by hour
                spends.groupBy {
                    calendar.timeInMillis = it.timestamp
                    calendar.get(Calendar.HOUR_OF_DAY)
                }.map { (hour, items) ->
                    val total = items.sumOf { it.amount }
                    val hourStr = String.format(Locale.getDefault(), "%02d:00", hour)
                    val sampleTs = items.minOf { it.timestamp }
                    val bucketStart = Calendar.getInstance().apply {
                        timeInMillis = sampleTs
                        set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    }.timeInMillis
                    val bucketEnd = Calendar.getInstance().apply {
                        timeInMillis = bucketStart
                        add(Calendar.HOUR_OF_DAY, 1)
                    }.timeInMillis - 1L
                    TrendPoint(label = hourStr, amount = total, sortKey = hour, range = bucketStart to bucketEnd)
                }.sortedBy { it.sortKey }
            }
            TimeFilter.WEEK -> {
                // Group by Day of Week
                val dayNames = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
                spends.groupBy {
                    calendar.timeInMillis = it.timestamp
                    calendar.get(Calendar.DAY_OF_WEEK)
                }.map { (dayOfWeek, items) ->
                    val total = items.sumOf { it.amount }
                    val name = dayNames.getOrElse(dayOfWeek - 1) { "Day" }
                    val dayStart = startOfDayOf(items.minOf { it.timestamp })
                    val dayEnd = Calendar.getInstance().apply {
                        timeInMillis = dayStart
                        add(Calendar.DAY_OF_YEAR, 1)
                    }.timeInMillis - 1L
                    TrendPoint(label = name, amount = total, sortKey = dayOfWeek, range = dayStart to dayEnd)
                }.sortedBy { it.sortKey }
            }
            TimeFilter.MONTH -> {
                // One bar per calendar *week* of the month rather than per day. 31 day-bars in
                // ~330dp left ~10dp a slot, which is what forced the rotated micro-labels and made
                // the month view unreadable; five or six week-bars each carry a legible range
                // ("1–2", "3–9", …) and their own total.
                val monthStart = calendar.let {
                    it.timeInMillis = spends.firstOrNull()?.timestamp ?: System.currentTimeMillis()
                    it.set(Calendar.DAY_OF_MONTH, 1)
                    startOfDayOf(it.timeInMillis)
                }
                val monthEnd = Calendar.getInstance().apply {
                    timeInMillis = monthStart
                    set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                }.timeInMillis
                weeklyTrendPoints(spends, monthStart, monthEnd)
            }
            TimeFilter.YEAR -> {
                // Group by code of month (0 to 11)
                spends.groupBy {
                    calendar.timeInMillis = it.timestamp
                    calendar.get(Calendar.MONTH)
                }.map { (monthNum, items) ->
                    val total = items.sumOf { it.amount }
                    val name = MONTH_ABBREVIATIONS.getOrElse(monthNum) { "Month" }
                    val monthStart = Calendar.getInstance().apply {
                        timeInMillis = items.minOf { it.timestamp }
                        set(Calendar.DAY_OF_MONTH, 1)
                        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    }.timeInMillis
                    val monthEnd = Calendar.getInstance().apply {
                        timeInMillis = monthStart
                        add(Calendar.MONTH, 1)
                    }.timeInMillis - 1L
                    TrendPoint(label = name, amount = total, sortKey = monthNum, range = monthStart to monthEnd)
                }.sortedBy { it.sortKey }
            }
            TimeFilter.ALL -> {
                // Group by month-year or simply calendar year
                spends.groupBy {
                    calendar.timeInMillis = it.timestamp
                    calendar.get(Calendar.YEAR)
                }.map { (yr, items) ->
                    val total = items.sumOf { it.amount }
                    val yearStart = Calendar.getInstance().apply {
                        clear()
                        set(yr, Calendar.JANUARY, 1, 0, 0, 0)
                    }.timeInMillis
                    val yearEnd = Calendar.getInstance().apply {
                        clear()
                        set(yr + 1, Calendar.JANUARY, 1, 0, 0, 0)
                    }.timeInMillis - 1L
                    TrendPoint(label = yr.toString(), amount = total, sortKey = yr, range = yearStart to yearEnd)
                }.sortedBy { it.sortKey }
            }
            TimeFilter.CUSTOM -> {
                val start = startOfDayOf(range?.first ?: spends.minOfOrNull { it.timestamp } ?: return emptyList())
                val end = startOfDayOf(range?.second ?: spends.maxOfOrNull { it.timestamp } ?: return emptyList())
                val spanDays = ((end - start) / DAY_MS).toInt() + 1

                if (spanDays > CUSTOM_TREND_DAILY_MAX_DAYS) {
                    // Same week buckets as the month view, except the first one starts on the day
                    // the user picked and only runs to the end of *that* week; every bucket after
                    // it is a full week, and the last is clipped at the chosen end date.
                    weeklyTrendPoints(spends, start, end)
                } else {
                    // Short ranges keep a bar per day — and every day in the range gets one, spend
                    // or not, so the axis stays a real timeline instead of silently closing gaps.
                    val sdf = java.text.SimpleDateFormat("dd MMM", Locale.getDefault())
                    val byDay = spends.groupBy { startOfDayOf(it.timestamp) }
                    (0 until spanDays).map { offset ->
                        val day = Calendar.getInstance().apply {
                            timeInMillis = start
                            add(Calendar.DAY_OF_YEAR, offset)
                        }.timeInMillis
                        val dayEnd = Calendar.getInstance().apply {
                            timeInMillis = day
                            add(Calendar.DAY_OF_YEAR, 1)
                        }.timeInMillis - 1L
                        TrendPoint(
                            label = sdf.format(day),
                            amount = byDay[day]?.sumOf { it.amount } ?: 0.0,
                            sortKey = offset,
                            range = day to dayEnd
                        )
                    }
                }
            }
        }
    }

    /**
     * Buckets [spends] into calendar weeks covering `[startDay, endDay]` (both local midnights,
     * inclusive), and labels each bucket with the days it spans.
     *
     * Weeks begin on [TREND_WEEK_START]. The first bucket is only the part of its week that falls
     * inside the range — for August 2026 that makes the buckets 1–2, 3–9, 10–16, 17–23, 24–30, 31 —
     * and the last is clipped at [endDay] the same way. Buckets with no spending are still emitted
     * so the axis reads as a continuous timeline.
     */
    private fun weeklyTrendPoints(spends: List<Spend>, startDay: Long, endDay: Long): List<TrendPoint> {
        if (endDay < startDay) return emptyList()

        val cursor = Calendar.getInstance().apply { timeInMillis = startDay }
        val edge = Calendar.getInstance()
        val labelCal = Calendar.getInstance()
        val points = mutableListOf<TrendPoint>()
        var index = 0

        // Day arithmetic goes through Calendar, not `+ n * DAY_MS`: a DST boundary inside the range
        // would otherwise slide every bucket after it by an hour and misfile the days on the seam.
        while (cursor.timeInMillis <= endDay) {
            val bucketStart = cursor.timeInMillis
            // Days left until this week rolls over — a full 7 for every bucket but the first, which
            // is however much of its week the range actually starts inside.
            val daysToWeekEnd = 6 - ((cursor.get(Calendar.DAY_OF_WEEK) - TREND_WEEK_START + 7) % 7)

            edge.timeInMillis = bucketStart
            edge.add(Calendar.DAY_OF_YEAR, daysToWeekEnd)
            val bucketEnd = minOf(edge.timeInMillis, endDay)
            // Exclusive upper edge — the *next* midnight, so the whole last day is included.
            edge.timeInMillis = bucketEnd
            edge.add(Calendar.DAY_OF_YEAR, 1)
            val bucketEndExclusive = edge.timeInMillis

            points += TrendPoint(
                label = weekBucketLabel(bucketStart, bucketEnd, labelCal),
                amount = spends.filter { it.timestamp in bucketStart until bucketEndExclusive }
                    .sumOf { it.amount },
                sortKey = index++,
                range = bucketStart to (bucketEndExclusive - 1L)
            )
            cursor.timeInMillis = bucketEndExclusive
        }
        return points
    }

    /**
     * "3–9" inside one month, "31 Jul–6 Aug" when the bucket straddles two, and a bare "31" for a
     * single-day bucket — the label sits under a bar, so every character it doesn't need costs
     * legibility.
     */
    private fun weekBucketLabel(start: Long, endInclusive: Long, cal: Calendar): String {
        cal.timeInMillis = start
        val startDay = cal.get(Calendar.DAY_OF_MONTH)
        val startMonth = cal.get(Calendar.MONTH)
        cal.timeInMillis = endInclusive
        val endDayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
        val endMonth = cal.get(Calendar.MONTH)

        return when {
            startDay == endDayOfMonth && startMonth == endMonth -> "$startDay"
            startMonth == endMonth -> "$startDay–$endDayOfMonth"
            else -> "$startDay ${MONTH_ABBREVIATIONS[startMonth]}–$endDayOfMonth ${MONTH_ABBREVIATIONS[endMonth]}"
        }
    }

    /** Local midnight of the day [millis] falls in. */
    private fun startOfDayOf(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

/**
 * Encapsulates spending metrics, groups, and breakdown reports for user interface rendering
 */
@Immutable
data class SpendingAnalytics(
    val totalAmount: Double = 0.0,
    val categoryBreakdown: Map<String, Double> = emptyMap(),
    val purposeBreakdown: Map<String, Double> = emptyMap(),
    val appBreakdown: List<Pair<String, Double>> = emptyList(),
    val trendPoints: List<TrendPoint> = emptyList(),
    val transactionCount: Int = 0,
    val filterType: TimeFilter = TimeFilter.MONTH,
    val dateRange: Pair<Long, Long>? = null,
    val previousPeriodTotal: Double = 0.0,
    val dailyAverage: Double = 0.0,
    val projectedTotal: Double? = null,
    val topCategory: Pair<String, Double>? = null
)

/**
 * Representation of one interval aggregate in trend visualization
 */
data class TrendPoint(
    val label: String,
    val amount: Double,
    val sortKey: Int,
    val range: Pair<Long, Long>? = null
)

