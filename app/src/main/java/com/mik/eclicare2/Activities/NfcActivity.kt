package com.mik.eclicare2.Activities

import android.app.PendingIntent
import android.content.Intent
import android.content.IntentFilter
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import com.mik.eclicare2.Views.NfcMainScreen
import com.mik.eclicare2.Views.TimedEnergyScreen
import com.mik.eclicare2.ui.theme.Eclicare2Theme
import com.mik.eclicare2.model.AlertData
import com.mik.eclicare2.Utils.NFCUtils
import com.mik.eclicare2.Utils.NfcAction
import com.mik.eclicare2.model.ScrollableAlertDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.mik.eclicare2.R

class NfcActivity : ComponentActivity() {

    private var nfcAdapter: NfcAdapter? = null
    private var currentAction: NfcAction? = null

    private val popupState = mutableStateOf<AlertData?>(null)
    private val showTimedEnergyDialogState = mutableStateOf(false)
    private var timedDurationSeconds: Int = 10

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // NFC no soportado
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        if (nfcAdapter == null) {
            setContent {
                Eclicare2Theme {
                    ScrollableAlertDialog(
                        alertData = AlertData(
                            title = getString(R.string.error),
                            message = getString(R.string.nfc_no_soportado)
                        ),
                        onDismiss = { finish() }
                    )
                }
            }
            return
        }

        // NFC desactivado
        if (!nfcAdapter!!.isEnabled) {
            setContent {
                Eclicare2Theme {
                    ScrollableAlertDialog(
                        alertData = AlertData(
                            title = getString(R.string.error),
                            message = getString(R.string.activa_nfc)
                        ),
                        onDismiss = { finish() }
                    )
                }
            }
            return
        }

