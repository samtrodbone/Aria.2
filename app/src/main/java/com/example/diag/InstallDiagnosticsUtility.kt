package com.example.diag

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.UserManager
import android.os.storage.StorageManager
import android.provider.OpenableColumns
import com.example.BuildConfig
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipFile

enum class DiagnosticSeverity(val label: String, val rank: Int) {
    PASS("PASS", 0),
    INFO("INFO", 1),
    WARN("WARN", 2),
    BLOCKER("BLOCKER", 3)
}

data class SigningCertFingerprint(
    val sha256: String,
    val sha1: String,
    val subjectDn: String,
    val issuerDn: String,
    val isDebugCertificate: Boolean
)

data class InstallBlockerCheck(
    val id: String,
    val title: String,
    val category: String,
    val severity: DiagnosticSeverity,
    val summary: String,
    val detail: String,
    val remediation: String
)

data class TargetApkComparison(
    val fileName: String,
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val minSdk: Int,
    val targetSdk: Int,
    val certSha256List: List<String>,
    val nativeAbisDetected: List<String>,
    val verdictSeverity: DiagnosticSeverity,
    val verdictSummary: String,
    val blockerReasons: List<String>
)

data class InstallDiagnosticsReport(
    val generatedAt: Long,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val isDebuggableFlag: Boolean,
    val signingFingerprints: List<SigningCertFingerprint>,
    val freeInternalBytes: Long,
    val totalInternalBytes: Long,
    val allocatableCacheBytes: Long,
    val deviceSdkInt: Int,
    val appMinSdk: Int,
    val appTargetSdk: Int,
    val deviceAbis: List<String>,
    val apkBundledAbis: List<String>,
    val installerPackage: String?,
    val userProfileCount: Int,
    val conflictingPackagesFound: List<String>,
    val providerAuthorities: List<String>,
    val checks: List<InstallBlockerCheck>,
    val targetApkComparison: TargetApkComparison? = null
) {
    val overallStatus: DiagnosticSeverity
        get() {
            val checkMax = checks.maxByOrNull { it.severity.rank }?.severity ?: DiagnosticSeverity.PASS
            val apkMax = targetApkComparison?.verdictSeverity ?: DiagnosticSeverity.PASS
            return if (apkMax.rank > checkMax.rank) apkMax else checkMax
        }

    fun formattedPlainReport(): String = buildString {
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(generatedAt))
        appendLine("ARIA Install & Build Diagnostics ($ts)")
        appendLine("Overall Status: ${overallStatus.label}")
        appendLine("Package: $packageName | Version: $versionName ($versionCode)")
        appendLine("BuildConfig.DEBUG=${BuildConfig.DEBUG} | FLAG_DEBUGGABLE=$isDebuggableFlag")
        appendLine("Device SDK: Android API $deviceSdkInt (App minSdk=$appMinSdk, targetSdk=$appTargetSdk)")
        appendLine("Device ABIs: ${deviceAbis.joinToString(", ")}")
        appendLine("APK Bundled ABIs: ${apkBundledAbis.ifEmpty { listOf("universal/none") }.joinToString(", ")}")
        appendLine(
            "Storage Free: ${InstallDiagnosticsUtility.formatBytes(freeInternalBytes)} / " +
                "${InstallDiagnosticsUtility.formatBytes(totalInternalBytes)}"
        )
        appendLine("Installer Source: ${installerPackage ?: "Direct / Unknown"}")
        appendLine("User Profiles Detected: $userProfileCount")
        signingFingerprints.forEachIndexed { idx, fp ->
            appendLine("Cert[$idx] SHA-256: ${fp.sha256}")
            appendLine("Cert[$idx] Subject: ${fp.subjectDn} (Debug=${fp.isDebugCertificate})")
        }
        if (conflictingPackagesFound.isNotEmpty()) {
            appendLine("Sibling/Conflicting Packages: ${conflictingPackagesFound.joinToString(", ")}")
        }
        appendLine()
        appendLine("--- Checks ---")
        checks.forEach { c ->
            appendLine("[${c.severity.label}] ${c.title} (${c.category}): ${c.summary}")
            appendLine("  Detail: ${c.detail}")
            if (c.remediation.isNotBlank()) {
                appendLine("  Fix: ${c.remediation}")
            }
        }
        targetApkComparison?.let { cmp ->
            appendLine()
            appendLine("--- Target APK Comparison (${cmp.fileName}) ---")
            appendLine("Verdict: [${cmp.verdictSeverity.label}] ${cmp.verdictSummary}")
            appendLine("Archive Package: ${cmp.packageName} | v${cmp.versionName} (${cmp.versionCode})")
            appendLine("Archive minSdk=${cmp.minSdk}, targetSdk=${cmp.targetSdk}")
            appendLine("Archive ABIs: ${cmp.nativeAbisDetected.ifEmpty { listOf("none/universal") }.joinToString(", ")}")
            appendLine("Archive Certs: ${cmp.certSha256List.joinToString(", ")}")
            cmp.blockerReasons.forEach { reason ->
                appendLine("  - $reason")
            }
        }
    }.trim()
}

