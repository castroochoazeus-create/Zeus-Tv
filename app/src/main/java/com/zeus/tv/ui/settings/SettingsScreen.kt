package com.zeus.tv.ui.settings

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.zeus.tv.data.AppPreferences
import com.zeus.tv.data.PlaybackBufferMode
import com.zeus.tv.models.Category
import com.zeus.tv.models.Profile
import com.zeus.tv.models.Stream
import com.zeus.tv.repository.ServerConnectionInfo
import com.zeus.tv.repository.ZeusRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    profile: Profile,
    repository: ZeusRepository,
    preferences: SharedPreferences,
    userAgent: String,
    showLiveLogos: Boolean,
    tvStreams: List<Stream>,
    tvCategories: List<Category>,
    hiddenTvCategoryIds: Set<Long>,
    bufferMode: PlaybackBufferMode,
    onBack: () -> Unit,
    onUserAgentChanged: (String) -> Unit,
    onAppearanceChanged: (Boolean) -> Unit,
    onLiveLogosChanged: (Boolean) -> Unit,
    onHiddenTvCategoriesChanged: (Set<Long>) -> Unit,
    onBufferModeChanged: (PlaybackBufferMode) -> Unit,
    onProfileUpdated: (Profile) -> Unit,
    onProfileDeleted: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val currentVersion = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }
    }
    var isCheckingUpdate by rememberSaveable { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<com.zeus.tv.utils.UpdateInfo?>(null) }
    var showUpdateDialog by rememberSaveable { mutableStateOf(false) }
    var showNoUpdateDialog by rememberSaveable { mutableStateOf(false) }
    var connectionInfo by remember(profile.id) { mutableStateOf<ServerConnectionInfo?>(null) }
    var isLoadingConnection by remember(profile.id) { mutableStateOf(false) }
    var connectionError by remember(profile.id) { mutableStateOf<String?>(null) }
    var showProfileEditor by rememberSaveable { mutableStateOf(false) }
    var showUserAgentEditor by rememberSaveable { mutableStateOf(false) }
    var showTvCategoriesDialog by rememberSaveable { mutableStateOf(false) }
    var userAgentInput by rememberSaveable { mutableStateOf(userAgent) }
    var isDarkTheme by remember(preferences) { mutableStateOf(AppPreferences.isDarkTheme(preferences)) }

    suspend fun loadConnectionInfo() {
        if (profile.isM3U) return
        isLoadingConnection = true
        connectionError = null
        try {
            connectionInfo = repository.getServerConnectionInfo(profile)
        } catch (_: IOException) {
            connectionError = "No se pudo consultar la información de la cuenta."
        } catch (_: SerializationException) {
            connectionError = "El servidor devolvió información con un formato no válido."
        } catch (_: IllegalArgumentException) {
            connectionError = "Revisa la URL y los datos del perfil."
        } catch (_: Exception) {
            connectionError = "No se pudo consultar la información de la cuenta."
        } finally {
            isLoadingConnection = false
        }
    }

    LaunchedEffect(profile.id, profile.serverUrl, profile.username, profile.password) {
        loadConnectionInfo()
    }
    BackHandler(onBack = onBack)

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "Configuración",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(bottom = 4.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsSection(title = "Perfil y conexión") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = profile.name,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        TvButton(onClick = { showProfileEditor = true }) {
                            Text("Editar perfil")
                        }
                    }
                    when {
                        profile.isM3U -> Text(
                            "Las listas M3U no proporcionan fecha de vencimiento ni sesiones conectadas.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        isLoadingConnection -> CircularProgressIndicator()
                        connectionError != null -> {
                            Text(connectionError.orEmpty(), color = MaterialTheme.colorScheme.error)
                            TvButton(onClick = { coroutineScope.launch { loadConnectionInfo() } }) {
                                Text("Reintentar")
                            }
                        }
                        connectionInfo != null -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ConnectionInfoItem(
                                    label = "Vencimiento",
                                    value = formatExpiration(connectionInfo?.expirationTimestampSeconds),
                                    modifier = Modifier.weight(1f)
                                )
                                ConnectionInfoItem(
                                    label = "Conectados",
                                    value = connectionInfo?.activeConnections?.toString() ?: "No disponible",
                                    modifier = Modifier.weight(1f)
                                )
                                ConnectionInfoItem(
                                    label = "Máximo",
                                    value = connectionInfo?.maximumConnections?.toString() ?: "No disponible",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            TvTextButton(onClick = { coroutineScope.launch { loadConnectionInfo() } }) {
                                Text("Actualizar información")
                            }
                        }
                        else -> Text("El servidor no proporcionó información de la cuenta.")
                    }
                }

                SettingsSection(title = "User-Agent") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                userAgent,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "Se aplica al servidor y a la reproducción.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        TvButton(onClick = {
                            userAgentInput = userAgent
                            showUserAgentEditor = true
                        }) {
                            Text("Configurar")
                        }
                    }
                }

                SettingsSection(title = "Búfer de reproducción") {
                    Text(
                        "Elige un ajuste según la conexión o la memoria del equipo.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlaybackBufferMode.entries.forEach { mode ->
                            TvFilterChip(
                                selected = bufferMode == mode,
                                onClick = { onBufferModeChanged(mode) },
                                label = mode.label
                            )
                        }
                    }
                    Text(
                        "${bufferMode.description} Se aplicará al iniciar la próxima reproducción.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                SettingsSection(title = "Apariencia") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Tema")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TvFilterChip(
                                selected = isDarkTheme,
                                onClick = {
                                    isDarkTheme = true
                                    onAppearanceChanged(true)
                                },
                                label = "Oscuro"
                            )
                            TvFilterChip(
                                selected = !isDarkTheme,
                                onClick = {
                                    isDarkTheme = false
                                    onAppearanceChanged(false)
                                },
                                label = "Claro"
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Logos en TV en vivo")
                        TvFilterChip(
                            selected = showLiveLogos,
                            onClick = { onLiveLogosChanged(!showLiveLogos) },
                            label = if (showLiveLogos) "Activados" else "Desactivados"
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Categorías de TV")
                            Text(
                                "Oculta o muestra el contenido de cada categoría en TV en vivo.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        TvButton(onClick = { showTvCategoriesDialog = true }) {
                            Text("Configurar")
                        }
                    }
                }

                SettingsSection(title = "Actualización de la aplicación") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Versión actual: $currentVersion")
                            Text(
                                "Comprueba si hay nuevas versiones de Zeus TV con notificaciones y permisos de instalación.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        TvButton(onClick = {
                            coroutineScope.launch {
                                isCheckingUpdate = true
                                val info = com.zeus.tv.utils.UpdateManager.checkForUpdate(context)
                                updateInfo = info
                                isCheckingUpdate = false
                                if (info != null) {
                                    showUpdateDialog = true
                                } else {
                                    showNoUpdateDialog = true
                                }
                            }
                        }) {
                            Text(if (isCheckingUpdate) "Buscando..." else "Buscar actualización")
                        }
                    }
                }
            }
        }
    }

    if (showTvCategoriesDialog) {
        TvCategoriesDialog(
            streams = tvStreams,
            categories = tvCategories,
            hiddenCategoryIds = hiddenTvCategoryIds,
            onHiddenCategoriesChanged = onHiddenTvCategoriesChanged,
            onDismiss = { showTvCategoriesDialog = false }
        )
    }

    if (showUserAgentEditor) {
        AlertDialog(
            onDismissRequest = { showUserAgentEditor = false },
            title = { Text("Configurar User-Agent") },
            text = {
                TvOutlinedTextField(
                    value = userAgentInput,
                    onValueChange = { userAgentInput = it.filterNot { character -> character == '\r' || character == '\n' } },
                    label = "User-Agent",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
                    singleLine = true
                )
            },
            confirmButton = {
                TvButton(onClick = {
                    val cleaned = userAgentInput.trim().ifBlank { AppPreferences.DEFAULT_USER_AGENT }
                    onUserAgentChanged(cleaned)
                    showUserAgentEditor = false
                }) { Text("Guardar") }
            },
            dismissButton = {
                TvTextButton(onClick = { showUserAgentEditor = false }) { Text("Cancelar") }
            }
        )
    }

    if (showProfileEditor) {
        EditProfileDialog(
            profile = profile,
            onDismiss = { showProfileEditor = false },
            onSave = { updatedProfile ->
                coroutineScope.launch {
                    repository.updateProfile(updatedProfile)
                    onProfileUpdated(updatedProfile)
                    showProfileEditor = false
                }
            },
            onDelete = {
                coroutineScope.launch {
                    repository.deleteProfile(profile.id)
                    showProfileEditor = false
                    onProfileDeleted()
                }
            }
        )
    }

    if (showUpdateDialog && updateInfo != null) {
        AlertDialog(
            onDismissRequest = { showUpdateDialog = false },
            title = { Text("¡Nueva versión ${updateInfo!!.versionName} disponible!") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Hay una nueva versión de Zeus TV lista para descargar e instalar.")
                    Text(
                        text = updateInfo!!.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TvButton(onClick = {
                    showUpdateDialog = false
                    com.zeus.tv.utils.UpdateManager.downloadAndInstall(context, updateInfo!!)
                }) {
                    Text("Actualizar ahora")
                }
            },
            dismissButton = {
                TvTextButton(onClick = { showUpdateDialog = false }) {
                    Text("Más tarde")
                }
            }
        )
    }

    if (showNoUpdateDialog) {
        AlertDialog(
            onDismissRequest = { showNoUpdateDialog = false },
            title = { Text("Actualización") },
            text = { Text("Ya tienes instalada la última versión de Zeus TV ($currentVersion).") },
            confirmButton = {
                TvButton(onClick = { showNoUpdateDialog = false }) {
                    Text("Aceptar")
                }
            }
        )
    }
}

