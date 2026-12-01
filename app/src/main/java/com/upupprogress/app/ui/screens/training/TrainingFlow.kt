package com.upupprogress.app.ui.screens.training

import com.upupprogress.app.ui.components.AppAlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun TrainingFlow(state: TrainingUiState, viewModel: TrainingViewModel, modifier: Modifier = Modifier) {
    when (state.page) {
        TrainingPage.CREATE -> CreateRoutineScreen(
            draft = state.draft, catalog = state.catalog, isSaving = state.isBusy,
            editingLocked = state.draftLocked, isEditingRoutine = state.editingRoutineId != null, error = state.error,
            onNameChange = viewModel::changeName, onDescriptionChange = viewModel::changeDescription,
            onPutExercise = viewModel::putExercise, onRemoveExercise = viewModel::removeExercise,
            onMoveExercise = viewModel::moveExercise, onSave = viewModel::saveRoutine,
            onCancel = { viewModel.back() }, modifier = modifier,
        )
        TrainingPage.ROUTINE_DETAILS -> RoutineDetailsScreen(
            state = state, onChooseRoutine = viewModel::requestRoutine,
            onRetrySelection = viewModel::retrySelection, modifier = modifier,
        )
        TrainingPage.WORKOUT -> WorkoutScreen(
            state = state, onChangeRoutine = { viewModel.changeRoutine(progressConfirmed = true) },
            onEditSeries = { id, number, weight, reps -> viewModel.editSeries(id, number, weight, reps) },
            onRetrySeries = { id, number -> viewModel.saveSeries(id, number) },
            onDiscardSeriesEdit = viewModel::discardSeriesEdit,
            onMarkExercise = viewModel::markExercise, onDateSelected = viewModel::selectDate,
            onFinishRoutine = viewModel::finishRoutine, onRetryFinish = viewModel::retryFinishRoutine,
            onOpenLibrary = viewModel::openRoutineLibrary,
            onRefresh = viewModel::refresh, onRetryPreviousWeek = viewModel::retryPreviousWeekHistory, modifier = modifier,
        )
        TrainingPage.LIBRARY -> TrainingScreen(
            state = state, onCreateRoutine = viewModel::startCreate,
            onChooseRoutine = viewModel::requestRoutine, onViewRoutine = viewModel::viewRoutine,
            onOpenSession = viewModel::openSession,
            onDateSelected = viewModel::selectDate, onRefresh = viewModel::refresh,
            onRetrySelection = viewModel::retrySelection,
            onToggleManagement = viewModel::toggleRoutineManagement, onEditRoutine = viewModel::startEditRoutine,
            onArchiveRoutine = viewModel::requestArchiveRoutine, onRetryArchive = viewModel::retryArchiveRoutine,
            onCancelRoutine = viewModel::requestCancelRoutine, onRetryCancelRoutine = viewModel::retryCancelRoutine,
            modifier = modifier,
        )
    }
    state.confirmArchiveId?.let { id ->
        val name = state.routines.firstOrNull { it.id == id }?.name.orEmpty()
        AppAlertDialog(
            onDismissRequest = viewModel::cancelArchiveRoutine,
            title = "Eliminar rutina",
            text = { Text("¿Deseas eliminar la rutina $name? Los entrenamientos ya registrados se conservarán.") },
            confirmText = "Eliminar", onConfirm = viewModel::confirmArchiveRoutine,
            confirmEnabled = !state.isBusy, destructive = true,
        )
    }
    if (state.confirmCancelSessionId != null) AppAlertDialog(
        onDismissRequest = viewModel::dismissCancelRoutine,
        title = "Cancelar rutina actual",
        text = { Text("Se eliminará el entrenamiento actual y todas sus series, kilos y repeticiones registrados. La rutina de tu biblioteca se conservará. Esta acción no se puede deshacer. ¿Deseas continuar?") },
        confirmText = "Cancelar rutina", onConfirm = viewModel::confirmCancelRoutine,
        dismissText = "Volver", confirmEnabled = !state.isBusy, destructive = true,
    )
    if (state.confirmDiscard) AppAlertDialog(
        onDismissRequest = viewModel::cancelDiscard,
        title = if (state.editingRoutineId != null) "Salir de Editar rutina" else "Salir de Crear rutina",
        text = { Text(if (state.draftLocked) "El guardado podría haberse completado. Al salir se actualizará la lista para comprobarlo."
            else "¿Deseas descartar el borrador de esta rutina?") },
        confirmText = "Aceptar", onConfirm = viewModel::leaveEditor,
    )
    if (state.confirmRoutineId != null) AppAlertDialog(
        onDismissRequest = viewModel::cancelRoutineChange,
        title = "Cambiar de rutina",
        text = { Text("Ya tienes series, pesos o ejercicios registrados. Si aceptas cambiar de rutina, se eliminará todo lo registrado en este entrenamiento. ¿Deseas continuar?") },
        confirmText = "Aceptar", onConfirm = viewModel::confirmRoutineChange,
        confirmEnabled = !state.isBusy,
    )
}