        // UI principal
        setContent {
            Eclicare2Theme {
                Box(modifier = androidx.compose.ui.Modifier.fillMaxSize()) {
                    NfcMainScreen(
                        popupState = popupState,
                        onBackClick = { finish() },
                        onReadNdefClick = { setCurrentAction(NfcAction.READ_NDEF) },
                        onReadBinaryClick = { setCurrentAction(NfcAction.READ_BINARY) },
                        onWriteNdefClick = { setCurrentAction(NfcAction.WRITE_NDEF) },
                        onWriteBinaryClick = { setCurrentAction(NfcAction.WRITE_BINARY) },
                        onTimedEnergyClick = { showTimedEnergyDialogState.value = true },
                        onLockTagClick = { setCurrentAction(NfcAction.LOCK_TAG) },
                        onTransferEnergyClick = { setCurrentAction(NfcAction.TRANSFER_ENERGY) },
                        onSendConfigClick = { setCurrentAction(NfcAction.SEND_CONFIG) },
                        onActivateModeClick = { setCurrentAction(NfcAction.ACTIVATE_MODE) },
                        onTagInfoClick = { setCurrentAction(NfcAction.TAG_INFO) }
                    )

                    // Energía temporizada
                    if (showTimedEnergyDialogState.value) {
                        TimedEnergyScreen(
                            initialDuration = 10,
                            onStart = { duration ->
                                timedDurationSeconds = duration
                                setCurrentAction(NfcAction.TIMED_ENERGY)
                                showTimedEnergyDialogState.value = false
                                popupState.value = AlertData(
                                    title = getString(R.string.accion_seleccionada),
                                    message = getString(R.string.timed_energy_prompt, duration)
                                )
                            },
                            onCancel = { showTimedEnergyDialogState.value = false }
                        )
                    }

                    popupState.value?.let { alertData ->
                        ScrollableAlertDialog(
                            alertData = alertData,
                            onDismiss = { popupState.value = null }
                        )
                    }
                }
            }
        }
    }

    private fun setCurrentAction(action: NfcAction) {
        currentAction = action
        if (action != NfcAction.TIMED_ENERGY) {
            popupState.value = AlertData(
                title = getString(R.string.accion_seleccionada),
                message = getString(R.string.acercar_etiqueta_para_accion, action.name.lowercase())
            )
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Foreground Dispatch
    // ---------------------------------------------------------------------------------------------
    override fun onResume() {
        super.onResume()
        enableForegroundDispatch()
    }

    override fun onPause() {
        super.onPause()
        disableForegroundDispatch()
    }

    private fun enableForegroundDispatch() {
        val pendingIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_MUTABLE
        )
        val intentFilters = arrayOf(
            IntentFilter(NfcAdapter.ACTION_NDEF_DISCOVERED).apply { addDataType("*/*") },
            IntentFilter(NfcAdapter.ACTION_TAG_DISCOVERED),
            IntentFilter(NfcAdapter.ACTION_TECH_DISCOVERED)
        )
        nfcAdapter?.enableForegroundDispatch(this, pendingIntent, intentFilters, null)
    }

    private fun disableForegroundDispatch() {
        nfcAdapter?.disableForegroundDispatch(this)
    }

    // ---------------------------------------------------------------------------------------------
    // Captura de etiquetas NFC
    // ---------------------------------------------------------------------------------------------
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val tag = intent.getParcelableExtra<Tag>(NfcAdapter.EXTRA_TAG) ?: return

        when (currentAction) {
            NfcAction.READ_NDEF -> readNdef(tag)
            NfcAction.READ_BINARY -> readBinary(tag)
            NfcAction.WRITE_NDEF -> writeNdef(tag, getString(R.string.texto_prueba_ndef))
            NfcAction.WRITE_BINARY -> writeBinary(tag, byteArrayOf(0x01, 0x02, 0x03))
            NfcAction.TIMED_ENERGY -> performTimedEnergyTransfer(tag, timedDurationSeconds)
            NfcAction.LOCK_TAG -> lockTag(tag)
            NfcAction.TRANSFER_ENERGY -> transferEnergy(tag)
            NfcAction.SEND_CONFIG -> sendConfig(tag, getString(R.string.config_poc))
            NfcAction.ACTIVATE_MODE -> activateMode(tag, getString(R.string.modo_especial))
            NfcAction.TAG_INFO -> showTagInfo(tag)
            else -> popupState.value =
                AlertData(getString(R.string.selecciona_accion), getString(R.string.no_accion_seleccionada))
        }

        currentAction = null
    }

    // ---------------------------------------------------------------------------------------------
    // Acciones NFC
    // ---------------------------------------------------------------------------------------------
    private fun readNdef(tag: Tag) {
        val data = NFCUtils.readNdefMessage(tag)
        val message = if (data != null)
            getString(R.string.leido_ndef, data)
        else
            getString(R.string.error_leer_ndef)

        popupState.value = AlertData(getString(R.string.resultado_lectura), message)
    }

    private fun readBinary(tag: Tag) {
        val data = NFCUtils.readBinary(tag)
        val message = if (data != null)
            getString(R.string.leido_binario, data.contentToString())
        else
            getString(R.string.error_leer_binario)

        popupState.value = AlertData(getString(R.string.resultado_lectura_binaria), message)
    }

    private fun writeNdef(tag: Tag, text: String) {
        val success = NFCUtils.writeNdefMessage(tag, text)
        val message = if (success)
            getString(R.string.escritura_ndef_ok)
        else
            getString(R.string.escritura_ndef_fail)

        popupState.value = AlertData(getString(R.string.resultado_escritura_ndef), message)
    }

    private fun writeBinary(tag: Tag, bytes: ByteArray) {
        val success = NFCUtils.writeBinary(tag, bytes)
        val message = if (success)
            getString(R.string.escritura_binaria_ok)
        else
            getString(R.string.escritura_binaria_fail)

        popupState.value = AlertData(getString(R.string.resultado_escritura_binaria), message)
    }

    private fun performTimedEnergyTransfer(tag: Tag, durationSeconds: Int) {
        lifecycleScope.launch {
            popupState.value = AlertData(
                getString(R.string.transferencia_energia),
                getString(R.string.iniciando_transferencia_energia, durationSeconds)
            )

            val endTime = System.currentTimeMillis() + durationSeconds * 1000
            while (System.currentTimeMillis() < endTime) {
                NFCUtils.transferEnergy(tag)
                delay(1000)
            }

            popupState.value = AlertData(
                getString(R.string.accion_finalizada),
                getString(R.string.energia_finalizada)
            )
        }
    }

    private fun lockTag(tag: Tag) {
        val success = NFCUtils.lockTag(tag)
        val message = if (success)
            getString(R.string.bloqueo_irreversible)
        else
            getString(R.string.bloqueo_no_disponible)

        popupState.value = AlertData(getString(R.string.bloquear_etiqueta), message)
    }

    private fun transferEnergy(tag: Tag) {
        val success = NFCUtils.transferEnergy(tag)
        val message = if (success)
            getString(R.string.transferencia_energia_iniciada)
        else
            getString(R.string.transferencia_energia_no_soportada)

        popupState.value = AlertData(getString(R.string.transferencia_energia), message)
    }

    private fun sendConfig(tag: Tag, config: String) {
        val success = NFCUtils.writeNdefMessage(tag, "CMD_CONFIG:$config")
        val message = if (success)
            getString(R.string.config_enviada)
        else
            getString(R.string.config_fallo)

        popupState.value = AlertData(getString(R.string.enviar_config), message)
    }

    private fun activateMode(tag: Tag, mode: String) {
        val success = NFCUtils.writeNdefMessage(tag, "CMD_MODE:$mode")
        val message = if (success)
            getString(R.string.modo_activado, mode)
        else
            getString(R.string.modo_fallo)

        popupState.value = AlertData(getString(R.string.activar_modo), message)
    }

    private fun showTagInfo(tag: Tag) {
        val info = NFCUtils.getTagInfo(tag)
        popupState.value = AlertData(getString(R.string.info_etiqueta), info)
    }
}