@Composable
private fun TvCategoriesDialog(
    streams: List<Stream>,
    categories: List<Category>,
    hiddenCategoryIds: Set<Long>,
    onHiddenCategoriesChanged: (Set<Long>) -> Unit,
    onDismiss: () -> Unit
) {
    val listState = rememberLazyListState()
    var focusedIndex by remember { mutableStateOf(0) }
    val firstItemFocusRequester = remember { FocusRequester() }

    LaunchedEffect(focusedIndex) {
        if (focusedIndex in 0..categories.size) {
            listState.animateScrollToItem(focusedIndex)
        }
    }
    LaunchedEffect(categories.size) {
        if (categories.isNotEmpty()) {
            delay(100)
            firstItemFocusRequester.requestFocus()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Categorías de TV") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Oculta o muestra el contenido de cada categoría en TV en vivo.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                if (categories.isEmpty()) {
                    Text("No hay categorías de TV disponibles para este perfil.")
                } else {
                    Text(
                        text = "${categories.count { it.categoryId !in hiddenCategoryIds }}/${categories.size} categorías visibles",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium
                    )
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item(key = "show_all") {
                            TvCategoryVisibilityItem(
                                modifier = Modifier.focusRequester(firstItemFocusRequester),
                                title = "Mostrar todas",
                                subtitle = if (hiddenCategoryIds.isEmpty()) {
                                    "Todas las categorías visibles"
                                } else {
                                    "${hiddenCategoryIds.size} categorías ocultas"
                                },
                                badge = if (hiddenCategoryIds.isEmpty()) "Visible" else "Restaurar",
                                badgeColor = if (hiddenCategoryIds.isEmpty()) Color(0xFF22C55E) else Color(0xFF38BDF8),
                                onFocused = { focusedIndex = 0 },
                                onClick = { onHiddenCategoriesChanged(emptySet()) }
                            )
                        }
                        itemsIndexed(categories, key = { _, category -> category.categoryId }) { index, category ->
                            val isVisible = category.categoryId !in hiddenCategoryIds
                            TvCategoryVisibilityItem(
                                title = category.name,
                                subtitle = "${streams.count { it.isLive && it.categoryId == category.categoryId }} canales · ${if (isVisible) "Visible" else "Oculta"}",
                                badge = if (isVisible) "Visible" else "Oculta",
                                badgeColor = if (isVisible) Color(0xFF22C55E) else Color(0xFFEF4444),
                                onFocused = { focusedIndex = index + 1 },
                                onClick = {
                                    if (isVisible) {
                                        val anotherVisible = categories.any {
                                            it.categoryId != category.categoryId && it.categoryId !in hiddenCategoryIds
                                        }
                                        if (anotherVisible) {
                                            onHiddenCategoriesChanged(hiddenCategoryIds + category.categoryId)
                                        }
                                    } else {
                                        onHiddenCategoriesChanged(hiddenCategoryIds - category.categoryId)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TvButton(onClick = onDismiss) { Text("Listo") }
        }
    )
}

@Composable
private fun TvCategoryVisibilityItem(
    title: String,
    subtitle: String,
    badge: String,
    badgeColor: Color,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val containerColor = if (isFocused) Color(0xFF1E6AFF) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    val borderModifier = if (isFocused) {
        Modifier.border(2.dp, Color.White, RoundedCornerShape(12.dp))
    } else {
        Modifier.border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged {
                isFocused = it.isFocused || it.hasFocus
                if (isFocused) {
                    onFocused()
                }
            }
            .then(borderModifier),
        shape = RoundedCornerShape(12.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold
                    ),
                    color = if (isFocused) Color.White else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isFocused) Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = badge,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (isFocused) Color.White else badgeColor
            )
        }
    }
}

@Composable
private fun ConnectionInfoItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = {
                Text(title, style = MaterialTheme.typography.titleMedium)
                content()
            }
        )
    }
}

