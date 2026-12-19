package de.arbeitszeiten

import android.app.*
import android.content.*
import android.nfc.*
import android.os.*
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.*
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.*
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.*

@HiltViewModel
class Model @Inject constructor(val repo: Repository, val clock: Clock) : ViewModel() {
    var loaded by mutableStateOf(false)
    var error by mutableStateOf("")
    var undo by mutableStateOf<Pair<Book, Book>?>(null)

    init {
        run {
            repo.load()
            loaded = true
        }
    }

    fun run(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: Exception) {
                error = e.message ?: "Vorgang fehlgeschlagen"
            }
        }
    }

    fun stamp(b: Book, tap: Clock, via: String, home: Boolean) = run {
        val next = b.stamp(tap, via, home)
        if (next != b) {
            repo.save(b, next)
            val token = b to next
            undo = token
            delay(5000)
            if (undo === token) undo = null
        } else error = "Bereits gestempelt"
    }
}

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    var request by mutableStateOf<Pair<String, Clock>?>(null)
    var locked by mutableStateOf(true)

    private fun receive(i: Intent) {
        if (i.action in listOf(ENTER, EXIT, EDIT))
            request = i.action!! to Clock.fixed(Instant.now(), ZoneId.systemDefault())
        i.action = null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    override fun onStop() {
        locked = true
        super.onStop()
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        receive(intent)
        setContent {
            val dark = isSystemInDarkTheme()
            val colors =
                if (Build.VERSION.SDK_INT >= 31) {
                    if (dark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
                } else if (dark) darkColorScheme(primary = Color(0xFF80D6DC))
                else lightColorScheme(primary = Color(0xFF006970))
            MaterialTheme(colorScheme = colors) { Surface { Root(this) } }
        }
    }
}

@Composable
fun Reader(activity: MainActivity, onTag: (ByteArray) -> Unit) {
    val callback by rememberUpdatedState(onTag)
    DisposableEffect(activity) {
        val adapter = NfcAdapter.getDefaultAdapter(activity)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && adapter?.isEnabled == true)
                adapter.enableReaderMode(
                    activity,
                    { tag -> activity.runOnUiThread { callback(tag.id) } },
                    NfcAdapter.FLAG_READER_NFC_A or
                        NfcAdapter.FLAG_READER_NFC_B or
                        NfcAdapter.FLAG_READER_NFC_F or
                        NfcAdapter.FLAG_READER_NFC_V or
                        NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
                    null,
                )
            if (event == Lifecycle.Event.ON_PAUSE) adapter?.disableReaderMode(activity)
        }
        activity.lifecycle.addObserver(observer)
        onDispose {
            activity.lifecycle.removeObserver(observer)
            adapter?.disableReaderMode(activity)
        }
    }
}

@Composable
fun Authenticate(activity: MainActivity, book: Book?, done: (String?) -> Unit) {
    val finish by rememberUpdatedState(done)
    var message by remember { mutableStateOf("") }
    val title = if (book == null) "App entsperren" else "Finger auflegen oder Ausweis anhalten"
    val used = remember { java.util.concurrent.atomic.AtomicBoolean() }
    fun complete(method: String?) {
        if (used.compareAndSet(false, true)) finish(method)
    }
    if (book != null) {
        Reader(activity) { tag ->
            if (book.options.badges.any { it.matches(tag) }) complete("Ausweis")
            else message = "Unbekannter Ausweis"
        }
        LaunchedEffect(Unit) {
            delay(30000)
            complete(null)
        }
    }
    val prompt = remember {
        BiometricPrompt(
            activity,
            androidx.core.content.ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    complete(
                        if (
                            result.authenticationType ==
                                BiometricPrompt.AUTHENTICATION_RESULT_TYPE_DEVICE_CREDENTIAL
                        )
                            "PIN"
                        else "Fingerabdruck"
                    )
                }

                override fun onAuthenticationError(code: Int, text: CharSequence) {
                    if (
                        code == BiometricPrompt.ERROR_USER_CANCELED ||
                            code == BiometricPrompt.ERROR_NEGATIVE_BUTTON
                    )
                        complete(null)
                    else message = text.toString()
                }
            },
        )
    }
    fun ask() {
        val methods =
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (
            BiometricManager.from(activity).canAuthenticate(methods) ==
                BiometricManager.BIOMETRIC_SUCCESS
        )
            prompt.authenticate(
                BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title)
                    .setAllowedAuthenticators(methods)
                    .build()
            )
        else message = "Keine Biometrie oder Geräte-PIN eingerichtet"
    }
    DisposableEffect(Unit) {
        ask()
        onDispose {
            used.set(true)
            prompt.cancelAuthentication()
        }
    }
    Page(title) {
        if (message.isNotBlank()) Text(message)
        if (book != null && NfcAdapter.getDefaultAdapter(activity)?.isEnabled != true)
            Text("NFC nicht verfügbar")
        Button(onClick = { ask() }) { Text("Biometrie oder Geräte-PIN") }
        TextButton(
            onClick = {
                activity.startActivity(Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS))
            }
        ) {
            Text("Systemeinstellungen")
        }
        OutlinedButton(onClick = { complete(null) }) { Text("Abbrechen") }
    }
}

class ScanActivity : Activity() {
    @Suppress("DEPRECATION")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val app = application as App
        val uid = intent.getParcelableExtra<Tag>(NfcAdapter.EXTRA_TAG)?.id
        if (uid == null || getSystemService(KeyguardManager::class.java)!!.isDeviceLocked) {
            finish()
            return
        }
        val clock = Clock.fixed(Instant.now(), ZoneId.systemDefault())
        app.scope.launch {
            try {
                val b = app.repo.load() ?: return@launch
                if (!b.options.quick || b.options.badges.none { it.matches(uid) }) return@launch
                val next =
                    try {
                        b.stamp(clock, "Ausweis")
                    } catch (e: IllegalStateException) {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(app, e.message, Toast.LENGTH_LONG).show()
                            startActivity(app.openApp(EDIT))
                        }
                        return@launch
                    }
                if (next == b) return@launch
                app.repo.save(b, next)
                withContext(Dispatchers.Main) {
                    getSystemService(Vibrator::class.java)
                        ?.vibrate(VibrationEffect.createOneShot(100, 100))
                    Toast.makeText(
                            app,
                            if (next.active != null) "Eingestempelt" else "Ausgestempelt",
                            Toast.LENGTH_SHORT,
                        )
                        .show()
                }
                app.refresh(next, Clock.systemDefaultZone())
            } finally {
                withContext(Dispatchers.Main) { finish() }
            }
        }
    }
}