/**
 * Inspects real device, package, certificate, storage, ABI, user-profile, and target-APK metadata
 * using zero dangerous or prohibited permissions so installation failures ("App not installed")
 * can be diagnosed inside the app.
 */
object InstallDiagnosticsUtility {

    private const val STORAGE_BLOCKER_BYTES = 250L * 1024L * 1024L
    private const val STORAGE_WARN_BYTES = 800L * 1024L * 1024L
    private const val MAX_INSPECT_APK_BYTES = 350L * 1024L * 1024L

    private val KNOWN_SIBLING_PACKAGES = listOf(
        "com.example",
        "com.example.aria",
        "com.aistudio.aria",
        "com.aistudio.ariavision"
    )

    fun runDiagnostics(
        context: Context,
        previousComparison: TargetApkComparison? = null
    ): InstallDiagnosticsReport {
        val pm = context.packageManager
        val pkgName = context.packageName
        val pkgInfo = querySelfPackageInfo(pm, pkgName)
        val appInfo = pkgInfo?.applicationInfo ?: context.applicationInfo

        val versionName = pkgInfo?.versionName ?: "unknown"
        val versionCode = extractVersionCode(pkgInfo)
        val isDebuggable = (appInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val appMinSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) appInfo.minSdkVersion else 24
        val appTargetSdk = appInfo.targetSdkVersion

        val signingCerts = extractSigningFingerprints(pkgInfo)
        val hasMultipleSigners = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo?.signingInfo?.hasMultipleSigners() == true
        } else {
            signingCerts.size > 1
        }

        // Storage stats
        val statFs = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val freeInternal = statFs?.availableBytes ?: context.filesDir.usableSpace
        val totalInternal = statFs?.totalBytes ?: context.filesDir.totalSpace
        val allocatableCache = readAllocatableCacheBytes(context)

        // ABI inspection of currently running APK
        val deviceAbis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val apkSourcePath = appInfo.sourceDir
        val apkBundledAbis = if (!apkSourcePath.isNullOrBlank()) {
            extractApkNativeAbis(File(apkSourcePath))
        } else {
            emptyList()
        }

        // User profiles (Work profile / secondary user can keep an old APK signature alive!)
        val userProfilesCount = runCatching {
            val um = context.getSystemService(Context.USER_SERVICE) as? UserManager
            um?.userProfiles?.size ?: 1
        }.getOrDefault(1)

        // Installer & Play Protect host visibility
        val installerPkg = readInstallerPackage(pm, pkgName)
        val playStoreInstalled = isPackageVisible(pm, "com.android.vending")

        // Check legacy/sibling packages and authority collisions
        val ownAuthorities = pkgInfo?.providers
            ?.mapNotNull { it.authority }
            ?.flatMap { it.split(';') }
            ?.filter { it.isNotBlank() }
            ?.toSet()
            .orEmpty()

