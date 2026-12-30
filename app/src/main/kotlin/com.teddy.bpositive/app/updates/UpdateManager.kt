package com.teddy.bpositive.app.updates

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import com.teddy.bpositive.MainActivity
import com.teddy.bpositive.R
import com.teddy.bpositive.model.UpdateMetadata
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Single owner of the self-update flow. UI only observes [state], so rotation or
 * navigation never loses a download. Public functions are main-thread only.
 */
object UpdateManager {
    private const val UPDATE_URL =
        "https://raw.githubusercontent.com/teddypro1/Teddy-WebApp/main/update.json"

    /**
     * Optional manifest signing: Base64 (X.509) EC P-256 public key. When set, update.json.sig
     * (Base64 SHA256withECDSA over the exact update.json bytes) must verify. Empty = off.
     */
    private const val MANIFEST_PUBLIC_KEY = ""
    private const val PREFS = "teddy_update"
    private const val JOB_ID = 7301
    private const val CHANNEL = "app_updates"
    private const val TAG = "TeddyUpdate"

    data class State(
        val installedName: String = "Unknown",
        val installedCode: Long = 0L,
        val metadata: UpdateMetadata? = null,
        val status: String = "Not checked yet",
        val checking: Boolean = false,
        val dialogVisible: Boolean = false,
        val mandatory: Boolean = false,
        val downloading: Boolean = false,
        val downloaded: Long = 0L,
        val total: Long = 0L,
        val message: String = "",
        val apk: File? = null
    ) {
        val progress: Float
            get() = if (total > 0L) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f
    }

    var state by mutableStateOf(State())
        private set

    private val main = Handler(Looper.getMainLooper())
    private val checkExecutor = Executors.newSingleThreadExecutor()
    private val workExecutor = Executors.newSingleThreadExecutor()
    private var appContext: Context? = null
    private var installAfterPermission = false
    @Volatile private var cancelRequested = false

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Loads the last known manifest (so a required update also applies offline). Idempotent. */
    fun init(context: Context) {
        if (appContext != null) return
        val app = context.applicationContext
        appContext = app
        val info = runCatching { app.packageManager.getPackageInfo(app.packageName, 0) }.getOrNull()
        state = state.copy(
            installedName = info?.versionName ?: "Unknown",
            installedCode = info?.let(::versionCodeOf) ?: 0L
        )
        prefs(app).getString("manifest", null)?.let { raw ->
            runCatching { apply(app, raw, manual = false) }
        }
        scheduleBackgroundCheck(app)
    }

    fun check(context: Context, manual: Boolean, onDone: () -> Unit = {}) {
        init(context)
        val app = context.applicationContext
        state = state.copy(checking = true, status = "Checking for updates...")
        checkExecutor.execute {
            val result = runCatching { fetchManifest() }
            main.post {
                result.mapCatching { apply(app, it, manual) }
                    .onSuccess { prefs(app).edit().putString("manifest", result.getOrThrow()).apply() }
                    .onFailure {
                        Log.w(TAG, "Update check failed", it)
                        state = state.copy(status = it.message ?: "Could not check for updates.")
                    }
                state = state.copy(checking = false)
                onDone()
            }
        }
    }

