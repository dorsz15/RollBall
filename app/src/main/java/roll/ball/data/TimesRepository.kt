package roll.ball.data

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.tasks.await

/** Najlepszy czas gracza na poziom: dokument best_times/{uid}_{level}. */
class TimesRepository {
    private val db = Firebase.firestore

    private fun ref(uid: String, level: Int) =
        db.collection("best_times").document("${uid}_$level")

    /** Zapisuje wynik tylko jeśli jest lepszy od dotychczasowego. Zwraca aktualny najlepszy czas. */
    suspend fun submit(level: Int, timeMs: Long): Long {
        val user = Firebase.auth.currentUser ?: error("Niezalogowany")
        val doc = ref(user.uid, level)
        return db.runTransaction { tx ->
            val old = tx.get(doc).getLong("timeMs")
            if (old == null || timeMs < old) {
                tx.set(
                    doc,
                    mapOf(
                        "uid" to user.uid,
                        "displayName" to (user.displayName ?: ""),
                        "level" to level,
                        "timeMs" to timeMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                timeMs
            } else {
                old
            }
        }.await()
    }

    suspend fun best(level: Int): Long? {
        val user = Firebase.auth.currentUser ?: return null
        return ref(user.uid, level).get().await().getLong("timeMs")
    }
}