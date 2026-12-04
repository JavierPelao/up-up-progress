package com.upupprogress.app

import com.upupprogress.app.ui.screens.home.HomeScreen
import com.upupprogress.app.ui.screens.nutrition.*
import java.time.LocalDate
import com.upupprogress.app.ui.screens.training.TrainingFlow
import com.upupprogress.app.ui.screens.training.TrainingViewModel
import com.upupprogress.app.ui.screens.training.TrainingPage
import com.upupprogress.app.ui.screens.profile.ProfileScreen
import com.upupprogress.app.ui.screens.progress.ProgressScreen
import com.upupprogress.app.ui.screens.progress.ProgressViewModel
import com.upupprogress.app.ui.screens.progress.StrengthProgressViewModel
import com.upupprogress.app.ui.components.AppHeader
import com.upupprogress.app.ui.components.AppBottomBar
import com.upupprogress.app.ui.components.AppDestination
import com.upupprogress.app.ui.screens.login.LoginScreen
import com.upupprogress.app.ui.screens.login.LoginViewModel
import com.upupprogress.app.ui.screens.registration.RegistrationFlow
import com.upupprogress.app.ui.screens.registration.RegistrationViewModel
import com.upupprogress.app.ui.screens.registration.AccountSetupScreen
import com.upupprogress.app.ui.screens.registration.AccountSetupPhase
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch


import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.upupprogress.app.ui.theme.UpUpProgressTheme

class MainActivity : ComponentActivity() {
    private val loginViewModel: LoginViewModel by viewModels()
    private val registrationViewModel: RegistrationViewModel by viewModels()
    private val foodDiaryViewModel: FoodDiaryViewModel by viewModels()
    private val foodSearchViewModel: FoodSearchViewModel by viewModels()
    private val progressViewModel: ProgressViewModel by viewModels()
    private val strengthProgressViewModel: StrengthProgressViewModel by viewModels()
    private val trainingViewModel: TrainingViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            UpUpProgressTheme {
                val loginState by loginViewModel.uiState.collectAsStateWithLifecycle()
                val registrationState by registrationViewModel.uiState.collectAsStateWithLifecycle()
                val foodState by foodDiaryViewModel.uiState.collectAsStateWithLifecycle()
                val foodSearchState by foodSearchViewModel.uiState.collectAsStateWithLifecycle()
                val progressState by progressViewModel.uiState.collectAsStateWithLifecycle()
                val strengthState by strengthProgressViewModel.uiState.collectAsStateWithLifecycle()
                val trainingState by trainingViewModel.uiState.collectAsStateWithLifecycle()
                val canEnterHome = loginState.isAuthenticated &&
                    registrationState.setupPhase == AccountSetupPhase.COMPLETE && !registrationState.showSavedConfirmation
                var showRegistration by rememberSaveable { mutableStateOf(false) }
                var showProfile by rememberSaveable { mutableStateOf(false) }
                var selectedDestination by rememberSaveable {
                    mutableStateOf(AppDestination.HOME)
                }
                val tabStateHolder = rememberSaveableStateHolder()
                val snackbarHostState = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()

                fun showPendingFeature(message: String) {
                    scope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(message)
                    }
                }

                fun showNutritionToday() {
                    foodDiaryViewModel.selectDate(LocalDate.now())
                    selectedDestination = AppDestination.NUTRITION
                }

                fun registerFoodToday() {
                    showNutritionToday()
                    foodDiaryViewModel.openAddFood()
                }

                fun returnToPreviousScreen() {
                    if (showProfile) showProfile = false
                    else if (selectedDestination == AppDestination.NUTRITION && foodState.showAddFood) foodDiaryViewModel.closeAddFood()
                    else if (selectedDestination == AppDestination.TRAINING && trainingViewModel.back()) return
                    else selectedDestination = AppDestination.HOME
                }

                LaunchedEffect(loginState.isAuthenticated, loginState.isRestoringSession) {
                    if (loginState.isRestoringSession) return@LaunchedEffect
                    if (loginState.isAuthenticated) {
                        registrationViewModel.onAuthenticated()
                        showRegistration = false
                    } else {
                        registrationViewModel.onSignedOut()
                        selectedDestination = AppDestination.HOME
                        showProfile = false
                        AppDestination.entries.forEach { tabStateHolder.removeState(it.name) }
                        tabStateHolder.removeState("PROFILE")
                        tabStateHolder.removeState("ADD_FOOD")
                        snackbarHostState.currentSnackbarData?.dismiss()
                    }
                }

