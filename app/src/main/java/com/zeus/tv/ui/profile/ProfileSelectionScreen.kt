package com.zeus.tv.ui.profile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.border
import androidx.compose.runtime.*
import android.content.SharedPreferences
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeus.tv.R
import com.zeus.tv.models.Profile
import com.zeus.tv.repository.ZeusRepository
import com.zeus.tv.ui.catalog.ProfileCatalogScreen
import com.zeus.tv.update.UpdateInfo
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

@Composable
fun ProfileSelectionScreen(
    repository: ZeusRepository,
    preferences: SharedPreferences,
    userAgent: String,
    onUserAgentChanged: (String) -> Unit,
    onAppearanceChanged: (Boolean) -> Unit,
    availableUpdate: UpdateInfo? = null
) {
    val profilesState by repository.getAllProfiles().collectAsState(initial = null)
    val profiles = profilesState.orEmpty()
    val coroutineScope = rememberCoroutineScope()
    var showAddProfileDialog by rememberSaveable { mutableStateOf(false) }
    var openedProfile by remember { mutableStateOf<Profile?>(null) }
    var hasAutoLaunched by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(profilesState) {
        val loadedProfiles = profilesState ?: return@LaunchedEffect
        if (!hasAutoLaunched && loadedProfiles.isNotEmpty() && openedProfile == null) {
            val activeProfile = loadedProfiles.firstOrNull { it.isActive } ?: loadedProfiles.firstOrNull()
            if (activeProfile != null) {
                hasAutoLaunched = true
                repository.setActiveProfile(activeProfile.id)
                openedProfile = activeProfile
            }
        }
    }

    val context = LocalContext.current
    var showExitConfirmation by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = openedProfile == null && !showAddProfileDialog) {
        showExitConfirmation = true
    }

    if (showExitConfirmation) {
        AlertDialog(
            onDismissRequest = { showExitConfirmation = false },
            title = { Text("Salir de Zeus TV") },
            text = { Text("¿Estás seguro de que deseas salir de la aplicación?") },
            confirmButton = {
                TextButton(onClick = {
                    (context as? android.app.Activity)?.finish()
                }) {
                    Text("Salir")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirmation = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    val profile = openedProfile
    if (profile != null) {
        ProfileCatalogScreen(
            profile = profile,
            repository = repository,
            preferences = preferences,
            userAgent = userAgent,
            onBack = { openedProfile = null },
            onUserAgentChanged = onUserAgentChanged,
            onAppearanceChanged = onAppearanceChanged,
            onProfileUpdated = { openedProfile = it },
            availableUpdate = availableUpdate
        )
    } else if (profilesState == null) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {}
    } else {
        Box(modifier = Modifier.fillMaxSize()) {
            ProfileSelectionContent(
                profiles = profiles,
                onAddProfile = { showAddProfileDialog = true },
                onSelectProfile = { selectedProfile ->
                    coroutineScope.launch {
                        repository.setActiveProfile(selectedProfile.id)
                        openedProfile = selectedProfile
                    }
                }
            )

            if (showAddProfileDialog) {
                AddProfileDialog(
                    onDismiss = { showAddProfileDialog = false },
                    onSave = { name, serverUrl, username, password, isXtream ->
                        coroutineScope.launch {
                            repository.saveProfile(
                                Profile(
                                    name = name.trim(),
                                    username = username.trim(),
                                    password = password,
                                    serverUrl = serverUrl.trim(),
                                    providerId = if (isXtream) "xtream" else null,
                                    isActive = profiles.isEmpty()
                                )
                            )
                        }
                        showAddProfileDialog = false
                    }
                )
            }
        }
    }
}

@Composable
private fun ProfileSelectionContent(
    profiles: List<Profile>,
    onAddProfile: () -> Unit,
    onSelectProfile: (Profile) -> Unit
) {
    val context = LocalContext.current
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = R.drawable.banner),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.08f,
                modifier = Modifier.fillMaxSize()
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 48.dp, vertical = 36.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.banner),
                    contentDescription = stringResource(id = R.string.app_name),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .height(72.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = if (profiles.isEmpty()) "Empieza creando tu perfil" else "¿Quién está viendo?",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (profiles.isEmpty()) {
                        "Añade una lista M3U o conecta tu cuenta de Xtream Codes."
                    } else {
                        "Selecciona un perfil para abrir su catálogo de canales."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(20.dp))

                if (profiles.isEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = Color.Transparent
                        ),
                        elevation = CardDefaults.cardElevation(0.dp)
                    ) {
                        Column(modifier = Modifier.padding(28.dp)) {
                            Text(
                                text = "Todavía no hay perfiles",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Guarda los datos de tu servicio IPTV para que aparezca aquí.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            AddProfileButton(onClick = onAddProfile)
                        }
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        items(profiles, key = { it.id }) { profile ->
                            ProfileCard(profile = profile, onClick = { onSelectProfile(profile) })
                        }
                        item {
                            AddProfileCard(onClick = onAddProfile)
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "El perfil activo queda guardado para la próxima vez.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Zeus TV® 2026 · versión ${appVersion(context)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Zeus TV es un reproductor y no aloja ni distribuye canales, películas o series. " +
                        "El usuario debe contar con autorización para acceder al contenido y cumplir las leyes " +
                        "y condiciones aplicables de su proveedor.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun appVersion(context: android.content.Context): String =
    try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "Desconocida"
    } catch (_: Exception) {
        "Desconocida"
    }

@Composable
private fun ProfileCard(profile: Profile, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .width(220.dp)
            .height(190.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (profile.isActive) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(22.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                modifier = Modifier
                    .width(58.dp)
                    .height(58.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = profile.name.firstOrNull()?.uppercase() ?: "Z",
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
            }
            Column {
                Text(
                    text = profile.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (profile.isActive) "ACTIVO" else if (profile.isM3U) "M3U" else "XTREAM CODES",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun AddProfileCard(onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .width(220.dp)
            .height(190.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "+",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Agregar perfil",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun AddProfileButton(onClick: () -> Unit) {
    Button(onClick = onClick) {
        Text("+ Agregar perfil")
    }
}

/**
 * Diálogo para agregar un nuevo perfil con soporte de teclado completo.
 * Diseñado para funcionar correctamente en Android TV con control remoto.
 */
@Composable
private fun AddProfileDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Boolean) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var serverUrl by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var isXtream by rememberSaveable { mutableStateOf(true) }

    val nameFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        // Pequeña demora para asegurar que el foco se solicite después de que el diálogo se renderice
        delay(100)
        nameFocusRequester.requestFocus()
    }

    val validUrl = serverUrl.startsWith("http://", ignoreCase = true) ||
        serverUrl.startsWith("https://", ignoreCase = true)
    val canSave = name.isNotBlank() && validUrl &&
        (!isXtream || (username.isNotBlank() && password.isNotBlank()))

    AlertDialog(
        onDismissRequest = { /* No hacer nada al tocar fuera */ },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(name, serverUrl, username, password, isXtream)
                    onDismiss()
                },
                modifier = Modifier.semantics { if (!canSave) disabled() },
                enabled = canSave,
                colors = ButtonDefaults.textButtonColors(
                    containerColor = if (canSave) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
                )
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = { onDismiss() }) {
                Text("Cancelar")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    XtreamToggleChip(
                        selected = isXtream,
                        onClick = { isXtream = true }
                    )
                    M3UToggleChip(
                        selected = !isXtream,
                        onClick = { isXtream = false }
                    )
                }

                // Campo Nombre
                ProfileTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Nombre",
                    modifier = Modifier.focusRequester(nameFocusRequester)
                )

                // Campo URL del servidor/M3U
                ProfileTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = if (isXtream) "URL del servidor" else "URL M3U"
                )

                if (isXtream) {
                    // Campo Usuario
                    ProfileTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = "Usuario"
                    )

                    // Campo Contraseña
                    ProfileTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = "Contraseña",
                        isPassword = true
                    )
                }
            }
        },
        title = {
            Text("Nuevo perfil")
        }
    )
}

