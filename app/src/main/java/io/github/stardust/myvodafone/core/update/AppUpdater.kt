package io.github.stardust.myvodafone.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/** One release as the app needs it: the version, its notes and the APK that goes with them. */
data class ReleaseInfo(
    val latestVersion: String,
    val releaseNotes: String,
    val apkUrl: String,
    val apkName: String,
    val apkSizeBytes: Long,
    val releasePageUrl: String
)

/** What the updater is doing, so the sheet draws it instead of guessing. */
sealed interface UpdateState {
    data object Idle : UpdateState

    data object Checking : UpdateState

    data class UpToDate(val currentVersion: String) : UpdateState

    data class Available(
        val latestVersion: String,
        val currentVersion: String,
        val releaseNotes: String,
        val apkUrl: String,
        val apkName: String,
        val apkSizeBytes: Long,
        val releasePageUrl: String
    ) : UpdateState

    /** [progress] is null while the size is still unknown, so the bar stays indeterminate. */
    data class Downloading(
        val latestVersion: String,
        val progress: Float?,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateState

    data class ReadyToInstall(val latestVersion: String, val apkFile: File) : UpdateState

    data class Error(
        val message: String,
        val releasePageUrl: String = AppUpdater.RELEASES_URL
    ) : UpdateState
}

/** How the hand-off to Android's installer ended, so the sheet can say what to do next. */
enum class InstallLaunchResult { Launched, PermissionRequired, Failed }

/**
 * Checks this repository's own GitHub releases, downloads the signed APK and hands it to Android's
 * installer.
 *
 * <p>It is kept away from the operator's side of the app: its client is its own [OkHttpClient], it
 * carries no cookie and no session, and it talks to exactly two addresses - the release API of this
 * one repository and that repository's own download path. An APK from anywhere else is refused
 * before a byte is written.
 */
object AppUpdater {
    const val REPO_URL = "https://github.com/Star-Dust-0/MyVodafone"
    const val RELEASES_URL = "https://github.com/Star-Dust-0/MyVodafone/releases"
    const val LATEST_API_URL = "https://api.github.com/repos/Star-Dust-0/MyVodafone/releases/latest"

    /** Only an APK from this repository's own releases is ever downloaded. */
    const val ALLOWED_APK_PREFIX = "https://github.com/Star-Dust-0/MyVodafone/releases/download/"

    private const val USER_AGENT = "MyVodafone-Android"
    private const val CONNECT_TIMEOUT_SECONDS = 15L
    private const val READ_TIMEOUT_SECONDS = 20L

    /** How much has to arrive before the sheet is told again: often enough to look alive, rarely enough to stay cheap. */
    private const val PROGRESS_STEP_BYTES = 256L * 1024L

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    /**
     * Compares two dotted versions numerically, so 2.0.10 is newer than 2.0.2 and a leading "v"
     * changes nothing. A suffix such as "-beta" is dropped, so the numbers decide.
     */
    fun compareVersions(remote: String, current: String): Int {
        fun parts(version: String): List<Int> = version.trim()
            .removePrefix("v").removePrefix("V")
            .substringBefore('-').substringBefore('+')
            .split('.')
            .map { segment -> segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
        val left = parts(remote)
        val right = parts(current)
        for (i in 0 until maxOf(left.size, right.size)) {
            val a = left.getOrElse(i) { 0 }
            val b = right.getOrElse(i) { 0 }
            if (a != b) return if (a > b) 1 else -1
        }
        return 0
    }

    /**
     * The release the app cares about, read from the GitHub document: its version, its notes, and the
     * first APK that is not a debug build and sits on this repository's own download path.
     */
    fun parseRelease(json: String): ReleaseInfo? = try {
        val root = JSONObject(json)
        val tag = root.optString("tag_name").removePrefix("v").removePrefix("V").takeIf { it.isNotBlank() }
        val page = root.optString("html_url").takeIf { it.startsWith("https://github.com/") } ?: RELEASES_URL
        val assets = root.optJSONArray("assets")
        var found: ReleaseInfo? = null
        if (tag != null && assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                val url = asset.optString("browser_download_url")
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                if (name.contains("debug", ignoreCase = true)) continue
                if (!url.startsWith(ALLOWED_APK_PREFIX)) continue
                found = ReleaseInfo(
                    latestVersion = tag,
                    releaseNotes = root.optString("body").orEmpty().trim(),
                    apkUrl = url,
                    apkName = name,
                    apkSizeBytes = asset.optLong("size", 0L),
                    releasePageUrl = page
                )
                break
            }
        }
        found
    } catch (unreadable: Exception) {
        null
    }

