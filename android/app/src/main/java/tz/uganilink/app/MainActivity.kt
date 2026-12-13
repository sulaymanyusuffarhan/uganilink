package tz.uganilink.app

import android.content.res.Configuration
import android.os.Bundle
import android.webkit.CookieManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { UganiLinkApp() }
    }
    override fun onStop() { CookieManager.getInstance().flush(); super.onStop() }
}

private val Ink = Color(0xFF121317)
private val Graphite = Color(0xFF2F3034)
private val Blue = Color(0xFF1A73E8)
private val PaleSurface = Color(0xFFF8F9FC)
private val AppColors = lightColorScheme(primary = Ink, onPrimary = Color.White, secondary = Blue,
    surface = Color.White, onSurface = Ink, background = Color.White, onBackground = Ink,
    surfaceVariant = PaleSurface, onSurfaceVariant = Color(0xFF45474D), outline = Color(0xFFDADCE0))

@Composable
fun UganiLinkApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("uganilink_app", 0) }
    var language by remember { mutableStateOf(prefs.getString("language", "en") ?: "en") }
    var introDone by remember { mutableStateOf(prefs.getBoolean("intro_done", false)) }
    var origin by remember { mutableStateOf(prefs.getString("origin", "") ?: "") }
    var showSettings by remember { mutableStateOf(false) }
    var destination by remember { mutableStateOf("/") }
    var navigationVersion by remember { mutableIntStateOf(0) }
    val config = Configuration(LocalConfiguration.current).apply { setLocale(Locale(language)) }
    val localized = remember(context, language, config) { context.createConfigurationContext(config) }
    CompositionLocalProvider(LocalContext provides localized, LocalConfiguration provides config) {
        MaterialTheme(colorScheme = AppColors) {
            Surface(color = Color.White, modifier = Modifier.fillMaxSize()) {
                when {
                    !introDone -> Walkthrough(language, { language = it; prefs.edit().putString("language", it).apply() }) {
                        introDone = true; prefs.edit().putBoolean("intro_done", true).apply()
                    }
                    WebsiteOrigin.normalize(origin, BuildConfig.DEBUG) == null -> ServerSetup(origin, false, onCancel = null) {
                        origin = it; prefs.edit().putString("origin", it).apply(); destination = "/"
                    }
                    showSettings -> SettingsScreen(language, origin,
                        onLanguage = { language = it; prefs.edit().putString("language", it).apply() },
                        onBack = { showSettings = false },
                        onOrigin = { origin = it; destination = "/"; prefs.edit().putString("origin", it).apply(); showSettings = false },
                        onReplay = { introDone = false; showSettings = false; prefs.edit().putBoolean("intro_done", false).apply() })
                    else -> MainShell(origin, language, destination, navigationVersion, { destination = it; navigationVersion++ }, { showSettings = true })
                }
            }
        }
    }
}

@Composable
private fun LanguagePicker(language: String, onLanguage: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = language == "en", onClick = { onLanguage("en") }, label = { Text(stringResource(R.string.english)) })
        FilterChip(selected = language == "sw", onClick = { onLanguage("sw") }, label = { Text(stringResource(R.string.swahili)) })
    }
}

@Composable
private fun Walkthrough(language: String, onLanguage: (String) -> Unit, finish: () -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    BackHandler(enabled = page > 0) { page-- }
    val eyebrow = listOf(R.string.welcome_eyebrow, R.string.learn_eyebrow, R.string.connect_eyebrow)[page]
    val title = listOf(R.string.welcome_title, R.string.learn_title, R.string.connect_title)[page]
    val body = listOf(R.string.welcome_body, R.string.learn_body, R.string.connect_body)[page]
    val icon = listOf(Icons.Outlined.Spa, Icons.Outlined.MenuBook, Icons.Outlined.PeopleOutline)[page]
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.app_name).uppercase(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            TextButton(onClick = finish) { Text(stringResource(R.string.skip)) }
        }
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.progress, page + 1, 3), style = MaterialTheme.typography.labelMedium, color = Graphite)
        LinearProgressIndicator(progress = { (page + 1) / 3f }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), color = Ink, trackColor = PaleSurface)
        Spacer(Modifier.height(44.dp))
        Box(Modifier.size(92.dp).background(PaleSurface, RoundedCornerShape(28.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(44.dp), tint = Ink)
        }
        Spacer(Modifier.height(32.dp))
        Text(stringResource(eyebrow), color = Blue, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(title), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(body), style = MaterialTheme.typography.bodyLarge, color = Graphite)
        Spacer(Modifier.height(28.dp))
        if (page == 0) {
            Text(stringResource(R.string.choose_language), style = MaterialTheme.typography.titleMedium)
            LanguagePicker(language, onLanguage)
            Text(stringResource(R.string.language_help), style = MaterialTheme.typography.bodySmall, color = Graphite)
        } else if (page == 2) {
            Text(stringResource(R.string.online_notice), style = MaterialTheme.typography.bodyMedium, color = Graphite)
        }
        Spacer(Modifier.height(36.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (page > 0) OutlinedButton(onClick = { page-- }) { Text(stringResource(R.string.back)) }
            Button(onClick = { if (page == 2) finish() else page++ }, modifier = Modifier.weight(1f)) {
                Text(stringResource(if (page == 2) R.string.get_started else R.string.next))
            }
        }
    }
}