@Composable
private fun EditProfileDialog(
    profile: Profile,
    onDismiss: () -> Unit,
    onSave: (Profile) -> Unit,
    onDelete: () -> Unit
) {
    var name by rememberSaveable(profile.id) { mutableStateOf(profile.name) }
    var serverUrl by rememberSaveable(profile.id) { mutableStateOf(profile.serverUrl) }
    var username by rememberSaveable(profile.id) { mutableStateOf(profile.username) }
    var password by rememberSaveable(profile.id) { mutableStateOf(profile.password) }
    var isXtream by rememberSaveable(profile.id) { mutableStateOf(profile.isXtreamCodes) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val validUrl = serverUrl.startsWith("http://", ignoreCase = true) ||
        serverUrl.startsWith("https://", ignoreCase = true)
    val canSave = name.isNotBlank() && validUrl &&
        (!isXtream || (username.isNotBlank() && password.isNotBlank()))

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Eliminar perfil") },
            text = { Text("¿Estás seguro de que deseas eliminar el perfil \"${profile.name}\"? Esta acción eliminará sus canales y configuración guardada.") },
            confirmButton = {
                TvButton(onClick = onDelete) {
                    Text("Eliminar", color = Color.White)
                }
            },
            dismissButton = {
                TvTextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Modificar perfil") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvFilterChip(
                            selected = isXtream,
                            onClick = { isXtream = true },
                            label = "Xtream Codes"
                        )
                        TvFilterChip(
                            selected = !isXtream,
                            onClick = { isXtream = false },
                            label = "Lista M3U"
                        )
                    }
                    TvOutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = "Nombre del perfil",
                        singleLine = true
                    )
                    TvOutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = if (isXtream) "URL del servidor" else "URL de la lista M3U",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        singleLine = true
                    )
                    if (isXtream) {
                        var passwordVisible by rememberSaveable(profile.id) { mutableStateOf(false) }
                        TvOutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = "Usuario",
                            singleLine = true
                        )
                        TvOutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = "Contraseña",
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                TvTextButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Text(if (passwordVisible) "Ocultar" else "Mostrar")
                                }
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TvTextButton(onClick = { showDeleteConfirm = true }) {
                        Text("Eliminar perfil", color = Color(0xFFEF4444))
                    }
                    TvButton(
                        onClick = {
                            onSave(
                                profile.copy(
                                    name = name.trim(),
                                    serverUrl = serverUrl.trim(),
                                    username = username.trim(),
                                    password = password,
                                    providerId = if (isXtream) profile.providerId ?: "xtream" else null
                                )
                            )
                        },
                        enabled = canSave
                    ) { Text("Guardar") }
                }
            },
            dismissButton = {
                TvTextButton(onClick = onDismiss) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun TvButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val containerColor = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        isFocused -> Color(0xFF1E6AFF)
        else -> MaterialTheme.colorScheme.primary
    }
    val contentColor = if (!enabled) Color.Gray else Color.White
    val borderModifier = if (isFocused) {
        Modifier.border(2.dp, Color.White, RoundedCornerShape(20.dp))
    } else {
        Modifier
    }

    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .then(borderModifier),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        content = content
    )
}