    /** Asks GitHub for the latest release and says what it means for this build. */
    suspend fun check(currentVersion: String): UpdateState = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(LATEST_API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", USER_AGENT)
            .build()
        val document = try {
            client.newCall(request).execute().use { response ->
                when {
                    response.code == 404 -> return@withContext UpdateState.Error(
                        "مفيش إصدار منشور على GitHub لسه.",
                        RELEASES_URL
                    )
                    response.code == 403 -> return@withContext UpdateState.Error(
                        "GitHub رفض الطلب مؤقتًا. جرّب تاني بعد شوية.",
                        RELEASES_URL
                    )
                    !response.isSuccessful -> return@withContext UpdateState.Error(
                        "GitHub رد بخطأ ${response.code}.",
                        RELEASES_URL
                    )
                    else -> response.body?.string().orEmpty()
                }
            }
        } catch (offline: IOException) {
            return@withContext UpdateState.Error(
                "مش قادرين نوصل لـGitHub. اتأكد من الاتصال وجرّب تاني.",
                RELEASES_URL
            )
        }
        val info = parseRelease(document) ?: return@withContext UpdateState.Error(
            "آخر إصدار على GitHub مش فيه ملف APK ينفع للتحديث.",
            RELEASES_URL
        )
        if (compareVersions(info.latestVersion, currentVersion) > 0) {
            UpdateState.Available(
                latestVersion = info.latestVersion,
                currentVersion = currentVersion,
                releaseNotes = info.releaseNotes,
                apkUrl = info.apkUrl,
                apkName = info.apkName,
                apkSizeBytes = info.apkSizeBytes,
                releasePageUrl = info.releasePageUrl
            )
        } else {
            UpdateState.UpToDate(currentVersion)
        }
    }

    /**
     * Streams the APK into the app's own cache and reports progress as it goes.
     *
     * <p>It is written to a .part file and only renamed once it is whole, so an interrupted download
     * can never be handed to the installer as a broken APK.
     */
    suspend fun downloadApk(
        context: Context,
        info: UpdateState.Available,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        require(info.apkUrl.startsWith(ALLOWED_APK_PREFIX)) {
            "التحديث لازم يكون من صفحة إصدارات التطبيق نفسها."
        }
        val directory = File(context.cacheDir, "updates").apply { mkdirs() }
        // Anything left from an earlier attempt goes: the app installs one file at a time.
        directory.listFiles()?.forEach { stale ->
            if (stale.name.endsWith(".apk") || stale.name.endsWith(".part")) stale.delete()
        }
        val target = File(directory, info.apkName)
        val part = File(directory, info.apkName + ".part")
        val request = Request.Builder()
            .url(info.apkUrl)
            .header("User-Agent", USER_AGENT)
            .build()
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("GitHub رد بخطأ ${response.code} وقت تحميل التحديث.")
                }
                val body = response.body ?: throw IllegalStateException("التحميل رجع فاضي.")
                val total = body.contentLength().takeIf { it > 0 } ?: info.apkSizeBytes
                var done = 0L
                var reported = 0L
                body.byteStream().use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            done += read
                            if (done - reported >= PROGRESS_STEP_BYTES) {
                                reported = done
                                onProgress(done, total)
                            }
                        }
                        output.flush()
                    }
                }
            }
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            onProgress(target.length(), target.length())
            target
        } catch (failure: Throwable) {
            part.delete()
            throw failure
        }
    }

    /**
     * Deletes installers left behind in the app's cache.
     *
     * <p>An update that has been applied leaves the APK it came from in `cacheDir/updates`, and a
     * cancelled download leaves a `.part`. Neither is any use afterwards, and on a phone short of
     * space they are the difference between an update and a failed one. Run at launch, before any
     * download has started, so it can never take the file the app is about to install.
     *
     * @return how many files were removed.
     */
    fun cleanStaleApks(context: Context): Int {
        val directory = File(context.cacheDir, "updates")
        if (!directory.isDirectory) return 0
        var removed = 0
        directory.listFiles()?.forEach { stale ->
            if (!stale.isFile) return@forEach
            val name = stale.name
            if (name.endsWith(".apk", ignoreCase = true) || name.endsWith(".part", ignoreCase = true)) {
                if (stale.delete()) removed++
            }
        }
        return removed
    }

    /**
     * Hands the downloaded APK to Android's own installer.
     *
     * <p>Android 8 and later wants the person to allow installs from this app once. When that is
     * missing the settings page for it is opened and the caller is told, so the sheet asks for one
     * more tap instead of failing quietly.
     */
    fun installApk(context: Context, apkFile: File): InstallLaunchResult {
        if (!apkFile.exists()) return InstallLaunchResult.Failed
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                val settings = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + context.packageName)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(settings)
                InstallLaunchResult.PermissionRequired
            } else {
                val uri = FileProvider.getUriForFile(
                    context,
                    context.packageName + ".fileprovider",
                    apkFile
                )
                val install = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(install)
                InstallLaunchResult.Launched
            }
        } catch (blocked: Exception) {
            InstallLaunchResult.Failed
        }
    }
}