        val siblingMatches = mutableListOf<String>()
        val authorityCollisions = mutableListOf<String>()
        for (candidate in KNOWN_SIBLING_PACKAGES) {
            if (candidate == pkgName) continue
            val other = queryOtherPackageInfo(pm, candidate) ?: continue
            val otherVer = extractVersionCode(other)
            val otherCert = extractSigningFingerprints(other).firstOrNull()?.sha256?.take(12) ?: "unknown"
            siblingMatches.add("$candidate (v${other.versionName ?: "?"}/$otherVer, cert=$otherCert…)")
            val otherAuths = other.providers
                ?.mapNotNull { it.authority }
                ?.flatMap { it.split(';') }
                ?.toSet()
                .orEmpty()
            val overlap = ownAuthorities.intersect(otherAuths)
            if (overlap.isNotEmpty()) {
                authorityCollisions.add("$candidate shares authority ${overlap.joinToString(",")}")
            }
        }

        val checks = buildList {
            add(
                evaluateSignatureCheck(
                    fingerprints = signingCerts,
                    isDebuggable = isDebuggable,
                    hasMultipleSigners = hasMultipleSigners,
                    installerPkg = installerPkg
                )
            )
            add(evaluateStorageCheck(freeInternal, totalInternal, allocatableCache))
            add(evaluateConflictingPackagesCheck(pkgName, siblingMatches, authorityCollisions))
            add(evaluateProfileCheck(userProfilesCount))
            add(evaluateAbiCheck(deviceAbis, apkBundledAbis))
            add(evaluateSdkCheck(Build.VERSION.SDK_INT, appMinSdk, appTargetSdk))
            add(evaluateInstallerAndPlayProtectCheck(installerPkg, playStoreInstalled, isDebuggable))
        }

