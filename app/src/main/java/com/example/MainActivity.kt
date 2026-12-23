package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AppLockStore
import com.example.data.CashPointRepository
import com.example.data.DeviceIdStore
import com.example.data.OfflineCacheStore
import com.example.data.attemptAutoSignIn
import com.example.ui.AuthenticatedCashPointApp
import com.example.ui.components.AppLockGate
import com.example.ui.screens.GoogleSignInScreen
import com.example.ui.theme.CashPointFTheme
import com.example.ui.viewmodel.CashPointViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

class MainActivity : ComponentActivity() {
    private val pendingActivationKeyState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        extractActivationKey(intent)?.let { pendingActivationKeyState.value = it }
        enableEdgeToEdge()
        setContent {
            CashPointFTheme {
                AppRootContent(
                    pendingActivationKey = pendingActivationKeyState.value,
                    onActivationKeyConsumed = { pendingActivationKeyState.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractActivationKey(intent)?.let { pendingActivationKeyState.value = it }
    }

    private fun extractActivationKey(intent: Intent?): String? {
        val data = intent?.data ?: return null
        if (!data.scheme.equals("cashpointf", ignoreCase = true)) return null
        return data.getQueryParameter("key")?.takeIf { it.isNotBlank() } ?: data.toString()
    }
}

@Composable
private fun AppRootContent(
    pendingActivationKey: String? = null,
    onActivationKeyConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val appLockStore = remember(context) { AppLockStore(context) }
    var isAppLocked by remember { mutableStateOf(appLockStore.isLockEnabled()) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    if (isAppLocked) {
        AppLockGate(
            appLockStore = appLockStore,
            onUnlocked = { isAppLocked = false }
        )
        return
    }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {}
            )
        }
    }

    val user = currentUser
    if (user == null) {
        GoogleSignInScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        val gmail = user.email.orEmpty().ifBlank { "agent@gmail.com" }
        key(uid) {
            val viewModel: CashPointViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        runCatching {
                            val settings = FirebaseFirestoreSettings.Builder()
                                .setLocalCacheSettings(
                                    PersistentCacheSettings.newBuilder()
                                        .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                                        .build()
                                )
                                .build()
                            db.firestoreSettings = settings
                        }
                        val repository = CashPointRepository(db)
                        val deviceStore = DeviceIdStore(app)
                        val offlineCache = OfflineCacheStore(app)
                        CashPointViewModel(
                            repository = repository,
                            offlineCache = offlineCache,
                            appContext = app,
                            currentUserId = uid,
                            currentDeviceId = deviceStore.deviceId,
                            currentDeviceName = deviceStore.deviceName,
                            userGmail = gmail,
                        )
                    }
                }
            )
            AuthenticatedCashPointApp(
                viewModel = viewModel,
                pendingActivationKey = pendingActivationKey,
                onActivationKeyConsumed = onActivationKeyConsumed,
                onSignedOut = { currentUser = null }
            )
        }
    }
}
