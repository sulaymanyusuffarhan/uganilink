@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package tz.uganilink.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

internal fun tr(lang: String, en: String, sw: String) = if (lang == "sw") sw else en
internal fun JSONObject.value(key: String): String = opt(key)?.takeUnless { it == JSONObject.NULL }?.toString().orEmpty()
private fun JSONObject.localized(key: String, lang: String): String = if (lang == "sw" && value(key + "_sw").isNotBlank()) value(key + "_sw") else value(key)
internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
internal fun problem(error: Throwable, lang: String): String {
    if (error is kotlinx.coroutines.CancellationException) throw error
    return (error as? ApiFailure)?.message ?: tr(lang, "Unable to connect. Check your internet and server address.", "Imeshindikana kuunganisha. Angalia intaneti na anwani ya seva.")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeShell(api: NativeApi, lang: String, user: JSONObject?, onUser: (JSONObject?) -> Unit, onSettings: () -> Unit) {
    val stack = remember(api) { mutableStateListOf("home") }
    var selectedContent by remember(api) { mutableStateOf<JSONObject?>(null) }
    var selectedExpert by remember(api) { mutableStateOf<JSONObject?>(null) }
    var courseId by remember(api) { mutableIntStateOf(0) }
    var lessonId by remember(api) { mutableIntStateOf(0) }
    var sectionId by remember(api) { mutableIntStateOf(0) }
    var contentType by remember(api) { mutableStateOf("learning") }
    var menu by remember { mutableStateOf(false) }
    val page = stack.last()
    val go: (String) -> Unit = { stack.add(it) }
    val home: (String) -> Unit = { stack.clear(); stack.add(it) }
    val back: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    BackHandler(enabled = stack.size > 1) { back() }
    val label = when (page) {
        "home" -> R.string.home; "courses", "course", "lesson" -> R.string.learning
        "experts", "expert" -> R.string.experts; "account", "auth" -> R.string.account
        "orders" -> R.string.my_learning; "instructor" -> R.string.instructor; else -> R.string.learning_library
    }
    Scaffold(topBar = { TopAppBar(title = { if (page == "home") ZanaLogo(Modifier.width(100.dp).height(44.dp)) else Text(stringResource(label), fontWeight = FontWeight.SemiBold) }, navigationIcon = {
        if (stack.size > 1) IconButton(onClick = back) { Icon(Icons.Outlined.ArrowBack, stringResource(R.string.back)) }
    }, actions = {
        Box { IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.more)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                listOf("learning" to R.string.learning_library, "training" to R.string.training, "research" to R.string.research,
                    "resources" to R.string.resources, "news" to R.string.news).forEach { (type, title) ->
                    DropdownMenuItem(text = { Text(stringResource(title)) }, onClick = { menu = false; contentType = type; go("contentList") })
                }
                DropdownMenuItem(text = { Text(stringResource(R.string.my_learning)) }, onClick = { menu = false; go("orders") })
                if (user?.value("role") in listOf("trainer", "researcher", "admin", "superadmin")) DropdownMenuItem(text = { Text(stringResource(R.string.instructor)) }, onClick = { menu = false; go("instructor") })
                if (user?.value("role") in listOf("admin", "superadmin")) DropdownMenuItem(text = { Text(tr(lang, "Administration", "Usimamizi")) }, onClick = { menu = false; go("admin") })
                HorizontalDivider()
                DropdownMenuItem(text = { Text(stringResource(R.string.settings)) }, onClick = { menu = false; onSettings() })
            }
        }
    }) }, bottomBar = {
        NavigationBar {
            listOf(Triple("home", R.string.home, Icons.Outlined.Home), Triple("courses", R.string.learning, Icons.Outlined.MenuBook),
                Triple("experts", R.string.experts, Icons.Outlined.PeopleOutline), Triple("account", R.string.account, Icons.Outlined.PersonOutline)).forEach { (destination, title, icon) ->
                NavigationBarItem(selected = page == destination || (destination == "courses" && page in listOf("course", "lesson")) || (destination == "experts" && page == "expert"),
                    onClick = { home(destination) }, icon = { Icon(icon, null) }, label = { Text(stringResource(title)) })
            }
        }
    }) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (page) {
                "home" -> NativeHome(lang, user, { home("courses") }, { home("experts") }, { contentType = it; go("contentList") }, { home("account") })
                "courses" -> CourseList(api, lang, false) { courseId = it; go("course") }
                "instructor" -> ManagementCourses(api, lang) { courseId = it; go("editCourse") }
                "editCourse" -> ManagementCourse(api, lang, courseId, user?.value("role") in listOf("admin", "superadmin"), { sectionId = it; go("editSection") }, { lessonId = it; go("editLesson") })
                "editSection" -> ManagementSection(api, lang, courseId, sectionId)
                "editLesson" -> ManagementLesson(api, lang, courseId, lessonId)
                "admin" -> Administration(api, lang, user?.value("role") == "superadmin")
                "course" -> CourseDetails(api, lang, courseId, user != null, { go("auth") }, { lessonId = it; go("lesson") }, { go("orders") })
                "lesson" -> LessonScreen(api, lang, courseId, lessonId)
                "experts" -> ExpertList(api, lang) { selectedExpert = it; go("expert") }
                "expert" -> selectedExpert?.let { ExpertDetails(api, lang, it, user != null) { go("auth") } }
                "contentList" -> ContentList(api, lang, contentType) { selectedContent = it; go("contentDetail") }
                "contentDetail" -> selectedContent?.let { ContentDetails(api, lang, it, user != null) { go("auth") } }
                "account" -> AccountScreen(api, lang, user, onUser, { go("auth") }, { go("orders") })
                "auth" -> AuthScreen(api, lang) { onUser(it); back() }
                "orders" -> MyLearning(api, lang, user != null, { go("auth") }) { courseId = it; go("course") }
            }
        }
    }
}

