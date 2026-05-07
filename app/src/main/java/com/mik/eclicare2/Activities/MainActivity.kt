package com.mik.eclicare2.Activities

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mik.eclicare2.R
import com.mik.eclicare2.model.DatabaseSingleton
import com.mik.eclicare2.ui.theme.Eclicare2Theme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        DatabaseSingleton.initialize(this)
        setContent {
            Eclicare2Theme {
                MainScreen()
            }
        }
    }
}

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .verticalScroll(scrollState)
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        // 1. Imagen Superior (Euroregion)
        Spacer(modifier = Modifier.height(16.dp))

        Image(
            painter = painterResource(id = R.drawable.euroregionblanco),
            contentDescription = "Euroregion Logo",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .padding(horizontal = 32.dp)
        )

        // 2. Espacio entre logos
        Spacer(modifier = Modifier.height(16.dp))

        // 3. Imagen Central (Eclicare)
        Image(
            painter = painterResource(id = R.drawable.logoeclicare2),
            contentDescription = "Eclicare Logo",
            modifier = Modifier.size(120.dp), // Reducido un poco
            contentScale = ContentScale.Fit
        )

        Spacer(modifier = Modifier.height(24.dp))

        // 4. Botones principales
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            val buttonModifier = Modifier
                .fillMaxWidth()
                .height(48.dp)

            MainButton("NFC", buttonModifier) {
                context.startActivity(Intent(context, NfcActivity::class.java))
            }
            MainButton(stringResource(R.string.btn_imagen), buttonModifier) {
                context.startActivity(Intent(context, CameraGalleryActivity::class.java))
            }
            MainButton(stringResource(R.string.btn_imagen_preconfig), buttonModifier) {
                context.startActivity(Intent(context, ConfiguredCameraGalleryActivity::class.java))
            }
            MainButton(stringResource(R.string.btn_video), buttonModifier) {
                context.startActivity(Intent(context, ManualVideoActivity::class.java))
            }
            MainButton("ECL Time-lapse", buttonModifier) {
                context.startActivity(Intent(context, ECLTimelapseActivity::class.java))
            }
            MainButton(stringResource(R.string.btn_ultimos_registros), buttonModifier) {
                context.startActivity(Intent(context, RecordsActivity::class.java))
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // 5. Card informativo sobre ECL Time-lapse
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Modo ECL Time-lapse",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    "Para mediciones ECL con exposiciones largas (>1s), use el modo ECL Time-lapse en lugar de video continuo. Este modo captura una secuencia de imágenes con los parámetros de exposición configurados.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )

                Text(
                    "✓ Soporta hasta 10s por frame\n" +
                            "✓ Captura secuencial automática\n" +
                            "✓ Control total de ISO y exposición",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Espacio al final para que el último elemento no quede pegado al borde
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun MainButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Gray,
            contentColor = Color.White
        )
    ) {
        Text(
            text = text,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
    }
}

@Preview(showBackground = true)
@Composable
fun MainScreenPreview() {
    Eclicare2Theme {
        MainScreen()
    }
}