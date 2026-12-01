package com.upupprogress.app.ui.screens.registration

import androidx.lifecycle.SavedStateHandle
import com.upupprogress.app.data.model.*
import com.upupprogress.app.data.repository.*
import com.upupprogress.app.ui.screens.onboarding.*
import com.upupprogress.app.ui.screens.profile.*
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileEditingTest {
    @Before fun setMain() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun resetMain() { Dispatchers.resetMain() }
    private val day = LocalDate.of(2026, 11, 30)
    private val account = AuthenticatedAccount("owner", "example@example.invalid")
    private val initial = OnboardingStatus(
        true, account.id, "Ejemplo", 30, BigDecimal("175"), "male", BigDecimal("70"), day.minusDays(1),
        "high", "maintain_weight", "manual",
        NutritionTargets(2200, BigDecimal("140"), BigDecimal("250"), BigDecimal("70")),
    )
    private inner class Backend : OnboardingGateway, ProfileGateway {
        var status = initial
        val updates = mutableListOf<ProfileGoalUpdate>()
        var pending: CompletableDeferred<Unit>? = null
        var partialFailure = false
        override suspend fun loadStatus() = status
        override suspend fun complete(submission: OnboardingSubmission): OnboardingStatus = error("No alta")
        override suspend fun updateGoals(update: ProfileGoalUpdate): OnboardingStatus {
            updates += update
            pending?.await()
            status = status.copy(
                weightKg = update.weightKg ?: status.weightKg,
                measuredOn = update.measuredOn ?: status.measuredOn,
            )
            if (partialFailure) throw ProfileUpdateException("El peso se guardó, faltan las metas.", status)
            status = status.copy(activityLevel = update.activityLevel, goalType = update.goalType,
                nutritionGoalMode = update.nutritionGoalMode, targets = update.targets)
            return status
        }
    }
    private inner class Auth : RegistrationAuthGateway {
        var current: AuthenticatedAccount? = account
        override fun currentAccount() = current
        override suspend fun signUp(email: String, password: String): RegistrationResult = error("No alta")
    }

    @Test fun cancelDoesNotSaveAndManualActivityEditPreservesNutritionTargets() = runTest {
        val backend = Backend()
        val vm = RegistrationViewModel(SavedStateHandle(), Auth(), backend, backend) { day }
        vm.onAuthenticated(); advanceUntilIdle()
        vm.openProfileEditor(ProfileEditSection.ACTIVITY)
        val draft = vm.uiState.value.profileEditor!!.form.copy(personalGoal = PersonalGoalUi.LOSE_WEIGHT)
        vm.editProfileForm(draft)
        vm.cancelProfileEdit()
        assertEquals(initial, vm.uiState.value.savedStatus)
        assertTrue(backend.updates.isEmpty())
        vm.openProfileEditor(ProfileEditSection.ACTIVITY)
        vm.editProfileForm(draft)
        vm.saveProfileChanges(); advanceUntilIdle()
        assertEquals(initial.targets, backend.updates.single().targets)
        assertNull(backend.updates.single().weightKg)
        assertEquals("lose_weight", vm.uiState.value.savedStatus!!.goalType)
        assertNull(vm.uiState.value.profileEditor)
        assertEquals(1, vm.uiState.value.profileRevision)
    }

    @Test fun automaticPreviewUsesTheNewWeightAndOnlySavesAfterConfirmation() = runTest {
        val backend = Backend()
        val vm = RegistrationViewModel(SavedStateHandle(), Auth(), backend, backend) { day }
        vm.onAuthenticated(); advanceUntilIdle()
        vm.openProfileEditor(ProfileEditSection.NUTRITION)
        vm.editProfileForm(vm.uiState.value.profileEditor!!.form.copy(nutritionGoalMode = NutritionGoalModeUi.AUTOMATIC))
        vm.saveProfileChanges(); advanceUntilIdle()
        val originalTargets = vm.uiState.value.savedStatus!!.targets
        backend.updates.clear()
        vm.openProfileEditor(ProfileEditSection.ACTIVITY)
        vm.setProfileWeightUpdate(true)
        vm.editProfileForm(vm.uiState.value.profileEditor!!.form.copy(weightHundredthsKg = 6500))
        val expected = vm.uiState.value.profileEditor!!.toUpdate(account.id, day)
        assertTrue(backend.updates.isEmpty())
        vm.saveProfileChanges(); advanceUntilIdle()
        assertEquals(expected, backend.updates.single())
        assertEquals(BigDecimal("65.00"), vm.uiState.value.savedStatus!!.weightKg)
        assertEquals(day, vm.uiState.value.savedStatus!!.measuredOn)
        assertNotEquals(originalTargets, vm.uiState.value.savedStatus!!.targets)
    }

    @Test fun invalidManualValuesDoNotReachTheRepositoryAndSwitchingModeKeepsTheDraft() = runTest {
        val backend = Backend()
        val vm = RegistrationViewModel(SavedStateHandle(), Auth(), backend, backend) { day }
        vm.onAuthenticated(); advanceUntilIdle()
        vm.openProfileEditor(ProfileEditSection.NUTRITION)
        val form = vm.uiState.value.profileEditor!!.form
        vm.editProfileForm(form.copy(manualNutritionDraft = form.manualNutritionDraft.copy(calories = "0")))
        vm.saveProfileChanges(); advanceUntilIdle()
        assertTrue(backend.updates.isEmpty())
        assertTrue(OnboardingField.DAILY_CALORIES in vm.uiState.value.profileEditor!!.errors)
        vm.editProfileForm(form.copy(nutritionGoalMode = NutritionGoalModeUi.AUTOMATIC))
        vm.editProfileForm(vm.uiState.value.profileEditor!!.form.copy(nutritionGoalMode = NutritionGoalModeUi.MANUAL))
        assertEquals(form.manualNutritionDraft, vm.uiState.value.profileEditor!!.form.manualNutritionDraft)
    }

    @Test fun disablingWeightUpdateRestoresReferenceWeight() = runTest {
        val backend = Backend()
        val vm = RegistrationViewModel(SavedStateHandle(), Auth(), backend, backend) { day }
        vm.onAuthenticated(); advanceUntilIdle()
        vm.openProfileEditor(ProfileEditSection.ACTIVITY)
        vm.setProfileWeightUpdate(true)
        vm.editProfileForm(vm.uiState.value.profileEditor!!.form.copy(weightHundredthsKg = 6500))
        vm.setProfileWeightUpdate(false)
        assertEquals(7000, vm.uiState.value.profileEditor!!.form.weightHundredthsKg)
    }

    @Test fun partialFailureUpdatesOnlyConfirmedDataAndRetryKeepsTheOriginalDate() = runTest {
        val backend = Backend().apply { partialFailure = true }
        var today = day
        val vm = RegistrationViewModel(SavedStateHandle(), Auth(), backend, backend) { today }
        vm.onAuthenticated(); advanceUntilIdle()
        vm.openProfileEditor(ProfileEditSection.ACTIVITY)
        vm.setProfileWeightUpdate(true)
        vm.editProfileForm(vm.uiState.value.profileEditor!!.form.copy(weightHundredthsKg = 6500,
            personalGoal = PersonalGoalUi.LOSE_WEIGHT))
        vm.saveProfileChanges(); advanceUntilIdle()
        assertEquals(BigDecimal("65.00"), vm.uiState.value.savedStatus!!.weightKg)
        assertEquals("maintain_weight", vm.uiState.value.savedStatus!!.goalType)
        assertNotNull(vm.uiState.value.profileEditor!!.error)
        today = day.plusDays(1)
        backend.partialFailure = false
        vm.saveProfileChanges(); advanceUntilIdle()
        assertEquals(listOf(day, day), backend.updates.map { it.measuredOn })
        assertNull(vm.uiState.value.profileEditor)
    }

    @Test fun repeatedSaveAndAccountChangesCannotPublishStaleResults() = runTest {
        val backend = Backend().apply { pending = CompletableDeferred() }
        val auth = Auth()
        val vm = RegistrationViewModel(SavedStateHandle(), auth, backend, backend) { day }
        vm.onAuthenticated(); advanceUntilIdle()
        vm.openProfileEditor(ProfileEditSection.NUTRITION)
        vm.saveProfileChanges(); runCurrent()
        vm.saveProfileChanges()
        vm.cancelProfileEdit()
        assertTrue(vm.uiState.value.profileEditor!!.isSaving)
        assertEquals(1, backend.updates.size)
        auth.current = null
        vm.onSignedOut()
        backend.pending!!.complete(Unit); advanceUntilIdle()
        assertNull(vm.uiState.value.savedStatus)
        assertNull(vm.uiState.value.profileEditor)
    }
}
