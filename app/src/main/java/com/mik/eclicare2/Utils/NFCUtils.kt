package com.mik.eclicare2.Utils

import android.nfc.FormatException
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.Tag
import android.nfc.tech.*
import java.io.IOException
import java.nio.charset.Charset

object NFCUtils {

    // ---------------------------------------------------------------------------------------------
    // ------------------------------ Lectura / Escritura NDEF --------------------------------------
    // ---------------------------------------------------------------------------------------------

    fun readNdefMessage(tag: Tag): String? {
        val ndef = Ndef.get(tag) ?: return null
        return try {
            ndef.connect()
            val message = ndef.ndefMessage
            // Extraer texto del primer registro (si existe)
            val record = message.records.firstOrNull() ?: return null
            val payload = record.payload
            ndef.close()
            // Asumiendo que el contenido es texto en UTF-8
            String(payload, Charsets.UTF_8).drop(3) // drop(3) si tiene el prefijo de idioma
        } catch (e: IOException) {
            e.printStackTrace()
            null
        } catch (e: FormatException) {
            e.printStackTrace()
            null
        }
    }

    fun writeNdefMessage(tag: Tag, text: String): Boolean {
        val ndef = Ndef.get(tag) ?: return false
        return try {
            ndef.connect()
            val mimeRecord = NdefRecord.createTextRecord("en", text)
            val message = NdefMessage(arrayOf(mimeRecord))
            ndef.writeNdefMessage(message)
            ndef.close()
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    // ---------------------------------------------------------------------------------------------
    // ------------------------------ Lectura / Escritura Binaria -----------------------------------
    // ---------------------------------------------------------------------------------------------
    /**
     * Ejemplo simplificado de lectura binaria en MifareUltralight.
     */
    fun readBinary(tag: Tag): ByteArray? {
        val mifare = MifareUltralight.get(tag) ?: return null
        return try {
            mifare.connect()
            // Leemos las primeras 4 páginas (ejemplo)
            val page0 = mifare.readPages(0)
            val page1 = mifare.readPages(1)
            mifare.close()
            // Concatenamos
            page0 + page1
        } catch (e: IOException) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Ejemplo simplificado de escritura binaria en MifareUltralight.
     */
    fun writeBinary(tag: Tag, data: ByteArray): Boolean {
        val mifare = MifareUltralight.get(tag) ?: return false
        return try {
            mifare.connect()
            // Escribimos solo en la page 4, por ejemplo
            // MifareUltralight escribe de 4 en 4 bytes
            // Asegúrate de que data.length <= 4
            mifare.writePage(4, data)
            mifare.close()
            true
        } catch (e: IOException) {
            e.printStackTrace()
            false
        }
    }

    // ---------------------------------------------------------------------------------------------
    // ------------------------------ Bloquear una etiqueta -----------------------------------------
    // ---------------------------------------------------------------------------------------------
    /**
     * Bloquear la etiqueta MifareUltralight para que sea de solo lectura (ejemplo).
     * NOTA: Depende del tipo de etiqueta y comandos específicos.
     */
    fun lockTag(tag: Tag): Boolean {
        // Ejemplo muy simplificado: escribir Lock Bytes en página 2 de MifareUltralight
        return false
      /*  val mifare = MifareUltralight.get(tag) ?: return false
        return try {
            mifare.connect()
            // Lock bits: primer byte 0xFF (bloquea las 4 páginas user memory)
            val lockBytes = byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())
            mifare.writePage(2, lockBytes)
            mifare.close()
            true
        } catch (e: IOException) {
            e.printStackTrace()
            false
        }*/
    }

    // ---------------------------------------------------------------------------------------------
    // ------------------------------ Transferencia de energía (PTP) --------------------------------
    // ---------------------------------------------------------------------------------------------
    /**
     * Método de ejemplo/Stub para la transferencia de energía NFC.
     * Necesitas un chip NFC con soporte PTP y APIs específicas para controlarlo.
     */
    fun transferEnergy(tag: Tag): Boolean {
        // Aquí debería ir la lógica concreta de PTP, si tu dispositivo lo soporta.
        // Por defecto, retornamos false para indicar que no está implementado.
        return false
    }

    // ---------------------------------------------------------------------------------------------
    // ------------------------------ Información de la etiqueta ------------------------------------
    // ---------------------------------------------------------------------------------------------
    fun getTagInfo(tag: Tag): String {
        val sb = StringBuilder()
        sb.append("🔹 **Información de la Etiqueta NFC** 🔹\n\n")

        // Listar tecnologías soportadas
        sb.append("📌 **Tecnologías soportadas:** ${tag.techList.joinToString()}\n\n")

        // Información general
        sb.append("🔹 **ID de la etiqueta (UID):** ${tag.id.joinToString(":") { "%02X".format(it) }}\n\n")

        // Información para etiquetas NDEF
        val ndef = Ndef.get(tag)
        if (ndef != null) {
            sb.append("📄 **Formato NDEF:** Sí\n")
            sb.append("📂 **Tamaño máximo NDEF:** ${ndef.maxSize} bytes\n")
            sb.append("📦 **Tipo NDEF:** ${ndef.type}\n")
            sb.append("✍ **¿Es grabable?** ${if (ndef.isWritable) "Sí" else "No"}\n\n")
        } else {
            sb.append("📄 **Formato NDEF:** No soportado\n\n")
        }

        // Información para etiquetas NDEF formato vacío
        val ndefFormatable = NdefFormatable.get(tag)
        if (ndefFormatable != null) {
            sb.append("🔧 **Formato NDEF posible:** Sí, pero requiere formateo\n\n")
        }

        // Información específica de Mifare Classic
        val mifareClassic = MifareClassic.get(tag)
        if (mifareClassic != null) {
            sb.append("💾 **Tipo Mifare Classic:** ${mifareClassic.type}\n")
            sb.append("🔒 **Número de sectores:** ${mifareClassic.sectorCount}\n")
            sb.append("🔢 **Número de bloques:** ${mifareClassic.blockCount}\n")
            sb.append("⚡ **Tamaño total:** ${mifareClassic.size} bytes\n\n")
        }

        // Información específica de Mifare Ultralight
        val mifareUltralight = MifareUltralight.get(tag)
        if (mifareUltralight != null) {
            val tipo = when (mifareUltralight.type) {
                MifareUltralight.TYPE_ULTRALIGHT -> "Mifare Ultralight"
                MifareUltralight.TYPE_ULTRALIGHT_C -> "Mifare Ultralight C"
                else -> "Desconocido"
            }
            sb.append("📡 **Tipo Mifare Ultralight:** $tipo\n\n")
        }

        // Información específica de NFC-A (ISO 14443-3A)
        val nfcA = NfcA.get(tag)
        if (nfcA != null) {
            sb.append("📶 **Tipo NFC-A (ISO 14443-3A):**\n")
            sb.append("   - **SAK:** ${nfcA.sak}\n")
            sb.append("   - **ATQA:** ${nfcA.atqa.joinToString(":") { "%02X".format(it) }}\n")
            sb.append("   - **Velocidad Máxima:** ${nfcA.maxTransceiveLength} bytes\n\n")
        }

        // Información específica de NFC-B (ISO 14443-3B)
        val nfcB = NfcB.get(tag)
        if (nfcB != null) {
            sb.append("📶 **Tipo NFC-B (ISO 14443-3B):**\n")
            sb.append("   - **Application Data:** ${nfcB.applicationData.joinToString(":") { "%02X".format(it) }}\n")
            sb.append("   - **Protocol Info:** ${nfcB.protocolInfo.joinToString(":") { "%02X".format(it) }}\n")
            sb.append("   - **Velocidad Máxima:** ${nfcB.maxTransceiveLength} bytes\n\n")
        }

        // Información específica de NFC-F (Felica)
        val nfcF = NfcF.get(tag)
        if (nfcF != null) {
            sb.append("📡 **Tipo NFC-F (Felica):**\n")
            sb.append("   - **System Code:** ${nfcF.systemCode.joinToString(":") { "%02X".format(it) }}\n")
            sb.append("   - **Manufacturer:** ${nfcF.manufacturer.joinToString(":") { "%02X".format(it) }}\n")
            sb.append("   - **Velocidad Máxima:** ${nfcF.maxTransceiveLength} bytes\n\n")
        }

        // Información específica de NFC-V (ISO 15693)
        val nfcV = NfcV.get(tag)
        if (nfcV != null) {
            sb.append("📡 **Tipo NFC-V (ISO 15693):**\n")
            sb.append("   - **DSFID:** ${nfcV.dsfId}\n")
            sb.append("   - **tag:** ${nfcV.tag}\n")
            sb.append("   - **Velocidad Máxima:** ${nfcV.maxTransceiveLength} bytes\n\n")
        }

        return sb.toString()
    }


}