        return InstallDiagnosticsReport(
            generatedAt = System.currentTimeMillis(),
            packageName = pkgName,
            versionName = versionName,
            versionCode = versionCode,
            isDebuggableFlag = isDebuggable,
            signingFingerprints = signingCerts,
            freeInternalBytes = freeInternal,
            totalInternalBytes = totalInternal,
            allocatableCacheBytes = allocatableCache,
            deviceSdkInt = Build.VERSION.SDK_INT,
            appMinSdk = appMinSdk,
            appTargetSdk = appTargetSdk,
            deviceAbis = deviceAbis,
            apkBundledAbis = apkBundledAbis,
            installerPackage = installerPkg,
            userProfileCount = userProfilesCount,
            conflictingPackagesFound = siblingMatches,
            providerAuthorities = ownAuthorities.sorted(),
            checks = checks,
            targetApkComparison = previousComparison
        )
    }

    /**
     * Safely reads metadata and signing certificates of a user-selected `.apk` via
     * Storage Access Framework (`OpenDocument`), without executing any code or requesting storage permissions.
     */
    fun inspectTargetApkUri(
        context: Context,
        uri: Uri,
        currentReport: InstallDiagnosticsReport
    ): InstallDiagnosticsReport {
        val displayName = resolveDisplayName(context, uri)
        val tempApk = File(context.cacheDir, "diag_apk_probe_${System.currentTimeMillis()}.apk")
        try {
            var copiedBytes = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempApk.outputStream().use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        copiedBytes += read
                        if (copiedBytes > MAX_INSPECT_APK_BYTES) {
                            throw IllegalStateException("Selected file exceeds 350 MB inspection limit.")
                        }
                        output.write(buf, 0, read)
                    }
                }
            } ?: throw IllegalStateException("Unable to open selected APK stream.")

            if (!tempApk.exists() || copiedBytes < 1024L) {
                throw IllegalStateException("Selected file is empty or truncated (${formatBytes(copiedBytes)}).")
            }

            val pm = context.packageManager
            val archiveInfo = queryArchivePackageInfo(pm, tempApk.absolutePath)
                ?: throw IllegalStateException(
                    "Android PackageManager could not parse this file as a valid APK (corrupt download or incomplete ZIP)."
                )

            val archivePkg = archiveInfo.packageName ?: "unknown"
            val archiveVersionCode = extractVersionCode(archiveInfo)
            val archiveVersionName = archiveInfo.versionName ?: "unknown"
            val archiveAppInfo = archiveInfo.applicationInfo
            val archiveMinSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && archiveAppInfo != null) {
                archiveAppInfo.minSdkVersion
            } else {
                24
            }
            val archiveTargetSdk = archiveAppInfo?.targetSdkVersion ?: 0
            val archiveCerts = extractSigningFingerprints(archiveInfo).map { it.sha256 }
            val archiveAbis = extractApkNativeAbis(tempApk)

            val comparison = compareArchiveMetadata(
                fileName = displayName,
                archivePackageName = archivePkg,
                archiveVersionCode = archiveVersionCode,
                archiveVersionName = archiveVersionName,
                archiveMinSdk = archiveMinSdk,
                archiveTargetSdk = archiveTargetSdk,
                archiveCertSha256List = archiveCerts,
                archiveAbis = archiveAbis,
                installedPackageName = currentReport.packageName,
                installedVersionCode = currentReport.versionCode,
                installedCertSha256List = currentReport.signingFingerprints.map { it.sha256 },
                deviceSdkInt = currentReport.deviceSdkInt,
                deviceAbis = currentReport.deviceAbis
            )
            return currentReport.copy(targetApkComparison = comparison)
        } catch (e: Exception) {
            val failed = TargetApkComparison(
                fileName = displayName,
                packageName = "unreadable",
                versionCode = 0L,
                versionName = "-",
                minSdk = 0,
                targetSdk = 0,
                certSha256List = emptyList(),
                nativeAbisDetected = emptyList(),
                verdictSeverity = DiagnosticSeverity.BLOCKER,
                verdictSummary = "APK parse failure: ${e.localizedMessage ?: "Invalid or incomplete APK"}",
                blockerReasons = listOf(
                    "Android rejects corrupted, truncated, or unsigned/v1-only APKs on Android 11+ with 'App not installed'.",
                    "Re-download or rebuild the APK and verify it is non-zero and fully transferred."
                )
            )
            return currentReport.copy(targetApkComparison = failed)
        } finally {
            runCatching { if (tempApk.exists()) tempApk.delete() }
        }
    }

    internal fun compareArchiveMetadata(
        fileName: String,
        archivePackageName: String,
        archiveVersionCode: Long,
        archiveVersionName: String,
        archiveMinSdk: Int,
        archiveTargetSdk: Int,
        archiveCertSha256List: List<String>,
        archiveAbis: List<String>,
        installedPackageName: String,
        installedVersionCode: Long,
        installedCertSha256List: List<String>,
        deviceSdkInt: Int,
        deviceAbis: List<String>
    ): TargetApkComparison {
        val blockers = mutableListOf<String>()
        var severity = DiagnosticSeverity.PASS

        if (archiveCertSha256List.isEmpty()) {
            severity = DiagnosticSeverity.BLOCKER
            blockers.add("Target APK has no readable signing certificate (unsigned or corrupt APK signature).")
        }

        if (archiveMinSdk > deviceSdkInt) {
            severity = DiagnosticSeverity.BLOCKER
            blockers.add("Target APK requires minSdk $archiveMinSdk, but device runs Android API $deviceSdkInt.")
        }

        if (archiveAbis.isNotEmpty() && deviceAbis.isNotEmpty() && archiveAbis.none { it in deviceAbis }) {
            severity = DiagnosticSeverity.BLOCKER
            blockers.add(
                "ABI mismatch (INSTALL_FAILED_NO_MATCHING_ABIS): APK provides [${archiveAbis.joinToString(", ")}], " +
                    "device supports [${deviceAbis.joinToString(", ")}]."
            )
        }

        val samePackage = archivePackageName == installedPackageName
        if (samePackage) {
            if (archiveVersionCode in 1 until installedVersionCode) {
                severity = DiagnosticSeverity.BLOCKER
                blockers.add(
                    "Version downgrade (INSTALL_FAILED_VERSION_DOWNGRADE): APK versionCode $archiveVersionCode < " +
                        "installed $installedVersionCode."
                )
            }
            val certMatch = archiveCertSha256List.isNotEmpty() &&
                installedCertSha256List.isNotEmpty() &&
                archiveCertSha256List.any { it in installedCertSha256List }
            if (!certMatch && archiveCertSha256List.isNotEmpty() && installedCertSha256List.isNotEmpty()) {
                severity = DiagnosticSeverity.BLOCKER
                blockers.add(
                    "Signature mismatch (INSTALL_FAILED_UPDATE_INCOMPATIBLE): target APK certificate differs from " +
                        "the currently installed build. Uninstall ARIA from ALL device users/Work Profile first."
                )
            }
        } else if (severity == DiagnosticSeverity.PASS) {
            severity = DiagnosticSeverity.INFO
        }

        val summary = when {
            blockers.isNotEmpty() -> "${blockers.size} installation blocker(s) found for $archivePackageName."
            samePackage -> "Compatible update for $archivePackageName (certificates and ABIs match)."
            else -> "Different packageId ($archivePackageName); installs alongside without signature collision."
        }

        return TargetApkComparison(
            fileName = fileName,
            packageName = archivePackageName,
            versionCode = archiveVersionCode,
            versionName = archiveVersionName,
            minSdk = archiveMinSdk,
            targetSdk = archiveTargetSdk,
            certSha256List = archiveCertSha256List,
            nativeAbisDetected = archiveAbis,
            verdictSeverity = severity,
            verdictSummary = summary,
            blockerReasons = blockers
        )
    }

    internal fun evaluateSignatureCheck(
        fingerprints: List<SigningCertFingerprint>,
        isDebuggable: Boolean,
        hasMultipleSigners: Boolean,
        installerPkg: String?
    ): InstallBlockerCheck {
        if (fingerprints.isEmpty()) {
            return InstallBlockerCheck(
                id = "sig_check",
                title = "APK Signing Certificate",
                category = "Signature",
                severity = DiagnosticSeverity.WARN,
                summary = "Unable to read signing certificate from PackageManager.",
                detail = "System returned no signing certificates for this package.",
                remediation = "Rebuild with debugConfig or release signingConfig intact and verify via apksigner."
            )
        }
        val primary = fingerprints.first()
        val certType = if (primary.isDebugCertificate) "Android Debug Key" else "Custom / Release Key"
        val severity = when {
            hasMultipleSigners -> DiagnosticSeverity.INFO
            primary.isDebugCertificate && installerPkg == null -> DiagnosticSeverity.WARN
            else -> DiagnosticSeverity.PASS
        }
        val summary = buildString {
            append("$certType · SHA-256 ${primary.sha256.take(17)}…")
            if (isDebuggable) append(" (debuggable)")
        }
        val detail = buildString {
            append("Subject: ${primary.subjectDn}. ")
            append("Full SHA-256: ${primary.sha256}. ")
            if (primary.isDebugCertificate) {
                append(
                    "Note: Debug builds generated on different machines or GitHub Actions vs AI Studio use " +
                        "different debug.keystore keys unless the same keystore is shared."
                )
            }
        }
        val remediation = if (primary.isDebugCertificate) {
            "If switching between AI Studio APK, GitHub Release APK, and Android Studio local builds, uninstall ARIA " +
                "first (or pick the target .apk below to compare SHA-256 certificates)."
        } else {
            "Future updates must be signed with this same certificate SHA-256."
        }
        return InstallBlockerCheck(
            id = "sig_check",
            title = "APK Signing Certificate",
            category = "Signature",
            severity = severity,
            summary = summary,
            detail = detail,
            remediation = remediation
        )
    }

    internal fun evaluateStorageCheck(
        freeBytes: Long,
        totalBytes: Long,
        allocatableBytes: Long
    ): InstallBlockerCheck {
        val effectiveFree = maxOf(freeBytes, allocatableBytes)
        val freeLabel = formatBytes(freeBytes)
        val totalLabel = formatBytes(totalBytes)
        val severity = when {
            effectiveFree < STORAGE_BLOCKER_BYTES -> DiagnosticSeverity.BLOCKER
            effectiveFree < STORAGE_WARN_BYTES -> DiagnosticSeverity.WARN
            else -> DiagnosticSeverity.PASS
        }
        val summary = when (severity) {
            DiagnosticSeverity.BLOCKER -> "Critically low storage: $freeLabel free (install requires ~500 MB+)."
            DiagnosticSeverity.WARN -> "Tight storage headroom: $freeLabel free of $totalLabel."
            else -> "$freeLabel free of $totalLabel (sufficient for ~120 MB APK + ART dexopt)."
        }
        val detail = "Internal /data free: $freeLabel; StorageManager clearable cache: ${formatBytes(allocatableBytes)}."
        val remediation = if (severity == DiagnosticSeverity.PASS) {
            ""
        } else {
            "Free at least 800 MB (clear old downloads or unused onboard .litertlm models) before installing or updating."
        }
        return InstallBlockerCheck(
            id = "storage_check",
            title = "Internal Storage Headroom",
            category = "Storage",
            severity = severity,
            summary = summary,
            detail = detail,
            remediation = remediation
        )
    }

    internal fun evaluateConflictingPackagesCheck(
        ownPackage: String,
        siblingMatches: List<String>,
        authorityCollisions: List<String>
    ): InstallBlockerCheck {
        return when {
            authorityCollisions.isNotEmpty() -> InstallBlockerCheck(
                id = "conflict_pkg",
                title = "Conflicting Packages & Providers",
                category = "Packages",
                severity = DiagnosticSeverity.BLOCKER,
                summary = "Provider authority collision detected (${authorityCollisions.size}).",
                detail = authorityCollisions.joinToString("; "),
                remediation = "Uninstall the conflicting older package ID listed above before installing."
            )
            siblingMatches.isNotEmpty() -> InstallBlockerCheck(
                id = "conflict_pkg",
                title = "Conflicting Packages & Providers",
                category = "Packages",
                severity = DiagnosticSeverity.WARN,
                summary = "Found ${siblingMatches.size} older/sibling ARIA package(s) installed.",
                detail = "Active pkg=$ownPackage · Siblings: ${siblingMatches.joinToString(", ")}",
                remediation = "Older packages with a different applicationId do not conflict directly, but removing them avoids confusion."
            )
            else -> InstallBlockerCheck(
                id = "conflict_pkg",
                title = "Conflicting Packages & Providers",
                category = "Packages",
                severity = DiagnosticSeverity.PASS,
                summary = "No conflicting sibling packages or ContentProvider collisions found.",
                detail = "Scanned legacy IDs (${KNOWN_SIBLING_PACKAGES.joinToString(", ")}) alongside $ownPackage.",
                remediation = ""
            )
        }
    }

    internal fun evaluateProfileCheck(userProfileCount: Int): InstallBlockerCheck {
        return if (userProfileCount > 1) {
            InstallBlockerCheck(
                id = "profile_check",
                title = "Multi-User & Work Profile Check",
                category = "Profiles",
                severity = DiagnosticSeverity.WARN,
                summary = "$userProfileCount device user/work profiles detected.",
                detail = "Uninstalling an app from your primary launcher can still leave its signature registered in a Work Profile, Secure Folder, or guest user.",
                remediation = "Open Settings > Apps > All apps (and Work tab / Secure Folder) and choose 'Uninstall for all users' if an update fails."
            )
        } else {
            InstallBlockerCheck(
                id = "profile_check",
                title = "Multi-User & Work Profile Check",
                category = "Profiles",
                severity = DiagnosticSeverity.PASS,
                summary = "Single active user profile ($userProfileCount).",
                detail = "No secondary Work Profile or parallel user profile detected on this device.",
                remediation = ""
            )
        }
    }

    internal fun evaluateAbiCheck(
        deviceAbis: List<String>,
        apkBundledAbis: List<String>
    ): InstallBlockerCheck {
        val matches = if (apkBundledAbis.isEmpty()) deviceAbis else deviceAbis.filter { it in apkBundledAbis }
        val severity = when {
            deviceAbis.isEmpty() -> DiagnosticSeverity.WARN
            apkBundledAbis.isNotEmpty() && matches.isEmpty() -> DiagnosticSeverity.BLOCKER
            else -> DiagnosticSeverity.PASS
        }
        val summary = when (severity) {
            DiagnosticSeverity.BLOCKER -> "No compatible ABI! APK has [${apkBundledAbis.joinToString()}], device needs [${deviceAbis.joinToString()}]."
            DiagnosticSeverity.PASS -> "ABI match: ${matches.firstOrNull() ?: deviceAbis.firstOrNull() ?: "universal"}."
            else -> "Could not enumerate device ABIs."
        }
        return InstallBlockerCheck(
            id = "abi_check",
            title = "CPU Architecture (ABI) Compatibility",
            category = "Device & ABI",
            severity = severity,
            summary = summary,
            detail = "Device ABIs=[${deviceAbis.joinToString(", ")}] · APK native libs=[${apkBundledAbis.ifEmpty { listOf("none/universal") }.joinToString(", ")}].",
            remediation = if (severity == DiagnosticSeverity.BLOCKER) {
                if ("x86_64" in deviceAbis && "x86_64" !in apkBundledAbis) {
                    "x86_64 native libs are on standby to keep the Android APK light. Set aria.includeX86_64=true in gradle.properties and rebuild if targeting an x86_64 emulator."
                } else {
                    "32-bit-only armeabi-v7a devices cannot install an arm64-v8a APK; add armeabi-v7a only if needed and supported by native libs."
                }
            } else {
                ""
            }
        )
    }

    private fun evaluateSdkCheck(deviceSdk: Int, minSdk: Int, targetSdk: Int): InstallBlockerCheck {
        val ok = deviceSdk >= minSdk
        return InstallBlockerCheck(
            id = "sdk_check",
            title = "Android OS Version (SDK) Check",
            category = "Device & ABI",
            severity = if (ok) DiagnosticSeverity.PASS else DiagnosticSeverity.BLOCKER,
            summary = if (ok) "Android API $deviceSdk meets minSdk $minSdk (targetSdk $targetSdk)." else "Device API $deviceSdk < minSdk $minSdk.",
            detail = "Device Build.VERSION.RELEASE=${Build.VERSION.RELEASE} (API $deviceSdk). App minSdk=$minSdk, targetSdk=$targetSdk.",
            remediation = if (ok) "" else "Device OS is older than the APK's minimum supported Android version."
        )
    }

    private fun evaluateInstallerAndPlayProtectCheck(
        installerPkg: String?,
        playStoreInstalled: Boolean,
        isDebuggable: Boolean
    ): InstallBlockerCheck {
        val isSideload = installerPkg == null ||
            installerPkg.contains("packageinstaller", ignoreCase = true) ||
            installerPkg == "com.android.shell"
        val severity = if (playStoreInstalled && (isSideload || isDebuggable)) {
            DiagnosticSeverity.INFO
        } else {
            DiagnosticSeverity.PASS
        }
        val summary = when {
            installerPkg == null -> "Installed directly / sideloaded (installer unknown)."
            else -> "Installed via $installerPkg."
        }
        val detail = buildString {
            append("Play Store / Play Protect host present=$playStoreInstalled. ")
            if (isSideload || isDebuggable) {
                append(
                    "Note: On Android 13–16, Google Play Protect or disabled 'Install unknown apps' on your " +
                        "browser/Files app can silently abort sideloads with 'App not installed'."
                )
            }
        }
        val remediation = if (playStoreInstalled) {
            "When sideloading a new APK outside Play Store, confirm 'Install unknown apps' is allowed for your Files/Browser app and allow/temporarily pause Play Protect if it flags an unsigned/debug build."
        } else {
            ""
        }
        return InstallBlockerCheck(
            id = "installer_check",
            title = "Installer & Play Protect Readiness",
            category = "Installer",
            severity = severity,
            summary = summary,
            detail = detail,
            remediation = remediation
        )
    }

    private fun readAllocatableCacheBytes(context: Context): Long {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return 0L
        return runCatching {
            val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager ?: return@runCatching 0L
            val uuid = sm.getUuidForPath(context.filesDir)
            sm.getAllocatableBytes(uuid)
        }.getOrDefault(0L)
    }

    private fun querySelfPackageInfo(pm: PackageManager, pkg: String): PackageInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    pkg,
                    PackageManager.PackageInfoFlags.of(
                        (PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_PROVIDERS).toLong()
                    )
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_PROVIDERS)
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES or PackageManager.GET_PROVIDERS)
            }
        }.getOrNull()
    }

    private fun queryOtherPackageInfo(pm: PackageManager, pkg: String): PackageInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    pkg,
                    PackageManager.PackageInfoFlags.of(
                        (PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_PROVIDERS).toLong()
                    )
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_PROVIDERS)
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES or PackageManager.GET_PROVIDERS)
            }
        }.getOrNull()
    }

    private fun queryArchivePackageInfo(pm: PackageManager, apkPath: String): PackageInfo? {
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apkPath,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
            }
            info?.applicationInfo?.apply {
                sourceDir = apkPath
                publicSourceDir = apkPath
            }
            info
        }.getOrNull()
    }

    private fun isPackageVisible(pm: PackageManager, pkg: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }
            true
        }.getOrDefault(false)
    }

    private fun readInstallerPackage(pm: PackageManager, pkg: String): String? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(pkg).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(pkg)
            }
        }.getOrNull()
    }

    private fun extractVersionCode(pkgInfo: PackageInfo?): Long {
        if (pkgInfo == null) return 0L
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.versionCode.toLong()
        }
    }

    private fun extractSigningFingerprints(pkgInfo: PackageInfo?): List<SigningCertFingerprint> {
        if (pkgInfo == null) return emptyList()
        val rawSignatures: Array<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo ?: return emptyList()
            if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.signatures
        } ?: return emptyList()

        val certFactory = CertificateFactory.getInstance("X.509")
        return rawSignatures.map { sig ->
            val bytes = sig.toByteArray()
            val sha256 = digestHex(bytes, "SHA-256")
            val sha1 = digestHex(bytes, "SHA-1")
            val x509 = runCatching {
                certFactory.generateCertificate(ByteArrayInputStream(bytes)) as? X509Certificate
            }.getOrNull()
            val subject = x509?.subjectX500Principal?.name ?: "Unknown"
            val issuer = x509?.issuerX500Principal?.name ?: "Unknown"
            val isDebug = subject.contains("Android Debug", ignoreCase = true) ||
                issuer.contains("Android Debug", ignoreCase = true)
            SigningCertFingerprint(
                sha256 = sha256,
                sha1 = sha1,
                subjectDn = subject,
                issuerDn = issuer,
                isDebugCertificate = isDebug
            )
        }
    }

    private fun extractApkNativeAbis(apkFile: File): List<String> {
        return runCatching {
            ZipFile(apkFile).use { zip ->
                val abis = linkedSetOf<String>()
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val name = entries.nextElement().name
                    if (name.startsWith("lib/")) {
                        val parts = name.split('/')
                        if (parts.size >= 3 && parts[1].isNotBlank()) {
                            abis.add(parts[1])
                        }
                    }
                }
                abis.toList()
            }
        }.getOrDefault(emptyList())
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "selected.apk"
    }

    internal fun digestHex(bytes: ByteArray, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm).digest(bytes)
        return digest.joinToString(":") { b -> "%02X".format(b) }
    }

    internal fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }
}
