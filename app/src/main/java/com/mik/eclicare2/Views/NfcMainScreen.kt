package com.mik.eclicare2.Views

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import com.mik.eclicare2.model.AlertData

@Composable
fun NfcMainScreen(
    popupState: MutableState<AlertData?>,
    onBackClick: () -> Unit,
    onReadNdefClick: () -> Unit,
    onReadBinaryClick: () -> Unit,
    onWriteNdefClick: () -> Unit,
    onWriteBinaryClick: () -> Unit,
    onTimedEnergyClick: () -> Unit,
    onLockTagClick: () -> Unit,
    onTransferEnergyClick: () -> Unit,
    onSendConfigClick: () -> Unit,
    onActivateModeClick: () -> Unit,
    onTagInfoClick: () -> Unit
) {
    // 1. Muestra la pantalla con tus botones (o NfcScreen)
    NfcScreen(
        onBackClick = onBackClick,
        onReadNdefClick = onReadNdefClick,
        onReadBinaryClick = onReadBinaryClick,
        onWriteNdefClick = onWriteNdefClick,
        onWriteBinaryClick = onWriteBinaryClick,
        onTimedEnergyClick = onTimedEnergyClick,
        onLockTagClick = onLockTagClick,
        onTransferEnergyClick = onTransferEnergyClick,
        onSendConfigClick = onSendConfigClick,
        onActivateModeClick = onActivateModeClick,
        onTagInfoClick = onTagInfoClick)

    // 2. Si popupState.value no es null, mostramos el popup
    popupState.value?.let { alertData ->
        AlertView(
            title = alertData.title,
            message = alertData.message,
            onDismiss = { popupState.value = null } // al cerrar, limpiamos el estado
        )
    }
}