@Composable
private fun TvTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val containerColor = if (isFocused) Color(0xFF1E6AFF) else Color.Transparent
    val contentColor = when {
        !enabled -> Color.Gray
        isFocused -> Color.White
        else -> MaterialTheme.colorScheme.primary
    }
    val borderModifier = if (isFocused) {
        Modifier.border(2.dp, Color.White, RoundedCornerShape(12.dp))
    } else {
        Modifier
    }

    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .then(borderModifier),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        content = content
    )
}

@Composable
private fun TvFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val containerColor = when {
        isFocused && selected -> Color(0xFF1E6AFF)
        isFocused -> Color(0xFF263238)
        selected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val labelColor = when {
        isFocused || selected -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderModifier = when {
        isFocused -> Modifier.border(2.dp, Color.White, RoundedCornerShape(16.dp))
        else -> Modifier
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .then(borderModifier),
        shape = RoundedCornerShape(16.dp),
        color = containerColor
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (isFocused || selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = labelColor
        )
    }
}

@Composable
private fun TvOutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    var isFocused by remember { mutableStateOf(false) }
    val borderModifier = if (isFocused) {
        Modifier.border(2.dp, Color.White, RoundedCornerShape(12.dp))
    } else {
        Modifier
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        trailingIcon = trailingIcon,
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .then(borderModifier)
    )
}

private fun formatExpiration(expirationTimestampSeconds: Long?): String {
    if (expirationTimestampSeconds == null) return "No disponible"
    if (expirationTimestampSeconds <= 0L) return "Sin vencimiento"
    return SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
        .format(Date(expirationTimestampSeconds * 1_000L))
}