@Composable
internal fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
}
@Composable internal fun Heading(title: String, text: String = "") {
    Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
    if (text.isNotBlank()) Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
@Composable internal fun ItemCard(title: String, description: String = "", label: String = "", onClick: () -> Unit) {
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (label.isNotBlank()) Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (description.isNotBlank()) Text(description, style = MaterialTheme.typography.bodyMedium, maxLines = 4)
        }
    }
}
@Composable internal fun Message(text: String) { if (text.isNotBlank()) Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }

@Composable
internal fun Fetch(api: NativeApi, path: String, lang: String, content: @Composable (JSONObject, () -> Unit) -> Unit) {
    var data by remember(api, path) { mutableStateOf<JSONObject?>(null) }
    var error by remember(api, path) { mutableStateOf("") }
    var revision by remember(api, path) { mutableIntStateOf(0) }
    LaunchedEffect(api, path, revision) {
        error = ""; data = null
        try { data = api.get(path) } catch (e: Exception) { error = problem(e, lang) }
    }
    val current = data
    when {
        current != null -> content(current) { revision++ }
        error.isNotBlank() -> Page { Message(error); OutlinedButton(onClick = { revision++ }) { Text(stringResource(R.string.try_again)) } }
        else -> Box(Modifier.fillMaxSize().padding(24.dp)) { CircularProgressIndicator() }
    }
}

@Composable
private fun NativeHome(lang: String, user: JSONObject?, courses: () -> Unit, experts: () -> Unit, content: (String) -> Unit, account: () -> Unit) {
    Page {
        Text(tr(lang, "KNOWLEDGE FOR A GROWING TANZANIA", "MAARIFA KWA TANZANIA INAYOKUA"), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelLarge)
        Heading(tr(lang, "Better knowledge. Better harvests.", "Maarifa bora. Mavuno bora."), tr(lang, "Learning and connections for Tanzania’s farming community.", "Mafunzo na ushirikiano kwa jamii ya wakulima Tanzania."))
        Text(tr(lang, "Zana means tools, equipment or resources in Kiswahili.", "Zana ni vifaa au nyenzo kwa Kiswahili."), style = MaterialTheme.typography.bodyMedium)
        ItemCard(tr(lang, "Explore courses", "Gundua kozi"), tr(lang, "Learn with lessons and quizzes.", "Jifunze kwa masomo na majaribio."), onClick = courses)
        ItemCard(tr(lang, "Find an expert", "Tafuta mtaalamu"), tr(lang, "Explore profiles and contact verified experts.", "Gundua wasifu na wasiliana na wataalamu waliothibitishwa."), onClick = experts)
        ItemCard(tr(lang, "Learning library", "Maktaba ya mafunzo"), tr(lang, "Browse practical information.", "Vinjari taarifa za vitendo."), onClick = { content("learning") })
        ItemCard(tr(lang, "Training programmes", "Programu za mafunzo"), onClick = { content("training") })
        OutlinedButton(onClick = account) { Text(if (user == null) tr(lang, "Sign in or create account", "Ingia au fungua akaunti") else tr(lang, "My account", "Akaunti yangu")) }
    }
}

@Composable
private fun ContentList(api: NativeApi, lang: String, type: String, select: (JSONObject) -> Unit) {
    Fetch(api, "/api/content?type=" + NativeApi.query(type), lang) { data, _ ->
        var search by remember(type) { mutableStateOf("") }
        val items = data.optJSONArray("items")?.objects().orEmpty().filter { (it.value("title") + " " + it.value("description") + " " + it.value("crop")).contains(search, true) }
        Page {
            Heading(when (type) { "training" -> tr(lang, "Training programmes", "Programu za mafunzo"); "research" -> tr(lang, "Research", "Utafiti"); "resources" -> tr(lang, "Resources", "Nyenzo"); "news" -> tr(lang, "News", "Habari"); else -> tr(lang, "Learning library", "Maktaba ya mafunzo") })
            OutlinedTextField(search, { search = it }, modifier = Modifier.fillMaxWidth(), label = { Text(tr(lang, "Search", "Tafuta")) }, singleLine = true)
            if (items.isEmpty()) Text(tr(lang, "No results found.", "Hakuna matokeo."))
            items.forEach { item -> ItemCard(item.localized("title", lang), item.localized("description", lang), if (item.optInt("demo") == 1) tr(lang, "DEMONSTRATION", "MFANO") else item.value("category")) { select(item) } }
        }
    }
}

