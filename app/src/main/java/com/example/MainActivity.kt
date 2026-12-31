package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.configureAppCheck
import com.example.core.signOutUser
import com.example.data.FarmRepository
import com.example.data.FieldWiseAiService
import com.example.data.WeatherRepository
import com.example.ui.screens.AgronomistChatScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CropDoctorScreen
import com.example.ui.screens.FarmHomeScreen
import com.example.ui.screens.VoiceNotesScreen
import com.example.ui.screens.WeatherIrrigationScreen
import com.example.ui.theme.FieldWiseTheme
import com.example.viewmodel.FieldWiseViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private data class NavDestination(
    val index: Int,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val FieldWiseTabs = listOf(
    NavDestination(0, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    NavDestination(1, R.string.nav_doctor, Icons.Rounded.CameraAlt, Icons.Outlined.CameraAlt, "nav_doctor"),
    NavDestination(2, R.string.nav_weather, Icons.Rounded.WaterDrop, Icons.Outlined.WaterDrop, "nav_weather"),
    NavDestination(3, R.string.nav_voice, Icons.Rounded.Mic, Icons.Outlined.Mic, "nav_voice"),
    NavDestination(4, R.string.nav_ask, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_ask"),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure App Check with launch intent before any UI or Firebase calls.
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            FieldWiseTheme {
                FieldWiseRoot()
            }
        }
    }
}

@Composable
private fun FieldWiseRoot() {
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
        key(user.uid) {
            FieldWiseMainShell(
                currentUserId = user.uid,
                displayName = user.displayName.orEmpty(),
                email = user.email.orEmpty()
            )
        }
    }
}

@Composable
private fun FieldWiseMainShell(
    currentUserId: String,
    displayName: String,
    email: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }

    val viewModel: FieldWiseViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                FieldWiseViewModel(
                    farmRepository = FarmRepository(db),
                    weatherRepository = WeatherRepository(),
                    aiService = FieldWiseAiService(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    LaunchedEffect(viewModel) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Back from secondary tabs returns to Home tab cleanly.
    BackHandler(enabled = selectedTab != 0) {
        selectedTab = 0
    }

    val askAndJump: (String) -> Unit = { prompt ->
        selectedTab = 4
        viewModel.sendChatMessage(prompt)
    }

    val handleSignOut: () -> Unit = {
        signOutUser(credentialManager, scope)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        FieldWiseTabs.forEach { tab ->
                            val selected = selectedTab == tab.index
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab.index },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        FieldWiseTabs.forEach { tab ->
                            val selected = selectedTab == tab.index
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = tab.index },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Crossfade(
                    targetState = selectedTab,
                    label = "tab_crossfade",
                    modifier = Modifier.weight(1f)
                ) { tabIndex ->
                    when (tabIndex) {
                        0 -> FarmHomeScreen(
                            viewModel = viewModel,
                            userDisplayName = displayName,
                            userEmail = email,
                            onNavigateToTab = { selectedTab = it },
                            onSignOut = handleSignOut
                        )
                        1 -> CropDoctorScreen(
                            viewModel = viewModel,
                            onAskAboutDiagnosis = askAndJump
                        )
                        2 -> WeatherIrrigationScreen(viewModel = viewModel)
                        3 -> VoiceNotesScreen(
                            viewModel = viewModel,
                            onAskAboutTranscript = askAndJump
                        )
                        4 -> AgronomistChatScreen(viewModel = viewModel)
                    }
                }
            }
        }
    }
}
