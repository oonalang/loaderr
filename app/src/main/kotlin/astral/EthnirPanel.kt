package astral.loader

import android.util.Base64
import org.json.JSONObject
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.URL
import java.net.URLEncoder
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import javax.net.ssl.HttpsURLConnection

internal object EthnirPanel {
    const val BASE = "https://ethnir.x10.mx"
    const val CATALOG = BASE + "/online-release.php?action=catalog"
    const val CONNECT = BASE + "/connect.php"
    const val GAME = "CODMGR"
    const val GAME_PACKAGE = "com.garena.game.codm"
    const val BUILD = "1"
    const val MAX_BYTES = 64L * 1024 * 1024
    private const val KEY_ID = "0852889cfc586045360d90b2576a0e1553419397fa20580eb42d4312de0b419f"
    private const val PUBLIC_KEY = "MIIBojANBgkqhkiG9w0BAQEFAAOCAY8AMIIBigKCAYEAwmSzEeuIUyJc7hYjBvHMES6kGsBSbHwKjekrS6nTcxctNic/0a9fIg7yHxMtjbEiCvDHFGsTRXx0EJn8s/P/LN1s/Zlm+mpDXQtzHOgfnMri4LDXA4/zB7E2xKtG/VpGvoWUJ7KisP5JcRjQc0Hp9iUmsuRiVu6B4W3sVxpHkCaYV0ZTAILL33emaeOMgcxLZ44nqD5CNPu+a67if41/pVbZ+hyCK074OwUGJFAgQNmP8axScfA3qyg63nqZpjee7dPBEOO9M+nMLdb510RqlO8eewwTStW5MSHIg6vFKVenNw8QTV9Udm0OF0uqvfsIrlvYc8TsNUSwOi4TkkkHL2RBM1TJayjmZHZRlNmoLuUDbsHaERsqjWrXmq/HEbeTdwJvkhL5czOy/LgV+hNqrw64inZtOKTDZopvHzTXX5sUYeeDGomrnC/HmuWI07vYtCxR+dQI0iRKHJT8GoCQ5MlquD3hwFxbExwYXZZigdLbEC7UWDodEmvfHcW0cCv7AgMBAAE="
    private val key by lazy {
        val der = Base64.decode(PUBLIC_KEY, Base64.DEFAULT)
        check(hex(MessageDigest.getInstance("SHA-256").digest(der)) == KEY_ID)
        KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(der))
    }
    private val idPattern = Regex("[a-z0-9][a-z0-9-]{0,23}")
    private val namePattern = Regex("[A-Za-z0-9][A-Za-z0-9_+-]{0,58}\\.so")
    private val releasePattern = Regex("[0-9a-f]{32}")
    private val hashPattern = Regex("[0-9a-f]{64}")
    private val revisionPattern = Regex("[0-9a-f]{16}")
    private val versionPattern = Regex("[A-Za-z0-9][A-Za-z0-9._+-]{0,49}")
    private val statuses = setOf("active", "maintenance", "down")

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it.toInt() and 255) }

    private fun connection(address: String): HttpsURLConnection {
        val url = URL(address)
        require(url.protocol == "https" && url.host == "ethnir.x10.mx" &&
            url.userInfo == null && (url.port == -1 || url.port == 443))
        return (url.openConnection() as HttpsURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 15000
            readTimeout = 25000
            useCaches = false
        }
    }

    private fun json(address: String, form: Map<String, String>? = null): JSONObject {
        val conn = connection(address)
        try {
            conn.setRequestProperty("Accept", "application/json")
            if (form != null) {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                val body = form.entries.joinToString("&") {
                    URLEncoder.encode(it.key, "UTF-8") + "=" + URLEncoder.encode(it.value, "UTF-8")
                }.toByteArray(Charsets.UTF_8)
                conn.setFixedLengthStreamingMode(body.size)
                conn.outputStream.use { it.write(body) }
            }
            val status = conn.responseCode
            val input = (if (status in 200..299) conn.inputStream else conn.errorStream)
                ?: throw IOException("Panel HTTP " + status)
            val raw = input.use { stream ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val n = stream.read(buffer)
                    if (n < 0) break
                    if (output.size() + n > 512 * 1024) throw IOException("Panel response too large")
                    output.write(buffer, 0, n)
                }
                output.toString("UTF-8")
            }
            val result = try { JSONObject(raw) } catch (_: Exception) {
                throw IOException("Invalid panel response (HTTP " + status + ")")
            }
            if (status !in 200..299) throw IOException(result.optString("reason", "Panel HTTP " + status))
            return result
        } finally {
            conn.disconnect()
        }
    }

    private fun decode(value: String, limit: Int): ByteArray {
        require(value.length <= limit)
        val decoded = Base64.decode(value, Base64.DEFAULT)
        require(Base64.encodeToString(decoded, Base64.NO_WRAP) == value)
        return decoded
    }

    private fun verify(payload: ByteArray, encodedSignature: String) {
        val verifier = Signature.getInstance("SHA256withRSA")
        verifier.initVerify(key)
        verifier.update(payload)
        if (!verifier.verify(decode(encodedSignature, 2048))) throw IOException("Panel signature rejected")
    }

    fun validate(license: String, serial: String): String {
        if (license.isBlank() || license.length > 128 || license.any { it.isISOControl() || it == '|' })
            throw IOException("Malformed key")
        if (!serial.matches(Regex("[A-Za-z0-9-]{8,64}"))) throw IOException("Device identifier unavailable")
        val nonce = hex(ByteArray(32).also { SecureRandom().nextBytes(it) })
        val response = json(CONNECT, mapOf("protocol" to "2", "game" to GAME, "build" to BUILD,
            "user_key" to license, "serial" to serial, "nonce" to nonce))
        if (!response.optBoolean("status")) throw IOException(response.optString("reason", "Access key rejected"))
        val data = response.getJSONObject("data")
        val payload = data.getString("payload")
        verify(payload.toByteArray(Charsets.UTF_8), data.getString("sig"))
        val fields = payload.split('|')
        if (fields.size != 11 || fields[0] != "v2" || fields[1] != GAME || fields[2] != BUILD ||
            fields[3] != license || fields[4] != serial || fields[5] != nonce || fields[10] != KEY_ID)
            throw IOException("License claims rejected")
        val issued = fields[6].toLongOrNull() ?: throw IOException("Invalid license time")
        val until = fields[7].toLongOrNull() ?: throw IOException("Invalid lease")
        val expiry = fields[8].toLongOrNull() ?: throw IOException("Invalid license expiry")
        val now = System.currentTimeMillis() / 1000
        if (issued < now - 180 || issued > now + 60 || until <= now || until <= issued ||
            until - issued > 180 || until > expiry) throw IOException("License expired or device clock incorrect")
        val tier = when (fields[9]) {
            "7" -> "premium"
            "3" -> "free"
            else -> throw IOException("Invalid license capabilities")
        }
        if (data.getString("tier") != tier) throw IOException("License tier mismatch")
        return tier
    }

    private fun manifest(edition: String): JSONObject {
        require(idPattern.matches(edition))
        val envelope = json(BASE + "/online-release.php?action=manifest&edition=" + edition)
        if (envelope.getString("algorithm") != "RSA-PKCS1-v1_5-SHA256" ||
            envelope.getString("key_id") != KEY_ID) throw IOException("Release signing key mismatch")
        val payload = decode(envelope.getString("payload"), 8192)
        verify(payload, envelope.getString("signature"))
        val m = JSONObject(String(payload, Charsets.UTF_8))
        val name = m.getString("name")
        val id = m.getString("release_id")
        val expected = BASE + "/online-release.php?edition=" + edition + "&action=download&id=" + id
        if (m.getInt("schema") != 1 || m.getString("edition") != edition ||
            !namePattern.matches(name) || !releasePattern.matches(id) ||
            !hashPattern.matches(m.getString("sha256")) || !versionPattern.matches(m.getString("version")) ||
            m.getLong("size") !in 64L..MAX_BYTES || m.getInt("elf_machine") != 183 ||
            m.getString("status") !in statuses || m.getString("download_url") != expected)
            throw IOException("Release claims rejected")
        return m
    }

    fun revision(): String {
        val result = json(BASE + "/online-release.php?action=revision")
        val value = result.getString("revision")
        if (result.getInt("schema") != 1 || !revisionPattern.matches(value)) throw IOException("Invalid panel revision")
        return value
    }

    fun catalog(): JSONObject {
        val snapshot = json(CATALOG)
        val rev = snapshot.getString("revision")
        val categories = snapshot.getJSONArray("categories")
        if (snapshot.getInt("schema") != 1 || !revisionPattern.matches(rev) || categories.length() > 100)
            throw IOException("Invalid panel catalog")
        val rows = JSONArray()
        val seen = HashSet<String>()
        for (i in 0 until categories.length()) {
            val category = categories.getJSONObject(i)
            val id = category.getString("id")
            val name = category.getString("name")
            val label = category.getString("label")
            if (!idPattern.matches(id) || !namePattern.matches(name) || !seen.add(id) ||
                label.length !in 2..40 || label.any { it.isISOControl() || it == '<' || it == '>' })
                throw IOException("Invalid category")
            val row = JSONObject().put("EDITION", id).put("NAME", label).put("TYPE", GAME)
                .put("ARCH", "64bit").put("GAME", GAME_PACKAGE).put("STATUS", "UNPUBLISHED")
            if (category.getBoolean("published")) {
                val m = manifest(id)
                if (m.getString("name") != name || m.getString("release_id") != category.getString("release_id") ||
                    m.getLong("size") != category.getLong("size") ||
                    m.getString("status") != category.getString("status") ||
                    m.getString("version") != category.getString("version"))
                    throw IOException("Catalog changed; refresh and try again")
                row.put("STATUS", m.getString("status")).put("VERSION", m.getString("version"))
                    .put("DOWNLOAD", m.getString("download_url")).put("SHA256", m.getString("sha256"))
                    .put("SIZE", m.getLong("size")).put("RELEASE_ID", m.getString("release_id"))
            }
            rows.put(row)
        }
        if (revision() != rev) throw IOException("Catalog changed; refresh and try again")
        return JSONObject().put("DATA", rows).put("REVISION", rev)
    }


    fun verifyCachedRelease(edition: String, expectedRelease: String, file: File) {
        val manifest = manifest(edition)
        if (manifest.getString("status") != "active" || manifest.getString("release_id") != expectedRelease)
            throw IOException("This release was changed or disabled. Refresh the library list.")
        val expectedSize = manifest.getLong("size")
        if (!file.isFile || file.length() != expectedSize)
            throw IOException("The downloaded library is missing or incomplete.")
        val digest = MessageDigest.getInstance("SHA-256")
        var readTotal = 0L
        file.inputStream().use { input ->
            val buffer = ByteArray(16384)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                readTotal += read
                if (readTotal > expectedSize) throw IOException("Downloaded library has changed.")
                digest.update(buffer, 0, read)
            }
        }
        if (readTotal != expectedSize || hex(digest.digest()) != manifest.getString("sha256"))
            throw IOException("Downloaded library failed verification. Download it again.")
    }

    fun download(edition: String, expectedRelease: String, destination: File, progress: (Int) -> Unit) {
        val m = manifest(edition)
        if (m.getString("status") != "active" || m.getString("release_id") != expectedRelease)
            throw IOException("Release changed or is unavailable. Refresh the library list.")
        val size = m.getLong("size")
        val digest = MessageDigest.getInstance("SHA-256")
        val temporary = File.createTempFile("ethnir-", ".part", destination.parentFile)
        try {
            val conn = connection(m.getString("download_url"))
            try {
                if (conn.responseCode != 200) throw IOException("Release download HTTP " + conn.responseCode)
                if (conn.contentLengthLong >= 0 && conn.contentLengthLong != size)
                    throw IOException("Release length mismatch")
                var total = 0L
                var previous = -1
                conn.inputStream.use { input ->
                    temporary.outputStream().use { output ->
                        val buffer = ByteArray(16384)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > size) throw IOException("Release exceeds signed size")
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                            val value = (total * 100 / size).toInt()
                            if (value != previous) { previous = value; progress(value) }
                        }
                    }
                }
                if (total != size || hex(digest.digest()) != m.getString("sha256"))
                    throw IOException("Release integrity verification failed")
            } finally { conn.disconnect() }
            val fresh = manifest(edition)
            if (fresh.getString("status") != "active" ||
                fresh.getString("release_id") != expectedRelease ||
                fresh.getString("sha256") != m.getString("sha256") || fresh.getLong("size") != size)
                throw IOException("Release changed during download")
            java.nio.file.Files.move(temporary.toPath(), destination.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
        } finally { temporary.delete() }
    }
}