                LaunchedEffect(canEnterHome, registrationState.savedStatus?.userId, loginState.isRestoringSession) {
                    if (canEnterHome) {
                        val userId = requireNotNull(registrationState.savedStatus?.userId)
                        foodDiaryViewModel.activate(userId)
                        foodSearchViewModel.activate(userId)
                        progressViewModel.activate(userId)
                        strengthProgressViewModel.activate(userId)
                        trainingViewModel.activate(userId)
                    } else if (!loginState.isAuthenticated && !loginState.isRestoringSession) {
                        foodDiaryViewModel.clear()
                        foodSearchViewModel.clear()
                        progressViewModel.clear()
                        strengthProgressViewModel.clear()
                        trainingViewModel.clear()
                    }
                }
                LaunchedEffect(foodState.showAddFood, foodState.pendingDate, showProfile, selectedDestination) {
                    if (!foodState.showAddFood || foodState.pendingDate != null || showProfile ||
                        selectedDestination != AppDestination.NUTRITION) foodSearchViewModel.cancelExternalSearch()
                }
                LaunchedEffect(canEnterHome, registrationState.profileRevision) {
                    if (canEnterHome && registrationState.profileRevision > 0) foodDiaryViewModel.refresh()
                }
                LaunchedEffect(canEnterHome, selectedDestination, showProfile, registrationState.savedStatus?.userId) {
                    if (canEnterHome && selectedDestination == AppDestination.PROGRESS && !showProfile) {
                        strengthProgressViewModel.activate(requireNotNull(registrationState.savedStatus?.userId))
                        strengthProgressViewModel.refresh()
                    }
                }
                LaunchedEffect(canEnterHome, selectedDestination, showProfile) {
                    if (canEnterHome && !showProfile) {
                        when (selectedDestination) {
                            AppDestination.TRAINING -> {
                                trainingViewModel.returnToToday()
                                trainingViewModel.enterRoutines()
                            }
                            AppDestination.NUTRITION -> foodDiaryViewModel.returnToToday()
                            else -> Unit
                        }
                    }
                }
                if (canEnterHome) ObserveFoodDate(onStarted = trainingViewModel::enterRoutines) {
                    foodDiaryViewModel.returnToToday()
                    trainingViewModel.returnToToday()
                    foodDiaryViewModel.onClockChanged()
                    trainingViewModel.onClockChanged()
                    if (selectedDestination == AppDestination.PROGRESS && !showProfile) strengthProgressViewModel.onClockChanged()
                }

                LaunchedEffect(loginState.isAuthenticated, loginState.errorMessage) {
                    val message = loginState.errorMessage
                    if (loginState.isAuthenticated && message != null) {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(message)
                    }
                }

                BackHandler(enabled = !loginState.isAuthenticated && showRegistration && !registrationState.isLoading) {
                    registrationViewModel.reset()
                    showRegistration = false
                }

