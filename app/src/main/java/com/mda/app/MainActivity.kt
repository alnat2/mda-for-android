package com.mda.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mda.app.data.preferences.AppPreferences
import com.mda.app.data.repository.AuthRepository
import com.mda.app.data.repository.AuthState
import com.mda.app.playback.PlaybackController
import com.mda.app.ui.components.MdaBottomNavBar
import com.mda.app.ui.components.MdaPrimaryButton
import com.mda.app.ui.components.MiniPlayerBar
import com.mda.app.ui.components.NavTab
import com.mda.app.ui.components.NotificationBanner
import com.mda.app.ui.screens.addpodcast.AddPodcastScreen
import com.mda.app.ui.screens.addpodcast.AddPodcastViewModel
import com.mda.app.ui.screens.audiobooks.AudiobooksScreen
import com.mda.app.ui.screens.audiobooks.AudiobooksViewModel
import com.mda.app.ui.screens.auth.AuthScreen
import com.mda.app.ui.screens.auth.SplashLoadingScreen
import com.mda.app.ui.screens.home.HomeScreen
import com.mda.app.ui.screens.home.HomeViewModel
import com.mda.app.ui.screens.settings.SettingsScreen
import com.mda.app.ui.screens.settings.SettingsViewModel
import com.mda.app.ui.screens.subscriptions.SubscriptionsScreen
import com.mda.app.ui.screens.subscriptions.SubscriptionsViewModel
import com.mda.app.ui.theme.MdaTheme
import com.mda.app.ui.theme.ThemeMode
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var authRepository: AuthRepository

    @Inject
    lateinit var preferences: AppPreferences

    @Inject
    lateinit var playbackController: PlaybackController

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()

        setContent {
            val themeMode by preferences.themeMode.collectAsState(initial = ThemeMode.System)
            MdaTheme(themeMode = themeMode) {
                MdaAppRoot(
                    authRepository = authRepository,
                    preferences = preferences,
                    playbackController = playbackController,
                )
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

private object Routes {
    const val Player = "player"
    const val Subscriptions = "subscriptions"
    const val Audiobooks = "audiobooks"
    const val Settings = "settings"
    const val AddPodcast = "add_podcast"
}

@Composable
private fun MdaAppRoot(
    authRepository: AuthRepository,
    preferences: AppPreferences,
    playbackController: PlaybackController,
) {
    val authState by authRepository.authState.collectAsState()
    val scope = rememberCoroutineScope()
    var authSubmitting by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        authRepository.checkSession()
    }

    when (val state = authState) {
        AuthState.Loading -> SplashLoadingScreen()

        is AuthState.Error -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, androidx.compose.ui.Alignment.CenterVertically),
            ) {
                NotificationBanner(
                    message = "Cannot reach ${BuildConfig.MDA_BASE_URL}\n${state.message}",
                    isError = true,
                )
                MdaPrimaryButton(
                    text = "Retry connection",
                    onClick = { scope.launch { authRepository.checkSession() } },
                )
            }
        }

        AuthState.SetupRequired, AuthState.Unauthenticated -> {
            LaunchedEffect(state) {
                playbackController.stopAndReset()
            }
            val isSetup = state is AuthState.SetupRequired
            AuthScreen(
                isSetupMode = isSetup,
                isSubmitting = authSubmitting,
                error = authError,
                onDismissError = { authError = null },
                onSubmit = { username, password ->
                    scope.launch {
                        authSubmitting = true
                        authError = null
                        val result = if (isSetup) {
                            authRepository.register(username, password)
                        } else {
                            authRepository.login(username, password)
                        }
                        result.onFailure { err ->
                            authError = err.message ?: "Authentication failed"
                        }
                        authSubmitting = false
                    }
                },
            )
        }

        is AuthState.Authenticated -> {
            LaunchedEffect(state.user.id) {
                playbackController.loadInitialData()
            }
            AuthenticatedShell(
                preferences = preferences,
                playbackController = playbackController,
            )
        }
    }
}

@Composable
private fun AuthenticatedShell(
    preferences: AppPreferences,
    playbackController: PlaybackController,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val playbackState by playbackController.uiState.collectAsState()
    val useMiniPlayer by preferences.useMiniPlayer.collectAsState(initial = true)

    val tabs = remember {
        listOf(
            NavTab(Routes.Player, "Player", R.drawable.ic_huge_play),
            NavTab(Routes.Subscriptions, "Podcasts", R.drawable.ic_huge_podcast),
            NavTab(Routes.Audiobooks, "Abooks", R.drawable.ic_huge_audio_book_01),
            NavTab(Routes.Settings, "Settings", R.drawable.ic_huge_setting_01),
            NavTab(Routes.AddPodcast, "Add", R.drawable.ic_huge_dashboard_square_add),
        )
    }

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.startDestinationId) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column {
                if (useMiniPlayer && currentRoute != Routes.Player && playbackState.activeItem != null) {
                    MiniPlayerBar(
                        playbackState = playbackState,
                        onTogglePlayPause = playbackController::togglePlayPause,
                        onSeekBy = playbackController::seekBy,
                        onOpenPlayer = { navigateTo(Routes.Player) },
                    )
                }
                MdaBottomNavBar(
                    tabs = tabs,
                    currentRoute = currentRoute,
                    onNavigate = navigateTo,
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            NavHost(
                navController = navController,
                startDestination = Routes.Player,
            ) {
                composable(Routes.Player) {
                    val vm: HomeViewModel = hiltViewModel()
                    HomeScreen(
                        viewModel = vm,
                        onNavigateToSubscriptions = { navigateTo(Routes.Subscriptions) },
                        onNavigateToAddPodcast = { navigateTo(Routes.AddPodcast) },
                    )
                }
                composable(Routes.Subscriptions) {
                    val vm: SubscriptionsViewModel = hiltViewModel()
                    SubscriptionsScreen(
                        viewModel = vm,
                        onNavigateToAddPodcast = { navigateTo(Routes.AddPodcast) },
                    )
                }
                composable(Routes.Audiobooks) {
                    val vm: AudiobooksViewModel = hiltViewModel()
                    AudiobooksScreen(viewModel = vm)
                }
                composable(Routes.Settings) {
                    val vm: SettingsViewModel = hiltViewModel()
                    SettingsScreen(viewModel = vm)
                }
                composable(Routes.AddPodcast) {
                    val vm: AddPodcastViewModel = hiltViewModel()
                    AddPodcastScreen(
                        viewModel = vm,
                        onDone = { navigateTo(Routes.Subscriptions) },
                    )
                }
            }
        }
    }
}
