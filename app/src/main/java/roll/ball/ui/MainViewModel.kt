package roll.ball.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import roll.ball.data.GoogleAuth
import roll.ball.data.TimesRepository
import roll.ball.game.Level1

class MainViewModel : ViewModel() {
    private val repo = TimesRepository()
    private val auth = Firebase.auth

    /** Aktualnie zalogowany użytkownik (null = niezalogowany). */
    val user: StateFlow<FirebaseUser?> = callbackFlow<FirebaseUser?> {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, auth.currentUser)

    var bestMs by mutableStateOf<Long?>(null); private set
    var syncMessage by mutableStateOf<String?>(null); private set

    fun loadBest() {
        viewModelScope.launch {
            runCatching { repo.best(Level1.ID) }.onSuccess { bestMs = it }
        }
    }

    fun submitTime(ms: Long) {
        viewModelScope.launch {
            syncMessage = "Zapisuję wynik…"
            runCatching { repo.submit(Level1.ID, ms) }
                .onSuccess {
                    bestMs = it
                    syncMessage = "Wynik zapisany w Firestore ✓"
                }
                .onFailure { syncMessage = "Błąd zapisu: ${it.message}" }
        }
    }

    fun signOut(context: Context) {
        val app = context.applicationContext
        viewModelScope.launch { runCatching { GoogleAuth.signOut(app) } }
    }
}