                BackHandler(
                    enabled = canEnterHome && (showProfile || selectedDestination != AppDestination.HOME)
                ) {
                    returnToPreviousScreen()
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        if (canEnterHome) {
                            val isRoutineDetailOrForm = !showProfile &&
                                selectedDestination == AppDestination.TRAINING &&
                                (trainingState.page == TrainingPage.ROUTINE_DETAILS ||
                                    trainingState.page == TrainingPage.CREATE)
                            val showMenu = !isRoutineDetailOrForm &&
                                (showProfile || selectedDestination != AppDestination.NUTRITION || !foodState.showAddFood)
                            AppHeader(
                                title = when {
                                    showProfile -> "Perfil"
                                    selectedDestination == AppDestination.NUTRITION && foodState.showAddFood -> "Agregar alimento"
                                    selectedDestination == AppDestination.TRAINING && trainingState.page == TrainingPage.CREATE ->
                                        if (trainingState.editingRoutineId != null) "Editar Rutina" else "Crear rutina"
                                    selectedDestination == AppDestination.TRAINING && trainingState.page == TrainingPage.ROUTINE_DETAILS -> "Detalle de rutina"
                                    selectedDestination == AppDestination.TRAINING && trainingState.isManagingRoutines -> "Edita tus rutinas"
                                    selectedDestination == AppDestination.HOME -> "Up Up Progress"
                                    else -> selectedDestination.label
                                },
                                onBack = if (showProfile || selectedDestination != AppDestination.HOME) {
                                    ::returnToPreviousScreen
                                } else null,
                                onProfile = if (showMenu) ({
                                    if (selectedDestination == AppDestination.TRAINING) trainingViewModel.leaveRoutinesSection()
                                    showProfile = true
                                }) else null,
                                onSignOut = if (showMenu) loginViewModel::signOut else null,
                                isSigningOut = loginState.isLoading,
                                showBrandBanner = selectedDestination == AppDestination.HOME && !showProfile,
                                showBottomBorder = !isRoutineDetailOrForm &&
                                    (showProfile || selectedDestination != AppDestination.HOME),
                            )
                        }
                    },
                    bottomBar = {
                        if (canEnterHome && !showProfile &&
                            !(selectedDestination == AppDestination.NUTRITION && foodState.showAddFood) &&
                            !(selectedDestination == AppDestination.TRAINING && trainingState.page == TrainingPage.CREATE)) {
                            AppBottomBar(
                                selectedDestination = selectedDestination,
                                onDestinationSelected = { destination ->
                                    if (selectedDestination == AppDestination.TRAINING && destination != selectedDestination) {
                                        trainingViewModel.leaveRoutinesSection()
                                    }
                                    if (destination == AppDestination.TRAINING && selectedDestination != destination) {
                                        trainingViewModel.enterRoutines()
                                    }
                                    selectedDestination = destination
                                }
                            )
                        }
                    }
                ) { innerPadding ->
                    val screenModifier = Modifier
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)

                    if (loginState.isRestoringSession) {
                        Column(
                            screenModifier.fillMaxSize().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                        ) {
                            CircularProgressIndicator()
                            loginState.errorMessage?.let { Text(it) }
                        }
                    } else if (loginState.isAuthenticated && !canEnterHome) {
                        AccountSetupScreen(
                            state = registrationState, email = registrationViewModel.authenticatedEmail,
                            onComplete = registrationViewModel::completeProfile,
                            onRetry = registrationViewModel::onAuthenticated,
                            onContinue = registrationViewModel::acknowledgeSaved,
                            onSignOut = loginViewModel::signOut,
                            onExit = { finish() }, modifier = screenModifier,
                        )
                    } else if (canEnterHome) {
                        val status = requireNotNull(registrationState.savedStatus)
                        tabStateHolder.SaveableStateProvider(when {
                            showProfile -> "PROFILE"
                            selectedDestination == AppDestination.NUTRITION && foodState.showAddFood -> "ADD_FOOD"
                            else -> selectedDestination.name
                        }) {
                            if (showProfile) {
                                ProfileScreen(
                                    status = status, email = registrationViewModel.authenticatedEmail,
                                    onSignOut = loginViewModel::signOut,
                                    isSigningOut = loginState.isLoading || registrationState.profileEditor?.isSaving == true,
                                    modifier = screenModifier,
                                    editorState = registrationState.profileEditor,
                                    onEdit = registrationViewModel::openProfileEditor,
                                    onEditorChange = registrationViewModel::editProfileForm,
                                    onUpdateWeight = registrationViewModel::setProfileWeightUpdate,
                                    onSave = registrationViewModel::saveProfileChanges,
                                    onCancelEdit = registrationViewModel::cancelProfileEdit,
                                )
                            } else {
                                when (selectedDestination) {
                                    AppDestination.HOME ->
                                        HomeScreen(
                                            targets = requireNotNull(status.targets),
                                            displayName = status.displayName,
                                            diary = foodState.today,
                                            isNutritionLoading = foodState.isLoading,
                                            nutritionError = foodState.error,
                                            onRetryNutrition = foodDiaryViewModel::refresh,
                                            onScanFood = { foodDiaryViewModel.startScan(forToday = true) },
                                            onSearchFood = ::registerFoodToday,
                                            onCreateRoutine = {
                                                selectedDestination = AppDestination.TRAINING
                                                trainingViewModel.startCreate()
                                            },
                                            hasRoutines = trainingState.routines.isNotEmpty(),
                                            todaySession = trainingState.todaySessions.firstOrNull(),
                                            today = trainingState.today,
                                            isTrainingLoading = trainingState.isLoading,
                                            trainingError = trainingState.error,
                                            onOpenTraining = {
                                                selectedDestination = AppDestination.TRAINING
                                                trainingViewModel.openToday()
                                            },
                                            onViewNutrition = ::showNutritionToday,
                                            modifier = screenModifier,
                                        )
                                    AppDestination.TRAINING ->
                                        TrainingFlow(
                                            state = trainingState,
                                            viewModel = trainingViewModel,
                                            modifier = screenModifier,
                                        )
                                    AppDestination.NUTRITION ->
                                        if (foodState.showAddFood) {
                                            AddFoodScreen(
                                                diaryState = foodState, searchState = foodSearchState,
                                                onScan = { foodDiaryViewModel.startScan() },
                                                onManual = foodDiaryViewModel::startManual,
                                                onQueryChange = foodSearchViewModel::changeQuery,
                                                onSearch = foodSearchViewModel::searchExternal,
                                                onSelect = foodDiaryViewModel::selectSearchProduct,
                                                onRetryLocal = foodSearchViewModel::retryLocal,
                                                onMoreLocal = foodSearchViewModel::loadMoreLocal,
                                                onMoreExternal = foodSearchViewModel::loadMoreExternal,
                                                onRefresh = foodDiaryViewModel::refresh,
                                                modifier = screenModifier,
                                            )
                                        } else {
                                            NutritionScreen(
                                                state = foodState,
                                                onDateSelected = foodDiaryViewModel::selectDate,
                                                onRegisterFood = foodDiaryViewModel::openAddFood,
                                                onEditFood = foodDiaryViewModel::editFood,
                                                onScan = { foodDiaryViewModel.startScan() },
                                                onRefresh = foodDiaryViewModel::refresh,
                                                modifier = screenModifier,
                                            )
                                        }
                                    AppDestination.PROGRESS ->
                                        ProgressScreen(
                                            state = progressState,
                                            onAnalyze = progressViewModel::analyze,
                                            onDismissResult = progressViewModel::dismissResult,
                                            strengthState = strengthState,
                                            onStrengthExerciseSelected = strengthProgressViewModel::selectExercise,
                                            onStrengthPeriodSelected = strengthProgressViewModel::selectPeriod,
                    onStrengthRangeSelected = strengthProgressViewModel::selectRange,
                                            onStrengthPointSelected = strengthProgressViewModel::selectPoint,
                                            onStrengthPointDismiss = strengthProgressViewModel::dismissPoint,
                                            onStrengthRefresh = strengthProgressViewModel::refresh,
                                            onWeightSelected = strengthProgressViewModel::selectWeight,
                                            onRepetitionsPointSelected = strengthProgressViewModel::selectRepetitionsPoint,
                                            onRepetitionsPointDismiss = strengthProgressViewModel::dismissRepetitionsPoint,
                                            modifier = screenModifier,
                                        )
                                }
                            }
                        }
                    } else if (showRegistration) {
                        RegistrationFlow(
                            modifier = screenModifier,
                            onSignUp = registrationViewModel::signUp,
                            onBackToLogin = {
                                registrationViewModel.reset()
                                showRegistration = false
                            },
                            isLoading = registrationState.isLoading,
                            errorMessage = registrationState.errorMessage,
                            result = registrationState.result,
                            loadingMessage = registrationState.loadingMessage
                        )
                    } else {
                        LoginScreen(
                            modifier = screenModifier,
                            onSignIn = loginViewModel::signIn,
                            isLoading = loginState.isLoading,
                            errorMessage = loginState.errorMessage,
                            onForgotPassword = {
                                showPendingFeature(
                                    "La recuperación de contraseña estará disponible próximamente."
                                )
                            },
                            onCreateAccount = {
                                registrationViewModel.reset()
                                showRegistration = true
                            },
                        )
                    }
                }
                if (canEnterHome) {
                    if (foodState.scannerVisible) {
                        BarcodeScannerDialog(foodDiaryViewModel::barcodeScanned, foodDiaryViewModel::cancelProduct)
                    } else if (foodState.pendingDate != null) {
                        FoodProductDialog(
                            state = foodState, onQuantityChange = foodDiaryViewModel::changeQuantity,
                            onMealChange = foodDiaryViewModel::changeMeal, onAdd = foodDiaryViewModel::saveFood,
                            onCancel = foodDiaryViewModel::cancelProduct,
                            onManualDraftChange = foodDiaryViewModel::changeManualDraft,
                            onDelete = foodDiaryViewModel::deleteFood,
                            onRetryLookup = foodDiaryViewModel::retryLookup,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(
        text = "Hello $name!",
        modifier = modifier,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.primary
    )
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    UpUpProgressTheme {
        Greeting("Up Up Progress")
    }
}