@Composable
private fun ServerSetup(initial: String, editing: Boolean, onCancel: (() -> Unit)?, onSave: (String) -> Unit) {
    var input by remember(initial) { mutableStateOf(initial) }
    var error by remember { mutableStateOf(false) }
    if (onCancel != null) BackHandler { onCancel() }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Spacer(Modifier.height(32.dp))
        Text(stringResource(R.string.server_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.server_body), style = MaterialTheme.typography.bodyLarge, color = Graphite)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(value = input, onValueChange = { input = it; error = false }, modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.server_label)) }, supportingText = { Text(stringResource(if (error) R.string.invalid_server else R.string.server_example)) },
            isError = error, singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri))
        Spacer(Modifier.height(20.dp))
        Button(onClick = { val result = WebsiteOrigin.normalize(input, BuildConfig.DEBUG); if (result == null) error = true else onSave(result) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (editing) R.string.save else R.string.connect))
        }
        if (onCancel != null) TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(language: String, origin: String, onLanguage: (String) -> Unit, onBack: () -> Unit, onOrigin: (String) -> Unit, onReplay: () -> Unit) {
    var editing by remember { mutableStateOf(false) }
    if (editing) { ServerSetup(origin, true, { editing = false }, onOrigin); return }
    BackHandler { onBack() }
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.settings)) }, navigationIcon = {
        IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, stringResource(R.string.back)) }
    }) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.language), style = MaterialTheme.typography.titleMedium)
            LanguagePicker(language, onLanguage)
            HorizontalDivider()
            Text(stringResource(R.string.website_address), style = MaterialTheme.typography.titleMedium)
            Text(origin, style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = { editing = true }) { Text(stringResource(R.string.change_website)) }
            HorizontalDivider()
            Text(stringResource(R.string.security_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.security_body), style = MaterialTheme.typography.bodyMedium, color = Graphite)
            Text(stringResource(R.string.settings_notice), style = MaterialTheme.typography.bodyMedium, color = Graphite)
            OutlinedButton(onClick = onReplay) { Text(stringResource(R.string.replay_intro)) }
        }
    }
}

private data class Destination(val label: Int, val path: String, val icon: ImageVector)
private val mainDestinations = listOf(
    Destination(R.string.home, "/", Icons.Outlined.Home), Destination(R.string.learning, "/courses", Icons.Outlined.MenuBook),
    Destination(R.string.experts, "/experts", Icons.Outlined.PeopleOutline), Destination(R.string.account, "/dashboard", Icons.Outlined.PersonOutline))
private val extraDestinations = listOf(
    Destination(R.string.my_learning, "/my-learning", Icons.Outlined.School), Destination(R.string.learning_library, "/learning", Icons.Outlined.LibraryBooks), Destination(R.string.training, "/training", Icons.Outlined.Event),
    Destination(R.string.research, "/research", Icons.Outlined.Science), Destination(R.string.resources, "/resources", Icons.Outlined.Description),
    Destination(R.string.news, "/news", Icons.Outlined.Article), Destination(R.string.about, "/about", Icons.Outlined.Info),
    Destination(R.string.instructor, "/instructor", Icons.Outlined.Edit))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainShell(origin: String, language: String, destination: String, navigationVersion: Int, onDestination: (String) -> Unit, onSettings: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.SemiBold) }, actions = {
        Box { IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.more)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                extraDestinations.forEach { item -> DropdownMenuItem(text = { Text(stringResource(item.label)) }, leadingIcon = { Icon(item.icon, null) }, onClick = { menu = false; onDestination(item.path) }) }
                HorizontalDivider()
                DropdownMenuItem(text = { Text(stringResource(R.string.settings)) }, leadingIcon = { Icon(Icons.Outlined.Settings, null) }, onClick = { menu = false; onSettings() })
            }
        }
    }) }, bottomBar = {
        NavigationBar(containerColor = Color.White) {
            mainDestinations.forEach { item -> NavigationBarItem(selected = destination == item.path, onClick = { onDestination(item.path) },
                icon = { Icon(item.icon, null) }, label = { Text(stringResource(item.label)) }) }
        }
    }) { padding ->
        key(origin) { WebsiteScreen(origin, language, destination, navigationVersion, Modifier.padding(padding).fillMaxSize()) }
    }
}