    private fun fetchText(url: String): ByteArray {
        val request = Request.Builder().url(url).header("Cache-Control", "no-cache").build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "Update information is unavailable (HTTP ${response.code})." }
            return response.body?.bytes() ?: error("Update information is empty.")
        }
    }

    private fun fetchManifest(): String {
        val bytes = fetchText(UPDATE_URL)
        if (MANIFEST_PUBLIC_KEY.isNotEmpty()) {
            val key = KeyFactory.getInstance("EC").generatePublic(
                X509EncodedKeySpec(Base64.decode(MANIFEST_PUBLIC_KEY, Base64.DEFAULT))
            )
            val signature = Base64.decode(String(fetchText("$UPDATE_URL.sig")).trim(), Base64.DEFAULT)
            val verifier = Signature.getInstance("SHA256withECDSA")
            verifier.initVerify(key)
            verifier.update(bytes)
            check(verifier.verify(signature)) { "Update information signature is invalid." }
        }
        return String(bytes, Charsets.UTF_8)
    }

    private fun apply(context: Context, raw: String, manual: Boolean) {
        val json = JSONObject(raw)
        val metadata = UpdateMetadata(
            enabled = json.optBoolean("enabled", false),
            latestVersionName = json.optString("latestVersionName", ""),
            latestVersionCode = json.optLong("latestVersionCode", 0L),
            minimumSupportedVersionCode = json.optLong("minimumSupportedVersionCode", 0L),
            downloadUrl = json.optString("downloadUrl", ""),
            sha256 = json.optString("sha256", ""),
            releaseNotes = json.optString("releaseNotes", "")
        )
        check(metadata.latestVersionCode > 0L && metadata.latestVersionName.isNotBlank()) {
            "Update information has invalid version details."
        }
        val installed = state.installedCode
        // A minimum above the latest release would lock everyone out with nothing to install.
        val mandatory = metadata.enabled &&
            installed < minOf(metadata.minimumSupportedVersionCode, metadata.latestVersionCode)
        val store = prefs(context)
        var bucket = store.getInt("rollout_bucket", -1)
        if (bucket < 0) {
            bucket = (0..99).random()
            store.edit().putInt("rollout_bucket", bucket).apply()
        }
        val inRollout = bucket < json.optInt("rolloutPercentage", 100)
        val available = metadata.enabled && installed < metadata.latestVersionCode &&
            (inRollout || mandatory || manual)
        val snoozed = store.getLong("later_code", -1L) == metadata.latestVersionCode &&
            store.getString("later_date", "") == today()

        // Drop files left over from older releases (including one that is now installed).
        val folder = File(context.filesDir, "updates")
        folder.listFiles()?.forEach {
            // Keep a partial download of the current release even if rollout hides it for now.
            if (installed >= metadata.latestVersionCode || !it.name.startsWith(filePrefix(metadata))) it.delete()
        }
        val ready = File(folder, "${filePrefix(metadata)}.apk").takeIf { available && it.exists() }
        state = state.copy(
            metadata = metadata,
            mandatory = mandatory,
            apk = ready,
            dialogVisible = available && (mandatory || manual || !snoozed || state.dialogVisible),
            status = when {
                !metadata.enabled -> "Update service is temporarily disabled."
                mandatory -> "A required update is available: ${metadata.latestVersionName}."
                available -> "A new version is available: ${metadata.latestVersionName}."
                else -> "You are using the latest version."
            }
        )
    }

    private fun filePrefix(m: UpdateMetadata) = "teddy-${m.latestVersionCode}-${m.sha256.take(12).lowercase()}"
    private fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun later(context: Context) {
        val metadata = state.metadata ?: return
        if (state.mandatory) return
        prefs(context).edit().putLong("later_code", metadata.latestVersionCode)
            .putString("later_date", today()).apply()
        state = state.copy(dialogVisible = false)
    }

    fun cancelDownload() {
        cancelRequested = true
    }

    /** Dialog button: download first, then install. */
    fun proceed(context: Context) {
        val metadata = state.metadata ?: return
        if (state.apk?.exists() == true) {
            install(context)
            return
        }
        if (state.downloading) return
        val app = context.applicationContext
        cancelRequested = false
        state = state.copy(downloading = true, message = "Downloading update...", apk = null)
        workExecutor.execute {
            val result = runCatching { download(app, metadata) }
            main.post {
                result.onSuccess {
                    state = state.copy(downloading = false, apk = it, message = "Downloaded and verified.")
                    install(app)
                }.onFailure {
                    Log.w(TAG, "Update download failed", it)
                    state = state.copy(
                        downloading = false,
                        message = if (cancelRequested) "Download paused. It will resume where it stopped."
                        else "Download failed: ${it.message}. Tap again to resume."
                    )
                }
            }
        }
    }

    private fun download(context: Context, metadata: UpdateMetadata): File {
        require(metadata.downloadUrl.startsWith("https://")) { "The download URL must use HTTPS" }
        require(metadata.sha256.matches(Regex("(?i)[a-f0-9]{64}"))) { "The SHA-256 value is invalid" }
        val folder = File(context.filesDir, "updates").apply { mkdirs() }
        val part = File(folder, "${filePrefix(metadata)}.apk.part")
        val done = File(folder, "${filePrefix(metadata)}.apk")
        val have = if (part.exists()) part.length() else 0L
        val request = Request.Builder().url(metadata.downloadUrl)
            .apply { if (have > 0L) header("Range", "bytes=$have-") }
            .build()
        client.newCall(request).execute().use { response ->
            // 416: the partial file is already complete (or bad); the hash check decides.
            if (response.code != 416) {
                check(response.isSuccessful) { "HTTP ${response.code}" }
                val body = response.body ?: error("Empty response")
                val append = response.code == 206
                var count = if (append) have else 0L
                val total = if (body.contentLength() >= 0) count + body.contentLength() else 0L
                var lastUpdate = 0L
                body.byteStream().use { input ->
                    FileOutputStream(part, append).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            check(!cancelRequested) { "Cancelled" }
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            count += read
                            val now = System.currentTimeMillis()
                            if (now - lastUpdate > 200L) {
                                lastUpdate = now
                                val current = count
                                main.post { state = state.copy(downloaded = current, total = total) }
                            }
                        }
                        output.fd.sync()
                    }
                }
            }
        }
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(part).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (!actual.equals(metadata.sha256, ignoreCase = true)) {
            part.delete()
            error("Verification failed, the file was rejected")
        }
        runCatching { verifyApk(context, part) }.onFailure { part.delete() }.getOrThrow()
        done.delete()
        check(part.renameTo(done)) { "Could not save the update" }
        return done
    }

    @Suppress("DEPRECATION")
    private fun signersOf(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        return signatures?.map { it.toCharsString() }?.toSet().orEmpty()
    }

    @Suppress("DEPRECATION")
    private fun verifyApk(context: Context, file: File) {
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
        else PackageManager.GET_SIGNATURES
        val manager = context.packageManager
        val archive = manager.getPackageArchiveInfo(file.absolutePath, flags)
            ?: error("The file is not a valid app package")
        check(archive.packageName == context.packageName) { "The file belongs to a different app" }
        check(versionCodeOf(archive) > state.installedCode) { "The file is not newer than this app" }
        val theirs = signersOf(archive)
        // Some Android versions cannot read archive signatures; the installer still enforces them.
        if (theirs.isNotEmpty()) {
            check(theirs == signersOf(manager.getPackageInfo(context.packageName, flags))) {
                "The update is signed with a different key"
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun versionCodeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()

    fun install(context: Context) {
        val app = context.applicationContext
        val file = state.apk
        if (file == null || !file.exists()) {
            state = state.copy(apk = null, message = "Download the update again.")
            return
        }
        if (com.teddy.bpositive.messaging.call.CallManager.isBusy) {
            state = state.copy(message = "Finish your call, then tap Install.")
            return
        }
        if (Build.VERSION.SDK_INT >= 26 && !app.packageManager.canRequestPackageInstalls()) {
            installAfterPermission = true
            state = state.copy(message = "Allow installs from this app, then come back.")
            app.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        state = state.copy(message = "Preparing installation...")
        workExecutor.execute {
            runCatching {
                val installer = app.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                params.setAppPackageName(app.packageName)
                val id = installer.createSession(params)
                installer.openSession(id).use { session ->
                    session.openWrite("base.apk", 0, file.length()).use { output ->
                        FileInputStream(file).use { it.copyTo(output) }
                        session.fsync(output)
                    }
                    val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                    val result = PendingIntent.getBroadcast(
                        app, id, Intent(app, UpdateInstallReceiver::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or mutable
                    )
                    session.commit(result.intentSender)
                }
            }.onFailure {
                Log.w(TAG, "Install failed", it)
                main.post { state = state.copy(message = "Could not install: ${it.message}") }
            }
        }
    }

    fun onInstallMessage(message: String) {
        state = state.copy(message = message)
    }

    /** Continues an install after the user returns from the "unknown apps" settings. */
    fun onResume(context: Context) {
        if (!installAfterPermission) return
        installAfterPermission = false
        if (Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()) install(context)
    }

    private fun scheduleBackgroundCheck(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        if (scheduler.allPendingJobs.any { it.id == JOB_ID }) return
        scheduler.schedule(
            JobInfo.Builder(JOB_ID, ComponentName(context, UpdateCheckJobService::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(12 * 60 * 60 * 1000L)
                .setPersisted(true)
                .build()
        )
    }

    /** Used by the periodic job and by an "app_update" push. Notifies once per version. */
    fun backgroundCheck(context: Context, onDone: () -> Unit = {}) {
        val app = context.applicationContext
        check(app, manual = false) {
            val metadata = state.metadata
            if (metadata != null && state.dialogVisible &&
                !com.teddy.bpositive.data.MessagingNotificationState.isAppInForeground() &&
                prefs(app).getLong("notified_code", -1L) != metadata.latestVersionCode
            ) {
                prefs(app).edit().putLong("notified_code", metadata.latestVersionCode).apply()
                notify(app, metadata)
            }
            onDone()
        }
    }

    private fun notify(context: Context, metadata: UpdateMetadata) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val open = PendingIntent.getActivity(
            context, JOB_ID, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        manager.notify(
            JOB_ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_teddy)
                .setContentTitle("Update available")
                .setContentText("Version ${metadata.latestVersionName} is ready to download.")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        )
    }
}