@Composable
private fun NativeDownload(api: NativeApi, lang: String, mediaId: Int, label: String) {
    val context = LocalView.current.context
    val scope = rememberCoroutineScope()
    var busy by remember(mediaId) { mutableStateOf(false) }
    var message by remember(mediaId) { mutableStateOf("") }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val target = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && target != null) scope.launch {
            busy = true
            try {
                api.saveMedia(mediaId) { context.contentResolver.openOutputStream(target) }
                message = tr(lang, "Saved to your selected location.", "Imehifadhiwa mahali ulipochagua.")
            } catch (e: Exception) {
                try { DocumentsContract.deleteDocument(context.contentResolver, target) } catch (_: Exception) { }
                message = problem(e, lang)
            }
            busy = false
        }
    }
    OutlinedButton(enabled = !busy, onClick = { scope.launch {
        busy = true
        try {
            val type = api.mediaType(mediaId).takeIf { it in listOf("image/jpeg", "image/png", "application/pdf", "video/mp4") } ?: "application/octet-stream"
            val extension = when (type) { "image/jpeg" -> "jpg"; "image/png" -> "png"; "application/pdf" -> "pdf"; "video/mp4" -> "mp4"; else -> "bin" }
            launcher.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type).putExtra(Intent.EXTRA_TITLE, "zana-resource.$extension"))
            message = ""
        } catch (e: Exception) { message = problem(e, lang) }
        busy = false
    } }) { Text(label) }
    if (message.isNotBlank()) Text(message)
}

