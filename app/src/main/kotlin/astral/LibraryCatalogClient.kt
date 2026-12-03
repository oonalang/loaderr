package astral.loader

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException

class LibraryCatalogClient(private val endpoint: String) {
    suspend fun load(): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            require(endpoint == EthnirPanel.CATALOG)
            EthnirPanel.catalog()
        }
    }

    suspend fun revision(): Result<String> = withContext(Dispatchers.IO) {
        runCatching { EthnirPanel.revision() }
    }

    suspend fun redeem(licenseKey: String, serial: String): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            val tier = EthnirPanel.validate(licenseKey, serial)
            val catalog = load().getOrThrow()
            JSONObject().put("status", true).put("game", EthnirPanel.GAME)
                .put("tier", tier).put("catalog", catalog)
        }
    }
}
