package roll.ball.ui

import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import roll.ball.data.GoogleAuth
import roll.ball.game.GameController
import java.util.Locale

fun formatTime(ms: Long): String = String.format(Locale.US, "%.2f s", ms / 1000.0)

// ------------------------------------------------------------------ root

@Composable
fun TiltBallApp(vm: MainViewModel = viewModel()) {
    val user by vm.user.collectAsStateWithLifecycle()
    if (user == null) LoginScreen() else LoggedInRoot(vm, user?.displayName ?: user?.email)
}

@Composable
private fun LoggedInRoot(vm: MainViewModel, userName: String?) {
    var inGame by rememberSaveable { mutableStateOf(false) }
    val activity = LocalActivity.current
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.loadBest() }

    if (inGame) {
        GameScreen(vm, onMenu = { inGame = false })
    } else {
        MenuScreen(
            userName = userName,
            bestMs = vm.bestMs,
            onPlay = { inGame = true },
            onExit = { activity?.finish() },
            onSignOut = { vm.signOut(context) }
        )
    }
}

// ------------------------------------------------------------------ login

@Composable
fun LoginScreen() {
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("TiltBall", style = MaterialTheme.typography.displayMedium)
        Spacer(Modifier.height(32.dp))
        Button(
            enabled = !loading,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                activity?.let { a ->
                    error = null
                    loading = true
                    scope.launch {
                        try {
                            GoogleAuth.signIn(a)   // po sukcesie user w VM zmieni się i ekran przełączy sam
                        } catch (_: GetCredentialCancellationException) {
                            // użytkownik zamknął okno wyboru konta
                        } catch (e: Exception) {
                            error = e.message ?: e.toString()
                        } finally {
                            loading = false
                        }
                    }
                }
            }
        ) { Text("Zaloguj się przez Google") }
        if (loading) {
            Spacer(Modifier.height(16.dp))
            CircularProgressIndicator()
        }
        error?.let {
            Spacer(Modifier.height(16.dp))
            Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
    }
}

// ------------------------------------------------------------------ menu

@Composable
fun MenuScreen(
    userName: String?,
    bestMs: Long?,
    onPlay: () -> Unit,
    onExit: () -> Unit,
    onSignOut: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("TiltBall", style = MaterialTheme.typography.displayMedium)
        Spacer(Modifier.height(8.dp))
        Text("Gracz: ${userName ?: "?"}")
        Text("Najlepszy czas (poziom 1): ${bestMs?.let(::formatTime) ?: "—"}")
        Spacer(Modifier.height(32.dp))
        Button(onClick = onPlay, Modifier.fillMaxWidth()) { Text("Graj") }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onExit, Modifier.fillMaxWidth()) { Text("Wyjdź") }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onSignOut, Modifier.fillMaxWidth()) { Text("Wyloguj") }
    }
}

// ------------------------------------------------------------------ game

@Composable
fun GameScreen(vm: MainViewModel, onMenu: () -> Unit) {
    val context = LocalContext.current
    val surfaceView = remember { SurfaceView(context) }
    val controller = remember { GameController(context, surfaceView) }

    DisposableEffect(controller) { onDispose { controller.destroy() } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { controller.onResume() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { controller.onPause() }
    BackHandler { controller.paused = true }

    // wynik po dotarciu do mety -> Supabase
    LaunchedEffect(controller.finished) {
        if (controller.finished) vm.submitTime(controller.elapsedMs)
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { surfaceView }, modifier = Modifier.fillMaxSize())

        // HUD
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp)) {
            Text(formatTime(controller.elapsedMs), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { controller.paused = true }) { Text("Pauza") }
                OutlinedButton(onClick = { controller.restart() }) { Text("Restart") }
                OutlinedButton(onClick = { controller.calibrate() }) { Text("Kalibruj") }
            }
            if (!controller.hasSensor) {
                Text("Brak akcelerometru na tym urządzeniu!", color = MaterialTheme.colorScheme.error)
            }
        }

        if (controller.finished) {
            Overlay {
                Text("Meta!", style = MaterialTheme.typography.headlineLarge)
                Text("Twój czas: ${formatTime(controller.elapsedMs)}")
                Text("Najlepszy: ${vm.bestMs?.let(::formatTime) ?: "—"}")
                vm.syncMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                Spacer(Modifier.height(12.dp))
                Button(onClick = { controller.restart() }, Modifier.fillMaxWidth()) { Text("Jeszcze raz") }
                OutlinedButton(onClick = onMenu, Modifier.fillMaxWidth()) { Text("Menu") }
            }
        } else if (controller.paused) {
            Overlay {
                Text("Pauza", style = MaterialTheme.typography.headlineLarge)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { controller.paused = false }, Modifier.fillMaxWidth()) { Text("Wznów") }
                OutlinedButton(onClick = onMenu, Modifier.fillMaxWidth()) { Text("Menu główne") }
            }
        }
    }
}

@Composable
private fun Overlay(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Card(Modifier.padding(32.dp)) {
            Column(
                Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) { content() }
        }
    }
}
