package com.mik.eclicare2.Views

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import com.mik.eclicare2.R

@Composable
fun TimedEnergyScreen(
    initialDuration: Int = 10,
    onStart: (Int) -> Unit,
    onCancel: () -> Unit
) {
    var duration by remember { mutableStateOf(initialDuration) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.8f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = stringResource(R.string.seleccionar_duracion),
                fontSize = 20.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { if (duration > 1) duration-- }
                ) {
                    Icon(
                        Icons.Default.Remove,
                        contentDescription = stringResource(R.string.disminuir)
                    )
                }

                Text(text = "$duration", fontSize = 24.sp)

                IconButton(
                    onClick = { duration++ }
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = stringResource(R.string.aumentar)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row {
                Button(onClick = { onStart(duration) }) {
                    Text(stringResource(R.string.comenzar))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(onClick = onCancel) {
                    Text(stringResource(R.string.cancelar))
                }
            }
        }
    }
}
