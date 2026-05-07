package com.mik.eclicare2.model

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mik.eclicare2.R
import com.mik.eclicare2.Utils.Constants

@Composable
fun RecordRow(record: Registro) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF1E1E1E)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Imagen del registro
            AsyncImage(
                model = getFullImageUrl(record.image),
                contentDescription = stringResource(R.string.cd_registro_imagen),
                modifier = Modifier
                    .size(80.dp)
                    .background(
                        Color.Gray,
                        RoundedCornerShape(8.dp)
                    ),
                contentScale = ContentScale.Crop
            )

            Log.d("RecordRow", "Image URL: ${getFullImageUrl(record.image)}")

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Registro #ID
                Text(
                    text = stringResource(R.string.registro_id_format, record.id),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium
                )

                // Fecha
                Text(
                    text = record.date,
                    color = Color.Gray,
                    style = MaterialTheme.typography.bodySmall
                )

                // Fila de valores principales
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = stringResource(
                                R.string.porcentaje_format,
                                record.porcentaje
                            ),
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = stringResource(
                                R.string.saturacion_format,
                                record.saturacion
                            ),
                            color = Color.LightGray,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Column {
                        Text(
                            text = stringResource(
                                R.string.contraste_format,
                                record.contraste
                            ),
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = stringResource(
                                R.string.rms_format,
                                record.rms
                            ),
                            color = Color.LightGray,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                // Valores RGB / LAB / XYZ
                Text(
                    text = stringResource(
                        R.string.rgb_lab_xyz_format,
                        record.red,
                        record.llab,
                        record.xyz
                    ),
                    color = Color.Gray,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

// Composición URL imagen
fun getFullImageUrl(imagePath: String): String {
    if (imagePath.startsWith("http")) return imagePath
    return "${Constants.IMAGE_BASE_URL}${imagePath}"
}