@Composable
private fun ContentDetails(api: NativeApi, lang: String, item: JSONObject, signedIn: Boolean, signIn: () -> Unit) {
    var message by remember(item) { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; val scope = rememberCoroutineScope()
    Page {
        if (item.optInt("demo") == 1) Text(tr(lang, "DEMONSTRATION CONTENT", "MAUDHUI YA MFANO"), color = MaterialTheme.colorScheme.secondary)
        Heading(item.localized("title", lang), item.localized("description", lang))
        Text(listOf(item.value("category"), item.value("crop"), item.value("format")).filter { it.isNotBlank() }.joinToString(" · "))
        Regex("^/api/media/(\\d+)$").matchEntire(item.value("attachment"))?.groupValues?.get(1)?.toIntOrNull()?.let { NativeDownload(api, lang, it, tr(lang, "Download resource", "Pakua nyenzo")) }
        if (item.value("type") == "training" && item.optInt("demo") != 1) {
            Button(enabled = !busy, onClick = { if (!signedIn) signIn() else scope.launch { busy = true; try { api.post("/api/registrations", JSONObject().put("contentId", item.optInt("id"))); message = tr(lang, "Registration complete.", "Usajili umekamilika.") } catch (e: Exception) { message = problem(e, lang) }; busy = false } }) { Text(tr(lang, "Register for programme", "Jisajili kwenye programu")) }
        }
        if (message.isNotBlank()) Text(message)
    }
}

@Composable
private fun CourseList(api: NativeApi, lang: String, enrolled: Boolean, select: (Int) -> Unit) {
    Fetch(api, if (enrolled) "/api/lms/enrolled" else "/api/lms/courses", lang) { data, _ ->
        var search by remember(enrolled) { mutableStateOf("") }
        val courses = data.optJSONArray("items")?.objects().orEmpty().filter { (it.value("title") + " " + it.value("description")).contains(search, true) }
        Page {
            Heading(if (enrolled) tr(lang, "My courses", "Kozi zangu") else tr(lang, "Explore courses", "Gundua kozi"), tr(lang, "Learn at your own pace.", "Jifunze kwa muda wako."))
            OutlinedTextField(search, { search = it }, modifier = Modifier.fillMaxWidth(), label = { Text(tr(lang, "Search courses", "Tafuta kozi")) }, singleLine = true)
            if (courses.isEmpty()) Text(tr(lang, "No courses found.", "Hakuna kozi zilizopatikana."))
            courses.forEach { c -> ItemCard(c.localized("title", lang), c.localized("subtitle", lang).ifBlank { c.localized("description", lang) },
                if (c.optInt("demo") == 1) tr(lang, "DEMONSTRATION COURSE", "KOZI YA MFANO") else c.value("category")) { select(c.optInt("id")) } }
        }
    }
}

@Composable
private fun CourseDetails(api: NativeApi, lang: String, id: Int, signedIn: Boolean, signIn: () -> Unit, openLesson: (Int) -> Unit, orders: () -> Unit) {
    var message by remember(id) { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var paymentEnabled by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope(); val context = LocalView.current.context
    LaunchedEffect(api) { try { paymentEnabled = api.get("/api/payments/availability").optBoolean("enabled") } catch (_: Exception) { paymentEnabled = false } }
    Fetch(api, "/api/lms/courses/$id", lang) { data, reload ->
        val c = data.optJSONObject("course") ?: JSONObject()
        val enrolled = data.optBoolean("enrolled"); val canManage = data.optBoolean("canManage")
        val sections = data.optJSONArray("sections")?.objects().orEmpty()
        val oneTime = c.optInt("one_time_price"); val subscription = c.optInt("subscription_price")
        fun checkout(kind: String) {
            if (!signedIn) { signIn(); return }
            scope.launch {
                busy = true
                try {
                    val url = api.post("/api/payments/checkout", JSONObject().put("courseId", id).put("kind", kind)).value("url")
                    if (!NativeApi.dpoUrl(url)) throw IllegalStateException("Invalid payment destination")
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    message = tr(lang, "Complete payment with DPO, then return to My learning to check it.", "Malizia malipo kwa DPO, kisha rudi Mafunzo yangu kuyaangalia.")
                } catch (e: ActivityNotFoundException) { message = tr(lang, "No browser is available.", "Hakuna kivinjari kinachopatikana.") } catch (e: Exception) { message = problem(e, lang) }
                busy = false
            }
        }
        Page {
            if (c.optInt("demo") == 1) Text(tr(lang, "DEMONSTRATION COURSE", "KOZI YA MFANO"), color = MaterialTheme.colorScheme.secondary)
            Heading(c.localized("title", lang), c.localized("subtitle", lang))
            Text(tr(lang, "Instructor: ", "Mkufunzi: ") + c.value("instructor"))
            if (enrolled) Text(tr(lang, "You have access.", "Una ufikiaji."), color = MaterialTheme.colorScheme.secondary)
            else if (oneTime == 0 && subscription == 0) Button(enabled = !busy, onClick = {
                if (!signedIn) signIn() else scope.launch { busy = true; try { api.post("/api/lms/courses/$id/enroll"); reload() } catch (e: Exception) { message = problem(e, lang) }; busy = false }
            }) { Text(tr(lang, "Enroll for free", "Jiunge bure")) }
            else {
                PaymentNetworkExamples(lang)
                if (!paymentEnabled) Text(tr(lang, "Online payments are not configured.", "Malipo ya mtandaoni hayajawekwa."))
                if (oneTime > 0) Button(enabled = !busy && paymentEnabled, onClick = { checkout("one_time") }) { Text(tr(lang, "Buy once", "Nunua mara moja") + " · TZS $oneTime") }
                if (subscription > 0) OutlinedButton(enabled = !busy && paymentEnabled, onClick = { checkout("subscription") }) { Text(tr(lang, "30-day access", "Ufikiaji wa siku 30") + " · TZS $subscription") }
                Text(tr(lang, "Subscriptions must be renewed manually after expiry.", "Usajili hulipiwa tena mwenyewe baada ya kuisha."))
                TextButton(onClick = orders) { Text(tr(lang, "Check payment orders", "Angalia oda za malipo")) }
            }
            if (message.isNotBlank()) Text(message)
            Text(tr(lang, "What you’ll learn", "Utakachojifunza"), style = MaterialTheme.typography.titleLarge)
            Text(c.localized("objectives", lang))
            Text(tr(lang, "About this course", "Kuhusu kozi hii"), style = MaterialTheme.typography.titleLarge)
            Text(c.localized("description", lang))
            Text(tr(lang, "Course content", "Maudhui ya kozi"), style = MaterialTheme.typography.titleLarge)
            sections.forEach { section ->
                Text(section.localized("title", lang), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                section.optJSONArray("lessons")?.objects().orEmpty().forEach { lesson ->
                    OutlinedCard(onClick = { if (enrolled || canManage) openLesson(lesson.optInt("id")) else message = tr(lang, "Enroll to open lessons.", "Jiunge ili kufungua masomo.") }, modifier = Modifier.fillMaxWidth()) {
                        Text(lesson.localized("title", lang), Modifier.padding(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun LessonScreen(api: NativeApi, lang: String, courseId: Int, lessonId: Int) {
    var message by remember(lessonId) { mutableStateOf("") }; var caption by remember(lessonId) { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; val scope = rememberCoroutineScope()
    Fetch(api, "/api/lms/courses/$courseId/lessons/$lessonId", lang) { data, _ ->
        val lesson = data.optJSONObject("lesson") ?: JSONObject()
        Page {
            Text(tr(lang, "LESSON", "SOMO"), color = MaterialTheme.colorScheme.secondary)
            Heading(lesson.localized("title", lang))
            Text(lesson.localized("body", lang))
            if (lesson.optInt("media_id") > 0) {
                val tracks = data.optJSONArray("captionLanguages") ?: JSONArray()
                val languages = (0 until tracks.length()).map { tracks.optString(it) }.filter { it in listOf("en", "sw") }
                NativeVideoPlayer(api, lang, lesson.optInt("media_id"), courseId, lessonId, languages)
                NativeDownload(api, lang, lesson.optInt("media_id"), tr(lang, "Save lesson video", "Hifadhi video ya somo"))
            }
            if (lesson.optInt("resource_id") > 0) NativeDownload(api, lang, lesson.optInt("resource_id"), tr(lang, "Download resource", "Pakua nyenzo"))
            val captionLanguages = data.optJSONArray("captionLanguages") ?: JSONArray()
            for (i in 0 until captionLanguages.length()) {
                val code = captionLanguages.optString(i)
                if (code in listOf("en", "sw")) OutlinedButton(enabled = !busy, onClick = { scope.launch { busy = true; try { caption = api.captions(courseId, lessonId, code); message = "" } catch (e: Exception) { message = problem(e, lang) }; busy = false } }) { Text(if (code == "sw") tr(lang, "Read Kiswahili captions", "Soma manukuu ya Kiswahili") else tr(lang, "Read English captions", "Soma manukuu ya Kiingereza")) }
            }
            if (caption.isNotBlank()) { Text(tr(lang, "Caption transcript (WebVTT)", "Maandishi ya manukuu (WebVTT)"), style = MaterialTheme.typography.titleMedium); Text(caption) }
            Button(enabled = !busy, onClick = { scope.launch { busy = true; try { api.post("/api/lms/courses/$courseId/lessons/$lessonId/complete"); message = tr(lang, "Lesson marked complete.", "Somo limewekwa kuwa limekamilika.") } catch (e: Exception) { message = problem(e, lang) }; busy = false } }) { Text(tr(lang, "Mark complete", "Weka kuwa umekamilisha")) }
            if (message.isNotBlank()) Text(message)
            NativeQuiz(api, lang, courseId, lessonId)
        }
    }
}

@Composable
private fun NativeQuiz(api: NativeApi, lang: String, courseId: Int, lessonId: Int) {
    var data by remember(lessonId) { mutableStateOf<JSONObject?>(null) }; var error by remember(lessonId) { mutableStateOf("") }
    val answers = remember(lessonId) { mutableStateMapOf<Int, Int>() }; val scope = rememberCoroutineScope(); var busy by remember { mutableStateOf(false) }
    val endpoint = "/api/lms/courses/$courseId/lessons/$lessonId/quiz"
    LaunchedEffect(api, endpoint) { try { data = api.get(endpoint) } catch (e: Exception) { error = problem(e, lang) } }
    val questions = data?.optJSONArray("questions")?.objects().orEmpty()
    if (questions.isNotEmpty()) {
        Text(tr(lang, "Lesson quiz", "Jaribio la somo"), style = MaterialTheme.typography.titleLarge)
        questions.forEach { question ->
            val qId = question.optInt("id"); val original = question.optJSONArray("options") ?: JSONArray()
            val translated = question.optJSONArray("options_sw") ?: JSONArray()
            Text(question.localized("question", lang), style = MaterialTheme.typography.titleMedium)
            for (i in 0 until original.length()) {
                val label = if (lang == "sw" && translated.optString(i).isNotBlank()) translated.optString(i) else original.optString(i)
                Row(Modifier.fillMaxWidth().clickable { answers[qId] = i }, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    RadioButton(selected = answers[qId] == i, onClick = { answers[qId] = i }); Text(label)
                }
            }
        }
        Button(enabled = !busy, onClick = { scope.launch {
            busy = true
            try {
                val json = JSONObject(); answers.forEach { (key, value) -> json.put(key.toString(), value) }
                val result = api.post("$endpoint/attempts", JSONObject().put("answers", json))
                error = tr(lang, "Score: ${result.optInt("correct")} / ${result.optInt("total")}", "Alama: ${result.optInt("correct")} / ${result.optInt("total")}")
            } catch (e: Exception) { error = problem(e, lang) }; busy = false
        } }) { Text(tr(lang, "Submit quiz", "Wasilisha jaribio")) }
    }
    if (error.isNotBlank()) Text(error)
}

@Composable
private fun ExpertList(api: NativeApi, lang: String, select: (JSONObject) -> Unit) {
    Fetch(api, "/api/experts", lang) { data, _ ->
        var search by remember { mutableStateOf("") }
        val experts = data.optJSONArray("items")?.objects().orEmpty().filter { (it.value("name") + " " + it.value("specialty") + " " + it.value("region")).contains(search, true) }
        Page {
            Heading(tr(lang, "Find an expert", "Tafuta mtaalamu"), tr(lang, "Only verified profiles can receive questions. Demonstration profiles are not available for consultation.", "Wasifu uliothibitishwa pekee unaweza kupokea maswali. Wasifu wa mfano haupatikani kwa ushauri."))
            OutlinedTextField(search, { search = it }, modifier = Modifier.fillMaxWidth(), label = { Text(tr(lang, "Search experts", "Tafuta wataalamu")) }, singleLine = true)
            if (experts.isEmpty()) Text(tr(lang, "No experts found.", "Hakuna wataalamu waliopatikana."))
            experts.forEach { expert -> ItemCard(expert.value("name"), expert.value("specialty") + " · " + expert.value("region"),
                when { expert.optInt("demo") == 1 -> tr(lang, "DEMONSTRATION PROFILE", "WASIFU WA MFANO"); expert.optInt("verified") == 1 -> tr(lang, "VERIFIED", "AMETHIBITISHWA"); else -> tr(lang, "NOT VERIFIED", "HAJATHIBITISHWA") }) { select(expert) } }
        }
    }
}

@Composable
private fun ExpertDetails(api: NativeApi, lang: String, expert: JSONObject, signedIn: Boolean, signIn: () -> Unit) {
    var subject by remember(expert) { mutableStateOf("") }; var question by remember(expert) { mutableStateOf("") }
    var message by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; val scope = rememberCoroutineScope()
    Page {
        Text(if (expert.optInt("demo") == 1) tr(lang, "DEMONSTRATION PROFILE", "WASIFU WA MFANO") else if (expert.optInt("verified") == 1) tr(lang, "VERIFIED", "AMETHIBITISHWA") else tr(lang, "NOT VERIFIED", "HAJATHIBITISHWA"), color = MaterialTheme.colorScheme.secondary)
        Heading(expert.value("name"), expert.value("specialty") + " · " + expert.value("region"))
        Text(tr(lang, "Qualifications: ", "Sifa: ") + expert.value("qualification"))
        if (expert.value("experience").isNotBlank()) Text(tr(lang, "Experience: ", "Uzoefu: ") + expert.value("experience"))
        Text(tr(lang, "Languages: ", "Lugha: ") + expert.value("languages"))
        if (expert.optInt("verified") == 1 && expert.optInt("demo") == 0) {
            Text(tr(lang, "Ask a question", "Uliza swali"), style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(subject, { subject = it }, label = { Text(tr(lang, "Subject", "Mada")) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(question, { question = it }, label = { Text(tr(lang, "Your question", "Swali lako")) }, modifier = Modifier.fillMaxWidth(), minLines = 3)
            Button(enabled = !busy, onClick = { if (!signedIn) signIn() else scope.launch {
                busy = true
                try { api.post("/api/questions", JSONObject().put("expertId", expert.optInt("id")).put("subject", subject).put("body", question)); message = tr(lang, "Question sent.", "Swali limetumwa."); subject = ""; question = "" } catch (e: Exception) { message = problem(e, lang) }; busy = false
            } }) { Text(tr(lang, "Send question", "Tuma swali")) }
        }
        if (message.isNotBlank()) Text(message)
    }
}

@Composable
private fun AuthScreen(api: NativeApi, lang: String, onSignedIn: (JSONObject) -> Unit) {
    var mode by remember { mutableStateOf("login") }; var name by remember { mutableStateOf("") }; var region by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }; var resetLink by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; val scope = rememberCoroutineScope()
    val change: (String) -> Unit = { mode = it; message = ""; password = ""; resetLink = "" }
    Page {
        Heading(when (mode) { "register" -> tr(lang, "Create your account", "Fungua akaunti yako"); "forgot" -> tr(lang, "Recover your account", "Rejesha akaunti yako"); "reset" -> tr(lang, "Choose a new password", "Chagua nenosiri jipya"); else -> tr(lang, "Welcome back", "Karibu tena") })
        if (mode == "register") {
            OutlinedTextField(name, { name = it }, label = { Text(tr(lang, "Name", "Jina")) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(region, { region = it }, label = { Text(tr(lang, "Region", "Mkoa")) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        }
        if (mode != "reset") OutlinedTextField(email, { email = it }, label = { Text(tr(lang, "Email", "Barua pepe")) }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
        if (mode == "reset") {
            Text(tr(lang, "Copy the recovery link from your email and paste it here, or paste the token.", "Nakili kiungo cha urejeshaji kutoka barua pepe na ukibandike hapa, au bandika tokeni."))
            OutlinedTextField(resetLink, { resetLink = it }, label = { Text(tr(lang, "Recovery link or token", "Kiungo au tokeni ya urejeshaji")) }, modifier = Modifier.fillMaxWidth())
        }
        if (mode != "forgot") OutlinedTextField(password, { password = it }, label = { Text(tr(lang, "Password", "Nenosiri")) }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        if (mode in listOf("register", "reset")) Text(tr(lang, "Use at least 10 characters.", "Tumia angalau herufi 10."))
        if (mode == "forgot") Text(tr(lang, "If recovery is configured, a link will be sent when the account exists.", "Ikiwa urejeshaji umewekwa, kiungo kitatumwa ikiwa akaunti ipo."))
        Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = { scope.launch {
            busy = true
            try {
                when (mode) {
                    "forgot" -> { api.post("/api/forgot-password", JSONObject().put("email", email.trim())); message = tr(lang, "If the account exists, check your email. Then choose Enter recovery link.", "Ikiwa akaunti ipo, angalia barua pepe. Kisha chagua Weka kiungo cha urejeshaji.") }
                    "reset" -> {
                        val token = api.recoveryToken(resetLink) ?: throw IllegalArgumentException("Invalid recovery link")
                        api.post("/api/reset-password", JSONObject().put("token", token).put("password", password))
                        password = ""; resetLink = ""; mode = "login"; message = tr(lang, "Password changed. Sign in again.", "Nenosiri limebadilishwa. Ingia tena.")
                    }
                    else -> {
                        val body = JSONObject().put("email", email.trim()).put("password", password)
                        if (mode == "register") body.put("name", name.trim()).put("region", region.trim())
                        api.post(if (mode == "register") "/api/register" else "/api/login", body)
                        val user = api.get("/api/me").optJSONObject("user") ?: throw IllegalStateException("Session unavailable")
                        password = ""; onSignedIn(user)
                    }
                }
            } catch (e: IllegalArgumentException) { message = tr(lang, "Enter a valid recovery link from your service or token.", "Weka kiungo halali cha urejeshaji kutoka huduma yako au tokeni.") } catch (e: Exception) { message = problem(e, lang) }; busy = false
        } }) { Text(when (mode) { "register" -> tr(lang, "Create account", "Fungua akaunti"); "forgot" -> tr(lang, "Send recovery email", "Tuma barua ya urejeshaji"); "reset" -> tr(lang, "Change password", "Badilisha nenosiri"); else -> tr(lang, "Sign in", "Ingia") }) }
        when (mode) {
            "login" -> { TextButton(onClick = { change("register") }) { Text(tr(lang, "New here? Create an account", "Mpya hapa? Fungua akaunti")) }; TextButton(onClick = { change("forgot") }) { Text(tr(lang, "Forgot password?", "Umesahau nenosiri?")) } }
            "forgot" -> { TextButton(onClick = { change("reset") }) { Text(tr(lang, "Enter recovery link", "Weka kiungo cha urejeshaji")) }; TextButton(onClick = { change("login") }) { Text(tr(lang, "Back to sign in", "Rudi kuingia")) } }
            else -> TextButton(onClick = { change("login") }) { Text(tr(lang, "Back to sign in", "Rudi kuingia")) }
        }
        if (message.isNotBlank()) Text(message)
    }
}

@Composable
private fun AccountScreen(api: NativeApi, lang: String, user: JSONObject?, onUser: (JSONObject?) -> Unit, signIn: () -> Unit, myLearning: () -> Unit) {
    var message by remember { mutableStateOf("") }; val scope = rememberCoroutineScope()
    if (user == null) {
        Page { Heading(tr(lang, "Your account", "Akaunti yako"), tr(lang, "Sign in to see your activity.", "Ingia kuona shughuli zako.")); Button(onClick = signIn) { Text(tr(lang, "Sign in", "Ingia")) } }
        return
    }
    Fetch(api, "/api/dashboard", lang) { data, reload ->
        Page {
            Heading(user.value("name"), user.value("role"))
            OutlinedButton(onClick = myLearning) { Text(tr(lang, "My learning and orders", "Mafunzo na oda zangu")) }
            Button(onClick = { scope.launch { try { api.post("/api/logout") } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e }; api.clearSession(); onUser(null) } }) { Text(tr(lang, "Sign out", "Toka")) }
            if (message.isNotBlank()) Text(message)
            data.optJSONObject("stats")?.let { stats ->
                Text(tr(lang, "Platform overview", "Muhtasari wa mfumo"), style = MaterialTheme.typography.titleLarge)
                Text(tr(lang, "Users: ", "Watumiaji: ") + stats.optInt("users") + " · " + tr(lang, "Published resources: ", "Nyenzo zilizochapishwa: ") + stats.optInt("resources"))
                Text(tr(lang, "Verified experts: ", "Wataalamu waliothibitishwa: ") + stats.optInt("experts") + " · " + tr(lang, "Pending profiles: ", "Wasifu unaosubiri: ") + stats.optInt("pending"))
            }
            Text(tr(lang, "Your questions", "Maswali yako"), style = MaterialTheme.typography.titleLarge)
            val questions = data.optJSONArray("questions")?.objects().orEmpty()
            if (questions.isEmpty()) Text(tr(lang, "No questions yet.", "Bado hakuna maswali."))
            questions.forEach { question ->
                Text(question.value("subject"), fontWeight = FontWeight.SemiBold)
                Text(question.value("response").ifBlank { tr(lang, "Awaiting response", "Inasubiri jibu") })
            }
            Text(tr(lang, "Training registrations", "Usajili wa mafunzo"), style = MaterialTheme.typography.titleLarge)
            val registrations = data.optJSONArray("registrations")?.objects().orEmpty()
            if (registrations.isEmpty()) Text(tr(lang, "No registrations yet.", "Bado hakuna usajili."))
            registrations.forEach { Text(it.value("title")) }
            val inbox = data.optJSONArray("inbox")?.objects().orEmpty()
            if (inbox.isNotEmpty()) {
                Text(tr(lang, "Questions for you", "Maswali kwako"), style = MaterialTheme.typography.titleLarge)
                inbox.forEach { ExpertReply(api, lang, it, reload) }
            }
            if (user.value("role") in listOf("farmer", "expert")) ExpertApplication(api, lang, data.optJSONObject("expertProfile"), reload)

        }
    }
}

@Composable
private fun ExpertApplication(api: NativeApi, lang: String, profile: JSONObject?, reload: () -> Unit) {
    if (profile?.optInt("demo") == 1) return
    var expanded by remember { mutableStateOf(false) }
    var specialty by remember(profile) { mutableStateOf(profile?.value("specialty").orEmpty()) }
    var region by remember(profile) { mutableStateOf(profile?.value("region").orEmpty()) }
    var qualification by remember(profile) { mutableStateOf(profile?.value("qualification").orEmpty()) }
    var languages by remember(profile) { mutableStateOf(profile?.value("languages").orEmpty()) }
    var experience by remember(profile) { mutableStateOf(profile?.value("experience").orEmpty()) }
    var availability by remember(profile) { mutableStateOf(profile?.value("availability").orEmpty()) }
    var message by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; val scope = rememberCoroutineScope()
    Text(tr(lang, "Expert application", "Ombi la mtaalamu"), style = MaterialTheme.typography.titleLarge)
    Text(tr(lang, "Your profile appears publicly. Updating professional details requires verification again.", "Wasifu wako utaonekana hadharani. Kubadilisha taarifa za kitaaluma kunahitaji uthibitisho upya."))
    OutlinedButton(onClick = { expanded = !expanded }) { Text(if (expanded) tr(lang, "Close", "Funga") else tr(lang, "Edit application", "Hariri ombi")) }
    if (expanded) {
        OutlinedTextField(specialty, { specialty = it }, label = { Text(tr(lang, "Specialisation", "Utaalamu")) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(region, { region = it }, label = { Text(tr(lang, "Region", "Mkoa")) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(qualification, { qualification = it }, label = { Text(tr(lang, "Qualifications", "Sifa")) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(languages, { languages = it }, label = { Text(tr(lang, "Languages", "Lugha")) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(experience, { experience = it }, label = { Text(tr(lang, "Experience", "Uzoefu")) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(availability, { availability = it }, label = { Text(tr(lang, "Availability", "Upatikanaji")) }, modifier = Modifier.fillMaxWidth())
        Button(enabled = !busy, onClick = { scope.launch {
            busy = true
            try { api.post("/api/expert-application", JSONObject().put("specialty", specialty).put("region", region).put("qualification", qualification).put("languages", languages).put("experience", experience).put("availability", availability)); reload() }
            catch (e: Exception) { message = problem(e, lang) }; busy = false
        } }) { Text(tr(lang, "Submit for review", "Wasilisha kwa ukaguzi")) }
    }
    Message(message)
}

@Composable
private fun ExpertReply(api: NativeApi, lang: String, question: JSONObject, reload: () -> Unit) {
    var reply by remember(question) { mutableStateOf(question.value("response")) }; var message by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; val scope = rememberCoroutineScope()
    Text(question.value("subject"), style = MaterialTheme.typography.titleMedium)
    Text(question.value("body"))
    OutlinedTextField(reply, { reply = it }, label = { Text(tr(lang, "Response", "Jibu")) }, modifier = Modifier.fillMaxWidth(), minLines = 2)
    OutlinedButton(enabled = !busy, onClick = { scope.launch { busy = true; try { api.post("/api/questions/${question.optInt("id")}/respond", JSONObject().put("response", reply)); reload() } catch (e: Exception) { message = problem(e, lang) }; busy = false } }) { Text(tr(lang, "Send response", "Tuma jibu")) }
    Message(message)
}

@Composable
private fun MyLearning(api: NativeApi, lang: String, signedIn: Boolean, signIn: () -> Unit, select: (Int) -> Unit) {
    if (!signedIn) { Page { Heading(tr(lang, "My learning", "Mafunzo yangu")); Button(onClick = signIn) { Text(tr(lang, "Sign in", "Ingia")) } }; return }
    var orders by remember { mutableStateOf<List<JSONObject>>(emptyList()) }; var orderError by remember { mutableStateOf("") }; var refresh by remember { mutableIntStateOf(0) }; var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope(); val context = LocalView.current.context
    LaunchedEffect(api, refresh) { try { orders = api.get("/api/payments/orders").optJSONArray("items")?.objects().orEmpty() } catch (e: Exception) { orderError = problem(e, lang) } }
    Fetch(api, "/api/lms/enrolled", lang) { data, reloadCourses ->
        val courses = data.optJSONArray("items")?.objects().orEmpty()
        Page {
            Heading(tr(lang, "My learning", "Mafunzo yangu"))
            if (courses.isEmpty()) Text(tr(lang, "You have no active course access yet.", "Bado huna ufikiaji wa kozi."))
            courses.forEach { c -> ItemCard(c.localized("title", lang), c.localized("subtitle", lang), onClick = { select(c.optInt("id")) }) }
            Text(tr(lang, "Payment orders", "Oda za malipo"), style = MaterialTheme.typography.titleLarge)
            Text(tr(lang, "Subscriptions do not renew automatically.", "Usajili haujisasishi wenyewe."))
            if (orders.isEmpty()) Text(tr(lang, "No payment orders.", "Hakuna oda za malipo."))
            orders.forEach { order ->
                val ref = order.value("ref"); val safe = ref.matches(Regex("[a-f0-9]{32}")); val status = order.value("status")
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tr(lang, "Course", "Kozi") + " #${order.optInt("course_id")} · TZS ${order.optInt("amount")}", style = MaterialTheme.typography.titleMedium)
                        Text((if (order.value("kind") == "subscription") tr(lang, "30-day subscription", "Usajili wa siku 30") else tr(lang, "One-time purchase", "Ununuzi wa mara moja")) + " · " + status)
                        val expiry = order.value("expires_at_ms").toLongOrNull()
                        if (expiry != null) Text(tr(lang, "Expires: ", "Inaisha: ") + java.text.DateFormat.getDateInstance().format(java.util.Date(expiry)))
                        if (status == "pending" && safe) {
                            OutlinedButton(enabled = !busy, onClick = { scope.launch {
                                busy = true
                                try { val result = api.post("/api/payments/orders/$ref/verify"); orderError = tr(lang, "Payment status: ", "Hali ya malipo: ") + result.value("status"); refresh++; reloadCourses() }
                                catch (e: Exception) { orderError = problem(e, lang) }; busy = false
                            } }) { Text(tr(lang, "Check payment", "Angalia malipo")) }
                            OutlinedButton(enabled = !busy, onClick = { scope.launch {
                                busy = true
                                try { val url = api.post("/api/payments/orders/$ref/resume").value("url"); if (!NativeApi.dpoUrl(url)) throw IllegalStateException("Invalid payment destination"); context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                catch (e: Exception) { orderError = problem(e, lang) }; busy = false
                            } }) { Text(tr(lang, "Resume checkout", "Endelea na malipo")) }
                        }
                    }
                }
            }
            if (orderError.isNotBlank()) Text(orderError)
        }
    }
}
