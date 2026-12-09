package com.personal.githubapkbuilder.domain

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

data class ProjectFile(
    val path: String,
    val content: String
)

object ZipPrePatcher {

    suspend fun extractBaseZipFiles(context: Context, zipUri: Uri): Result<List<ProjectFile>> =
        withContext(Dispatchers.IO) {
            try {
                val allowedExtensions = setOf(
                    "kt", "kts", "xml", "properties", "pro", "yml", "yaml", "json", "md", "gradle"
                )
                val extracted = mutableListOf<ProjectFile>()
                context.contentResolver.openInputStream(zipUri)?.use { inputStream ->
                    ZipInputStream(inputStream).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory) {
                                val normalized = entry.name.trimStart('/')
                                val ext = normalized.substringAfterLast('.', "").lowercase()
                                if (ext in allowedExtensions) {
                                    val baos = ByteArrayOutputStream()
                                    zis.copyTo(baos)
                                    extracted.add(
                                        ProjectFile(
                                            path = normalized,
                                            content = baos.toString(Charsets.UTF_8.name())
                                        )
                                    )
                                }
                            }
                            entry = zis.nextEntry
                        }
                    }
                } ?: return@withContext Result.failure(IllegalArgumentException("No se pudo abrir el ZIP base"))

                Result.success(stripCommonRootFolder(extracted))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun stripCommonRootFolder(files: List<ProjectFile>): List<ProjectFile> {
        if (files.isEmpty()) return files
        val firstSegments = files.mapNotNull { it.path.substringBefore('/', "").takeIf { s -> s.isNotEmpty() } }.toSet()
        if (firstSegments.size == 1) {
            val prefix = "${firstSegments.first()}/"
            if (files.all { it.path.startsWith(prefix) }) {
                return files.map { it.copy(path = it.path.removePrefix(prefix)) }
            }
        }
        return files
    }

    fun patchAndValidate(
        rawFiles: List<ProjectFile>,
        uniqueSuffix: String
    ): Result<List<ProjectFile>> {
        val fileMap = linkedMapOf<String, String>()
        for (f in rawFiles) {
            val cleanPath = f.path.trimStart('/')
            if (cleanPath.isNotBlank()) {
                fileMap[cleanPath] = f.content
            }
        }

        val appGradleKey = fileMap.keys.firstOrNull { it.endsWith("app/build.gradle.kts") }
            ?: return Result.failure(IllegalStateException("El proyecto generado no contiene app/build.gradle.kts"))

        var appGradle = fileMap[appGradleKey]!!
        appGradle = appGradle
            .replace("compileSdkVersion(", "compileSdk = ")
            .replace("targetSdkVersion(", "targetSdk = ")
            .replace("minSdkVersion(", "minSdk = ")

        val appIdRegex = Regex("""applicationId\s*=\s*["']([^"']+)["']""")
        appGradle = if (appIdRegex.containsMatchIn(appGradle)) {
            appGradle.replace(appIdRegex) { match ->
                val baseId = match.groupValues[1].substringBefore(".build")
                """applicationId = "$baseId.build$uniqueSuffix""""
            }
        } else {
            appGradle.replace(
                "defaultConfig {",
                "defaultConfig {\n        applicationId = \"com.personal.aibuild.build$uniqueSuffix\""
            )
        }
        fileMap[appGradleKey] = appGradle

        val manifestKey = fileMap.keys.firstOrNull { it.endsWith("app/src/main/AndroidManifest.xml") }
            ?: return Result.failure(IllegalStateException("El proyecto generado no contiene AndroidManifest.xml"))

        var manifest = fileMap[manifestKey]!!
        manifest = manifest.replace(
            Regex("""android:authorities=["'][^"']+["']"""),
            """android:authorities="${'$'}{applicationId}.provider""""
        )
        fileMap[manifestKey] = manifest

        val stringsKey = "app/src/main/res/values/strings.xml"
        if (!fileMap.containsKey(stringsKey)) {
            fileMap[stringsKey] = """
                <?xml version="1.0" encoding="utf-8"?>
                <resources>
                    <string name="app_name">AI App $uniqueSuffix</string>
                </resources>
            """.trimIndent()
        }

        val bgIconKey = "app/src/main/res/drawable/ic_launcher_background.xml"
        if (!fileMap.containsKey(bgIconKey)) {
            fileMap[bgIconKey] = """
                <?xml version="1.0" encoding="utf-8"?>
                <vector xmlns:android="http://android.com"
                    android:width="108dp"
                    android:height="108dp"
                    android:viewportWidth="108"
                    android:viewportHeight="108">
                    <path android:fillColor="#0D1117" android:pathData="M0,0h108v108h-108z" />
                </vector>
            """.trimIndent()
        }

        val fgIconKey = "app/src/main/res/drawable/ic_launcher_foreground.xml"
        if (!fileMap.containsKey(fgIconKey)) {
            fileMap[fgIconKey] = """
                <?xml version="1.0" encoding="utf-8"?>
                <vector xmlns:android="http://android.com"
                    android:width="108dp"
                    android:height="108dp"
                    android:viewportWidth="108"
                    android:viewportHeight="108">
                    <path android:fillColor="#10B981" android:pathData="M54,28 L76,68 L32,68 Z" />
                </vector>
            """.trimIndent()
        }

        val anydpiKey = "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml"
        val adaptiveIconXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <adaptive-icon xmlns:android="http://android.com">
                <background android:drawable="@drawable/ic_launcher_background" />
                <foreground android:drawable="@drawable/ic_launcher_foreground" />
            </adaptive-icon>
        """.trimIndent()

        if (!fileMap.containsKey(anydpiKey)) {
            fileMap[anydpiKey] = adaptiveIconXml
        }
        val anydpiRoundKey = "app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml"
        if (!fileMap.containsKey(anydpiRoundKey)) {
            fileMap[anydpiRoundKey] = adaptiveIconXml
        }

        if (!fileMap.containsKey("gradle.properties")) {
            fileMap["gradle.properties"] = """
                org.gradle.jvmargs=-Xmx3072m -Dfile.encoding=UTF-8
                android.useAndroidX=true
                kotlin.code.style=official
            """.trimIndent()
        }

        val workflowKey = ".github/workflows/build_apk.yml"
        if (!fileMap.containsKey(workflowKey)) {
            fileMap[workflowKey] = defaultCiWorkflow()
        }

        return Result.success(fileMap.map { ProjectFile(it.key, it.value) })
    }

    fun defaultCiWorkflow(): String = """
        name: Build Android APK
        on:
          push:
            branches: [ "main", "master" ]
          workflow_dispatch:
        jobs:
          build:
            runs-on: ubuntu-latest
            steps:
              - uses: actions/checkout@v4
              - name: Set up JDK 21
                uses: actions/setup-java@v4
                with:
                  java-version: '21'
                  distribution: 'temurin'
              - name: Setup Gradle
                uses: gradle/actions/setup-gradle@v4
              - name: Generate debug.keystore if missing
                run: |
                  mkdir -p app
                  if [ ! -f "app/debug.keystore" ]; then
                    keytool -genkeypair -v -keystore app/debug.keystore -storepass android \
                      -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 \
                      -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
                  fi
              - name: Build Debug APK
                run: |
                  if [ -f "./gradlew" ]; then chmod +x ./gradlew && ./gradlew assembleDebug; else gradle assembleDebug; fi
              - name: Upload APK Artifact
                uses: actions/upload-artifact@v4
                with:
                  name: app-debug-apk
                  path: app/build/outputs/apk/debug/*.apk
    """.trimIndent()
}
