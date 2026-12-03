package astral.loader

import android.content.ContentResolver
import android.provider.Settings

class PanelLicenseValidator(private val contentResolver: ContentResolver) {
    fun deviceSerial(): String =
        Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID).orEmpty()

    fun validate(licenseKey: String, endpoint: String, game: String): String {
        if (endpoint != EthnirPanel.CONNECT || game != EthnirPanel.GAME) return "Panel endpoint unavailable"
        return try {
            EthnirPanel.validate(licenseKey, deviceSerial())
            SUCCESS_TOKEN
        } catch (error: Exception) {
            error.message ?: "Validation request failed"
        }
    }

    fun isSuccess(response: String): Boolean = response == SUCCESS_TOKEN

    private companion object {
        const val SUCCESS_TOKEN = "ETHNIR_VERIFIED"
    }
}
