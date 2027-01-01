package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.worker.OmegaTaskHistoryRecoveryWorker
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.repository.OmegaRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.EmailVerificationGate
import com.example.ui.screens.OmegaWorkstationRoot
import com.example.ui.state.OmegaViewModel
import com.example.ui.theme.OmegaSpyTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WorkManager.getInstance(applicationContext).enqueueUniqueWork(
            OmegaTaskHistoryRecoveryWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<OmegaTaskHistoryRecoveryWorker>().build()
        )
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            OmegaSpyTheme {
                OmegaAppEntry()
            }
        }
    }
}

@Composable
fun OmegaAppEntry() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        var isVerified by remember(uid) { mutableStateOf(user.isEmailVerified) }
        var isRefreshing by remember(uid) { mutableStateOf(false) }
        LaunchedEffect(uid) {
            if (user.isEmailVerified) isVerified = true
        }
        if (!isVerified) {
            EmailVerificationGate(
                email = user.email,
                isRefreshing = isRefreshing,
                onRefresh = {
                    isRefreshing = true
                    user.reload().addOnCompleteListener {
                        isRefreshing = false
                        isVerified = Firebase.auth.currentUser?.isEmailVerified == true
                        currentUser = Firebase.auth.currentUser
                    }
                },
                onSignOut = {
                    Firebase.auth.signOut()
                    currentUser = null
                }
            )
        } else {
        key(uid) {
            val viewModel: OmegaViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val repository = OmegaRepository(app.applicationContext)
                        OmegaViewModel(repository = repository, currentUserId = uid)
                    }
                }
            )
            OmegaWorkstationRoot(viewModel = viewModel)
        }
        }
    }
}
