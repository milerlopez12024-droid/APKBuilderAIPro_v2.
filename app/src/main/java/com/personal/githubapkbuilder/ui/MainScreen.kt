package com.personal.githubapkbuilder.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.githubapkbuilder.data.AiProvider
import com.personal.githubapkbuilder.data.SecurePrefs
import com.personal.githubapkbuilder.domain.ApkInstaller
import com.personal.githubapkbuilder.domain.ProjectFile
import com.personal.githubapkbuilder.domain.ZipPrePatcher
import com.personal.githubapkbuilder.network.AiClient
import com.personal.githubapkbuilder.network.GitHubApiClient
import com.personal.githubapkbuilder.network.GitHubRepoInfo
import com.personal.githubapkbuilder.ui.theme.EmeraldAccent
import com.personal.githubapkbuilder.ui.theme.GhDanger
import com.personal.githubapkbuilder.ui.theme.GhDarkBackground
import com.personal.githubapkbuilder.ui.theme.GhDarkBorder
import com.personal.githubapkbuilder.ui.theme.GhDarkSurface
import com.personal.githubapkbuilder.ui.theme.GhTextMuted
import com.personal.githubapkbuilder.ui.theme.GhTextPrimary
import com.personal.githubapkbuilder.ui.theme.GhWarning
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { SecurePrefs(context) }
    val aiClient = remember { AiClient() }

    var showCredentialsModal by remember { mutableStateOf(prefs.githubToken.isBlank()) }
    var githubToken by remember { mutableStateOf(prefs.githubToken) }
    var githubOwner by remember { mutableStateOf(prefs.githubOwner) }
    var selectedProvider by remember { mutableStateOf(prefs.selectedProvider) }
    var geminiKey by remember { mutableStateOf(prefs.geminiKey) }
    var openAiKey by remember { mutableStateOf(prefs.openAiKey) }
    var groqKey by remember { mutableStateOf(prefs.groqKey) }

    var repos by remember { mutableStateOf<List<GitHubRepoInfo>>(emptyList()) }
    var selectedRepo by remember { mutableStateOf<GitHubRepoInfo?>(null) }
    var newRepoName by remember { mutableStateOf("ai-android-app-${System.currentTimeMillis() % 1000}") }
    var createNewRepoMode by remember { mutableStateOf(true) }

    var prompt by remember { mutableStateOf("") }
    var baseZipName by remember { mutableStateOf<String?>(null) }
    var baseZipFiles by remember { mutableStateOf<List<ProjectFile>>(emptyList()) }

    var isRunning by remember { mutableStateOf(false) }
    var pipelineStage by remember { mutableStateOf("Listo para compilar") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var builtApkFile by remember { mutableStateOf<File?>(null) }

    val zipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val res = ZipPrePatcher.extractBaseZipFiles(context, uri)
                res.onSuccess { files ->
                    baseZipFiles = files
                    baseZipName = "ZIP cargado (${files.size} archivos fuente)"
                    errorText = null
                }.onFailure {
                    errorText = "Error leyendo ZIP base: ${it.message}"
                }
            }
        }
    }

    LaunchedEffect(githubToken) {
        if (githubToken.isNotBlank()) {
            val gh = GitHubApiClient(githubToken)
            gh.listUserRepos().onSuccess { list ->
                repos = list
                if (selectedRepo == null && list.isNotEmpty()) {
                    selectedRepo = list.first()
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(GhDarkBackground),
        containerColor = GhDarkBackground,
        topBar = {
            Surface(color = GhDarkSurface, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Build,
                                contentDescription = null,
                                tint = EmeraldAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "APK Builder AI Pro",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = GhTextPrimary
                            )
                        }
                        Text(
                            text = if (githubOwner.isNotBlank()) "@$githubOwner • v2 Isolated" else "Sin credenciales configuradas",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = if (githubOwner.isNotBlank()) EmeraldAccent else GhWarning
                        )
                    }

                    OutlinedButton(
                        onClick = { showCredentialsModal = true },
                        border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Keys & PAT", color = GhTextPrimary, fontSize = 12.sp)
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = GhDarkSurface),
                    border = BorderStroke(1.dp, GhDarkBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("1. Motor de IA Generativa", fontWeight = FontWeight.SemiBold, color = GhTextPrimary, fontSize = 14.sp)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AiProvider.entries.forEach { provider ->
                                FilterChip(
                                    selected = selectedProvider == provider,
                                    onClick = {
                                        selectedProvider = provider
                                        prefs.selectedProvider = provider
                                    },
                                    label = { Text(provider.displayName, fontSize = 12.sp) }
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        OutlinedTextField(
                            value = prompt,
                            onValueChange = { prompt = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp),
                            label = { Text("Prompt de la App Android (Kotlin + Compose)") },
                            placeholder = {
                                Text("Ej: Crea una calculadora científica con tema oscuro, historial y gráficas de funciones...")
                            }
                        )

                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            OutlinedButton(
                                onClick = { zipPickerLauncher.launch(arrayOf("application/zip")) }
                            ) {
                                Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(baseZipName ?: "Adjuntar ZIP base (opcional)", fontSize = 12.sp)
                            }
                            if (baseZipFiles.isNotEmpty()) {
                                IconButton(onClick = {
                                    baseZipFiles = emptyList()
                                    baseZipName = null
                                }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Quitar ZIP", tint = GhDanger)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = GhDarkSurface),
                    border = BorderStroke(1.dp, GhDarkBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("2. Repositorio Destino en GitHub", fontWeight = FontWeight.SemiBold, color = GhTextPrimary, fontSize = 14.sp)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = createNewRepoMode,
                                onClick = { createNewRepoMode = true },
                                label = { Text("Crear Repo Nuevo") },
                                leadingIcon = { Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                            FilterChip(
                                selected = !createNewRepoMode,
                                onClick = { createNewRepoMode = false },
                                label = { Text("Usar Existente (${repos.size})") }
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        if (createNewRepoMode) {
                            OutlinedTextField(
                                value = newRepoName,
                                onValueChange = { newRepoName = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Nombre del nuevo repositorio privado") },
                                singleLine = true
                            )
                        } else {
                            var expanded by remember { mutableStateOf(false) }
                            ExposedDropdownMenuBox(
                                expanded = expanded,
                                onExpandedChange = { expanded = !expanded }
                            ) {
                                OutlinedTextField(
                                    value = selectedRepo?.fullName ?: "Selecciona un repositorio",
                                    onValueChange = {},
                                    readOnly = true,
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                                    modifier = Modifier
                                        .menuAnchor()
                                        .fillMaxWidth()
                                )
                                ExposedDropdownMenu(
                                    expanded = expanded,
                                    onDismissRequest = { expanded = false }
                                ) {
                                    repos.forEach { repo ->
                                        DropdownMenuItem(
                                            text = { Text(repo.fullName) },
                                            onClick = {
                                                selectedRepo = repo
                                                expanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        scope.launch {
                            isRunning = true
                            errorText = null
                            builtApkFile = null

                            val ghClient = GitHubApiClient(prefs.githubToken)
                            val owner = prefs.githubOwner.ifBlank {
                                ghClient.validateTokenAndGetUser().getOrElse {
                                    errorText = it.message
                                    isRunning = false
                                    return@launch
                                }.also { prefs.githubOwner = it; githubOwner = it }
                            }

                            pipelineStage = "1/4 Generando proyecto Kotlin + Compose con ${selectedProvider.displayName}..."
                            val (appName, projectFiles) = aiClient.generateOrPatchProject(
                                provider = selectedProvider,
                                apiKey = prefs.getActiveAiKey(),
                                prompt = prompt,
                                baseZipFiles = baseZipFiles
                            ).getOrElse {
                                errorText = it.message
                                isRunning = false
                                return@launch
                            }

                            pipelineStage = "2/4 Preparando repositorio en GitHub..."
                            val targetRepo = if (createNewRepoMode) {
                                ghClient.createRepository(newRepoName, isPrivate = true).getOrElse {
                                    errorText = it.message
                                    isRunning = false
                                    return@launch
                                }
                            } else {
                                selectedRepo ?: run {
                                    errorText = "Selecciona un repositorio existente"
                                    isRunning = false
                                    return@launch
                                }
                            }

                            pipelineStage = "3/4 Subiendo ${projectFiles.size} archivos en commit único (Git Trees API)..."
                            val commitSha = ghClient.pushAllFilesAtomicCommit(
                                owner = owner,
                                repo = targetRepo.name,
                                branch = targetRepo.defaultBranch,
                                files = projectFiles,
                                commitMessage = "feat($appName): build via APK Builder AI Pro"
                            ).getOrElse {
                                errorText = it.message
                                isRunning = false
                                return@launch
                            }

                            pipelineStage = "4/4 GitHub Actions: iniciando compilación..."
                            val apkFile = ghClient.monitorBuildAndDownloadApk(
                                context = context,
                                owner = owner,
                                repo = targetRepo.name,
                                commitSha = commitSha
                            ) { status, sec ->
                                pipelineStage = "4/4 GitHub Actions: $status (${sec}s)"
                            }.getOrElse {
                                errorText = it.message
                                isRunning = false
                                return@launch
                            }

                            builtApkFile = apkFile
                            pipelineStage = "¡APK compilado y descargado (${apkFile.length() / 1024} KB)!"
                            isRunning = false
                        }
                    },
                    enabled = !isRunning && prompt.isNotBlank() && prefs.githubToken.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = GhDarkBackground)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isRunning) "EJECUTANDO PIPELINE CI/CD..." else "GENERAR Y COMPILAR APK",
                        color = GhDarkBackground,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = GhDarkSurface),
                    border = BorderStroke(1.dp, GhDarkBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (errorText != null) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = if (errorText != null) GhDanger else EmeraldAccent
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Estado del Pipeline", fontWeight = FontWeight.Bold, color = GhTextPrimary)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = errorText ?: pipelineStage,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = if (errorText != null) GhDanger else EmeraldAccent
                        )

                        if (isRunning) {
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = EmeraldAccent
                            )
                        }

                        builtApkFile?.let { apk ->
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    ApkInstaller.installApk(context, apk).onFailure {
                                        errorText = it.message
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent)
                            ) {
                                Icon(Icons.Rounded.InstallMobile, contentDescription = null, tint = GhDarkBackground)
                                Spacer(Modifier.width(8.dp))
                                Text("INSTALAR APK EN ESTE DISPOSITIVO", color = GhDarkBackground, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCredentialsModal) {
        CredentialsModal(
            initialPat = githubToken,
            initialGemini = geminiKey,
            initialOpenAi = openAiKey,
            initialGroq = groqKey,
            onDismiss = { showCredentialsModal = false },
            onSaveAndValidate = { pat, gem, oai, grq ->
                prefs.githubToken = pat
                prefs.geminiKey = gem
                prefs.openAiKey = oai
                prefs.groqKey = grq
                githubToken = pat
                geminiKey = gem
                openAiKey = oai
                groqKey = grq
            },
            onValidatedOwner = { owner ->
                prefs.githubOwner = owner
                githubOwner = owner
            }
        )
    }
}

@Composable
private fun CredentialsModal(
    initialPat: String,
    initialGemini: String,
    initialOpenAi: String,
    initialGroq: String,
    onDismiss: () -> Unit,
    onSaveAndValidate: (String, String, String, String) -> Unit,
    onValidatedOwner: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var pat by remember { mutableStateOf(initialPat) }
    var gemini by remember { mutableStateOf(initialGemini) }
    var openAi by remember { mutableStateOf(initialOpenAi) }
    var groq by remember { mutableStateOf(initialGroq) }
    var validationMsg by remember { mutableStateOf<String?>(null) }
    var isValidating by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GhDarkSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = EmeraldAccent)
                Spacer(Modifier.width(8.dp))
                Text("Bóveda Cifrada (AES-256)", color = GhTextPrimary, fontSize = 18.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Tus tokens se guardan localmente en EncryptedSharedPreferences.",
                    fontSize = 12.sp,
                    color = GhTextMuted
                )
                OutlinedTextField(
                    value = pat,
                    onValueChange = { pat = it },
                    label = { Text("GitHub PAT (scopes: repo, workflow)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = gemini,
                    onValueChange = { gemini = it },
                    label = { Text("Gemini API Key") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = openAi,
                    onValueChange = { openAi = it },
                    label = { Text("OpenAI API Key (opcional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = groq,
                    onValueChange = { groq = it },
                    label = { Text("Groq API Key (opcional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (isValidating) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = EmeraldAccent)
                }
                validationMsg?.let {
                    Text(it, fontSize = 12.sp, color = EmeraldAccent, fontFamily = FontFamily.Monospace)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    scope.launch {
                        isValidating = true
                        onSaveAndValidate(pat, gemini, openAi, groq)
                        val res = GitHubApiClient(pat).validateTokenAndGetUser()
                        isValidating = false
                        res.onSuccess { user ->
                            onValidatedOwner(user)
                            validationMsg = "✓ Validado como @$user"
                            onDismiss()
                        }.onFailure { err ->
                            validationMsg = "✗ ${err.message}"
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = GhDarkBackground, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Validar y Guardar", color = GhDarkBackground, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = GhTextMuted)
            }
        }
    )
}