@Composable
private fun XtreamToggleChip(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text("Xtream Codes") },
        modifier = modifier,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            containerColor = MaterialTheme.colorScheme.surface,
            labelColor = MaterialTheme.colorScheme.onSurface
        )
    )
}

@Composable
private fun M3UToggleChip(
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text("Lista M3U") },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            containerColor = MaterialTheme.colorScheme.surface,
            labelColor = MaterialTheme.colorScheme.onSurface
        )
    )
}

@Composable
private fun ProfileTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isPassword: Boolean = false,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true
) {
    var isPasswordVisible by rememberSaveable { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }
    var isToggleFocused by remember { mutableStateOf(false) }
    val toggleFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    val borderModifier = if (isFocused) {
        Modifier.border(2.5.dp, Color(0xFF38BDF8), RoundedCornerShape(12.dp))
    } else {
        Modifier
    }

    val toggleBorderModifier = if (isToggleFocused) {
        Modifier.border(1.5.dp, Color(0xFF38BDF8), RoundedCornerShape(8.dp))
    } else {
        Modifier
    }

    val transformation = if (isPassword && !isPasswordVisible) {
        PasswordVisualTransformation()
    } else {
        VisualTransformation.None
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        visualTransformation = transformation,
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (isPassword) KeyboardType.Password else KeyboardType.Text,
            imeAction = ImeAction.Next
        ),
        trailingIcon = if (isPassword) {
            {
                TextButton(
                    onClick = { isPasswordVisible = !isPasswordVisible },
                    modifier = Modifier
                        .focusRequester(toggleFocusRequester)
                        .onFocusChanged { isToggleFocused = it.isFocused }
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) {
                                return@onPreviewKeyEvent false
                            }
                            when (event.key) {
                                Key.DirectionCenter, Key.Enter -> {
                                    isPasswordVisible = !isPasswordVisible
                                    true
                                }
                                Key.DirectionLeft -> {
                                    focusManager.moveFocus(FocusDirection.Left)
                                    true
                                }
                                Key.Back -> {
                                    focusManager.moveFocus(FocusDirection.Left)
                                    true
                                }
                                else -> false
                            }
                        }
                        .then(toggleBorderModifier),
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text(
                        text = if (isPasswordVisible) "Ocultar" else "Mostrar",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        } else null,
        modifier = modifier
            .fillMaxWidth()
            .onPreviewKeyEvent { event ->
                if (
                    isPassword &&
                    event.type == KeyEventType.KeyDown &&
                    event.key == Key.DirectionRight
                ) {
                    toggleFocusRequester.requestFocus()
                    true
                } else {
                    false
                }
            }
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .then(borderModifier)
    )
}

@Preview(showBackground = true)
@Composable
private fun ProfileSelectionPreview() {
    ProfileSelectionContent(
        profiles = emptyList(),
        onAddProfile = {},
        onSelectProfile = {}
    )
}