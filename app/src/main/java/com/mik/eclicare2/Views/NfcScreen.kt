package com.mik.eclicare2.Views

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mik.eclicare2.Utils.CustomNavigationBar
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.res.stringResource
import com.mik.eclicare2.R

// Modelo para los datos del diálogo
data class AlertData(val title: String, val message: String)

// Composable que muestra un AlertDialog con contenido desplazable
@Composable
fun NFCInfoDialog(alertData: AlertData, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = { onDismiss() },
        title = {
            Text(
                text = alertData.title,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            // Usamos un Box con altura máxima para que el contenido sea scrollable
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp) // Ajusta este valor según necesites
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp)
            ) {
                Text(
                    text = alertData.message,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}

@Composable
fun NfcScreen(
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
    onTagInfoClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(0.dp)
    ) {
        // Navigation Bar
        CustomNavigationBar(title = stringResource(R.string.nfc_actions_title), canNavigateBack = true, onBackClick = onBackClick)

        Spacer(modifier = Modifier.height(16.dp))

        // Scrollable content
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
                .verticalScroll(rememberScrollState()), // Habilita el scroll
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Grupo de lectura
            Text(stringResource(R.string.read), style = MaterialTheme.typography.titleMedium)
            ElevatedButton(onClick = onReadNdefClick) {
                Text(stringResource(R.string.read_ndef))
            }

            // Grupo de escritura
            Text(stringResource(R.string.write), style = MaterialTheme.typography.titleMedium)
            ElevatedButton(onClick = onWriteNdefClick) {
                Text(stringResource(R.string.write_ndef))
            }

            // NUEVA OPCIÓN: Energía Temporizada
            Text(stringResource(R.string.timed_energy), style = MaterialTheme.typography.titleMedium)
            ElevatedButton(onClick = onTimedEnergyClick) {
                Text(stringResource(R.string.timed_energy_transfer))
            }

            // Grupo de bloqueo
            Text(stringResource(R.string.lock), style = MaterialTheme.typography.titleMedium)
            ElevatedButton(onClick = onLockTagClick) {
                Text(stringResource(R.string.lock_tag))
            }

            // Grupo de transferencia de energía
            Text(stringResource(R.string.energy_transfer), style = MaterialTheme.typography.titleMedium)
            ElevatedButton(onClick = onTransferEnergyClick) {
                Text(stringResource(R.string.energy_transfer))
            }

            // Grupo de configuración y modos
           /* Text("Configuración y Modos", style = MaterialTheme.typography.titleMedium)
            ElevatedButton(onClick = onSendConfigClick) {
                Text("Enviar Config al POC")
            }
            ElevatedButton(onClick = onActivateModeClick) {
                Text("Activar Modo")
            }*/

            // Grupo de información y depuración
            Text(stringResource(R.string.debug), style = MaterialTheme.typography.titleMedium)
            ElevatedButton(onClick = onTagInfoClick) {
                Text(stringResource(R.string.tag_info))
            }
        }
    }
}
