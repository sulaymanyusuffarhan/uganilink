@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package tz.uganilink.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private fun fields(source: JSONObject, keys: List<String>) = keys.associateWith { source.value(it) }
private fun payload(values: Map<String, String>): JSONObject = JSONObject().also { j -> values.forEach { (k, v) -> j.put(k, v) } }

@Composable
private fun EditableFields(values: MutableMap<String, String>, keys: List<Pair<String, String>>) {
    keys.forEach { (key, label) ->
        OutlinedTextField(value = values[key].orEmpty(), onValueChange = { values[key] = it }, label = { Text(label) }, modifier = Modifier.fillMaxWidth(), maxLines = if (key.contains("body") || key.contains("description") || key.contains("objectives")) 8 else 3)
    }
}

/** A confirmation is required for state-changing moderation and review actions. */
@Composable
private fun Action(label: String, lang: String, confirm: Boolean = false, enabled: Boolean = true, action: suspend () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var ask by remember { mutableStateOf(false) }
    fun execute() { scope.launch { busy = true; error = ""; try { action() } catch (e: Exception) { error = problem(e, lang) } finally { busy = false } } }
    OutlinedButton(enabled = enabled && !busy, onClick = { if (confirm) ask = true else execute() }) { Text(if (busy) tr(lang, "Working…", "Inachakata…") else label) }
    if (error.isNotBlank()) Message(error)
    if (ask) AlertDialog(onDismissRequest = { ask = false }, title = { Text(label) }, text = { Text(tr(lang, "Confirm this change?", "Thibitisha mabadiliko haya?")) }, confirmButton = { TextButton(onClick = { ask = false; execute() }) { Text(tr(lang, "Confirm", "Thibitisha")) } }, dismissButton = { TextButton(onClick = { ask = false }) { Text(tr(lang, "Cancel", "Ghairi")) } })
}

@Composable
fun ManagementCourses(api: NativeApi, lang: String, openCourse: (Int) -> Unit) {
    var title by remember { mutableStateOf("") }
    Fetch(api, "/api/lms/mine", lang) { data, reload -> Page {
        Heading(tr(lang, "Course authoring", "Uundaji wa kozi"), tr(lang, "Create a draft or edit an existing course.", "Tengeneza rasimu au hariri kozi iliyopo."))
        OutlinedTextField(title, { title = it }, label = { Text(tr(lang, "New course title", "Jina la kozi mpya")) }, modifier = Modifier.fillMaxWidth())
        Action(tr(lang, "Create draft", "Tengeneza rasimu"), lang) { val result = api.post("/api/lms/courses", JSONObject().put("title", title)); title = ""; openCourse(result.optInt("id")) }
        data.optJSONArray("items")?.objects().orEmpty().forEach { c -> ItemCard(c.value("title"), c.value("subtitle"), c.value("status")) { openCourse(c.optInt("id")) } }
    } }
}

private val courseFields = listOf("title" to "Title / Jina", "title_sw" to "Title · Kiswahili", "subtitle" to "Subtitle / Kichwa kidogo", "subtitle_sw" to "Subtitle · Kiswahili", "description" to "Description / Maelezo", "description_sw" to "Description · Kiswahili", "objectives" to "Objectives / Malengo", "objectives_sw" to "Objectives · Kiswahili", "prerequisites" to "Prerequisites / Mahitaji", "prerequisites_sw" to "Prerequisites · Kiswahili", "audience" to "Intended learners / Walengwa", "audience_sw" to "Intended learners · Kiswahili", "category" to "Category / Kategoria", "language" to "Language: English or Kiswahili", "level" to "Level: Beginner, Intermediate, Advanced", "one_time_price" to "One-time price · TZS", "subscription_price" to "30-day price · TZS")

@Composable
fun ManagementCourse(api: NativeApi, lang: String, id: Int, admin: Boolean, section: (Int) -> Unit, lesson: (Int) -> Unit) {
    var newSection by remember(id) { mutableStateOf("") }
    var notice by remember(id) { mutableStateOf("") }
    Fetch(api, "/api/lms/courses/$id", lang) { data, reload ->
        val course = data.optJSONObject("course") ?: JSONObject()
        val status = course.value("status")
        val values = remember(course) { mutableStateMapOf<String, String>().apply { putAll(fields(course, courseFields.map { it.first })) } }
        var reviewed by remember(course) { mutableStateOf(false) }
        Page {
            Heading(tr(lang, "Edit course", "Hariri kozi"), "${course.value("title")} · $status")
            if (!data.optBoolean("canManage")) { Text(tr(lang, "You cannot manage this course.", "Huwezi kusimamia kozi hii.")); return@Page }
            Text(tr(lang, "Translation status: ", "Hali ya tafsiri: ") + course.value("translation_source"))
            if (notice.isNotBlank()) Text(notice)
            if (status == "draft") {
                EditableFields(values, courseFields)
                Row { Checkbox(reviewed, { reviewed = it }); Text(tr(lang, "I reviewed the translations", "Nimekagua tafsiri")) }
                Action(tr(lang, "Save course", "Hifadhi kozi"), lang) {
                    val body = payload(values).put("translation_reviewed", reviewed)
                    for (key in listOf("one_time_price", "subscription_price")) body.put(key, values[key]?.toIntOrNull() ?: -1)
                    val result = api.patch("/api/lms/courses/$id", body)
                    notice = result.value("warning")
                    reload()
                }
                Text(tr(lang, "Sections and lessons", "Sehemu na masomo"), style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(newSection, { newSection = it }, label = { Text(tr(lang, "New section title", "Jina la sehemu mpya")) }, modifier = Modifier.fillMaxWidth())
                Action(tr(lang, "Add section", "Ongeza sehemu"), lang) { api.post("/api/lms/courses/$id/sections", JSONObject().put("title", newSection)); newSection = ""; reload() }
            } else Text(tr(lang, "Editing requires returning the course to draft.", "Ili kuhariri, rudisha kozi kuwa rasimu."))
            data.optJSONArray("sections")?.objects().orEmpty().forEach { s ->
                ItemCard(s.value("title"), tr(lang, "Edit section and add lessons", "Hariri sehemu na ongeza masomo")) { section(s.optInt("id")) }
                s.optJSONArray("lessons")?.objects().orEmpty().forEach { l -> ItemCard(l.value("title"), tr(lang, "Edit lesson", "Hariri somo")) { lesson(l.optInt("id")) } }
            }
            if (status == "draft") Action(tr(lang, "Submit for review", "Wasilisha kwa ukaguzi"), lang, confirm = true) { api.post("/api/lms/courses/$id/status", JSONObject().put("status", "review")); reload() }
            if (status == "review" && admin) Action(tr(lang, "Approve and publish", "Idhinisha na chapisha"), lang, confirm = true) { api.post("/api/lms/courses/$id/status", JSONObject().put("status", "published")); reload() }
            if (status in listOf("review", "published")) Action(tr(lang, "Return to draft", "Rudisha kuwa rasimu"), lang, confirm = true) { api.post("/api/lms/courses/$id/status", JSONObject().put("status", "draft")); reload() }
        }
    }
}

@Composable
fun ManagementSection(api: NativeApi, lang: String, courseId: Int, sectionId: Int) {
    Fetch(api, "/api/lms/courses/$courseId", lang) { data, reload ->
        val section = data.optJSONArray("sections")?.objects()?.firstOrNull { it.optInt("id") == sectionId } ?: JSONObject()
        val values = remember(section) { mutableStateMapOf<String, String>().apply { putAll(fields(section, listOf("title", "title_sw"))) } }
        var reviewed by remember(section) { mutableStateOf(false) }; var title by remember(sectionId) { mutableStateOf("") }
        Page {
            Heading(tr(lang, "Edit section", "Hariri sehemu"), tr(lang, "Changes are allowed only in a draft.", "Mabadiliko yanaruhusiwa kwenye rasimu pekee."))
            Text(tr(lang, "Translation status: ", "Hali ya tafsiri: ") + section.value("translation_source"))
            EditableFields(values, listOf("title" to "Title / Jina", "title_sw" to "Title · Kiswahili"))
            Row { Checkbox(reviewed, { reviewed = it }); Text(tr(lang, "I reviewed the translation", "Nimekagua tafsiri")) }
            Action(tr(lang, "Save section", "Hifadhi sehemu"), lang) { api.patch("/api/lms/courses/$courseId/sections/$sectionId", payload(values).put("translation_reviewed", reviewed)); reload() }
            OutlinedTextField(title, { title = it }, label = { Text(tr(lang, "New lesson title", "Jina la somo jipya")) }, modifier = Modifier.fillMaxWidth())
            Action(tr(lang, "Add lesson", "Ongeza somo"), lang) { api.post("/api/lms/courses/$courseId/sections/$sectionId/lessons", JSONObject().put("title", title)); title = ""; reload() }
        }
    }
}

@Composable
fun ManagementLesson(api: NativeApi, lang: String, courseId: Int, lessonId: Int) {
    val path = "/api/lms/courses/$courseId/lessons/$lessonId"
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    var uploadMessage by remember { mutableStateOf("") }; var uploading by remember { mutableStateOf(false) }
    var uploadedId by remember { mutableStateOf("") }; var videoUpload by remember { mutableStateOf(true) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { uploading = true; uploadMessage = ""; try {
            val result = api.upload(videoUpload) { context.contentResolver.openInputStream(uri) }
            uploadedId = result.value("id").ifBlank { result.value("url").substringAfterLast('/') }
            uploadMessage = tr(lang, "Uploaded. Enter this ID in the matching field and save: ", "Imepakiwa. Weka nambari hii kwenye sehemu husika na uhifadhi: ") + uploadedId
        } catch (e: Exception) { uploadMessage = problem(e, lang) } finally { uploading = false } }
    }
    Fetch(api, path, lang) { data, reload ->
        val lesson = data.optJSONObject("lesson") ?: JSONObject()
        val keys = listOf("title" to "Title / Jina", "title_sw" to "Title · Kiswahili", "body" to "Lesson text / Maandishi", "body_sw" to "Lesson text · Kiswahili", "media_id" to "Video ID / Nambari ya video", "resource_id" to "Resource ID / Nambari ya nyenzo")
        val values = remember(lesson) { mutableStateMapOf<String, String>().apply { putAll(fields(lesson, keys.map { it.first })) } }
        var reviewed by remember(lesson) { mutableStateOf(false) }
        Page {
            Heading(tr(lang, "Edit lesson", "Hariri somo"), tr(lang, "Draft courses only. Uploaded media must be saved to the lesson.", "Kozi za rasimu pekee. Hifadhi faili kwenye somo."))
            Text(tr(lang, "Translation status: ", "Hali ya tafsiri: ") + lesson.value("translation_source"))
            EditableFields(values, keys)
            Row { Checkbox(reviewed, { reviewed = it }); Text(tr(lang, "I reviewed the translations", "Nimekagua tafsiri")) }
            Action(tr(lang, "Save lesson", "Hifadhi somo"), lang) { api.patch(path, payload(values).put("translation_reviewed", reviewed)); reload() }
            OutlinedButton(enabled = !uploading, onClick = { videoUpload = true; picker.launch(arrayOf("video/mp4")) }) { Text(tr(lang, "Upload MP4 video", "Pakia video ya MP4")) }
            OutlinedButton(enabled = !uploading, onClick = { videoUpload = false; picker.launch(arrayOf("application/pdf", "image/png", "image/jpeg")) }) { Text(tr(lang, "Upload resource", "Pakia nyenzo")) }
            if (uploading) Text(tr(lang, "Uploading…", "Inapakia…"))
            if (uploadMessage.isNotBlank()) Text(uploadMessage)
            CaptionEditor(api, lang, path)
            QuizEditor(api, lang, path)
        }
    }
}

@Composable
private fun CaptionEditor(api: NativeApi, lang: String, path: String) {
    var language by remember { mutableStateOf("en") }; var body by remember { mutableStateOf("") }; var status by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr(lang, "WebVTT captions", "Manukuu ya WebVTT"), style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("en", "sw").forEach { code -> FilterChip(selected = language == code, onClick = { language = code; body = ""; status = "" }, label = { Text(if (code == "en") "English" else "Kiswahili") }) }
        }
        OutlinedButton(onClick = { val selected = language; scope.launch { try {
            // The endpoint returns plain WebVTT rather than JSON.
            val parts = path.split('/'); val loaded = api.captions(parts[4].toInt(), parts[6].toInt(), selected)
            if (language == selected) { body = loaded; status = "" }
        } catch (e: Exception) { if (language == selected) status = problem(e, lang) } } }) { Text(tr(lang, "Load existing captions", "Pakia manukuu yaliyopo")) }
        OutlinedTextField(body, { body = it }, label = { Text("WebVTT") }, modifier = Modifier.fillMaxWidth(), minLines = 4, maxLines = 12)
        Action(tr(lang, "Save captions", "Hifadhi manukuu"), lang) { api.put("$path/captions/$language", JSONObject().put("body", body)); status = tr(lang, "Saved.", "Imehifadhiwa.") }
        Action(tr(lang, "Delete captions", "Futa manukuu"), lang, confirm = true) { api.delete("$path/captions/$language"); body = ""; status = tr(lang, "Deleted.", "Yamefutwa.") }
        if (status.isNotBlank()) Text(status)
    }
}

@Composable
private fun QuizEditor(api: NativeApi, lang: String, path: String) {
    var revision by remember(path) { mutableIntStateOf(0) }
    var data by remember(path) { mutableStateOf<JSONObject?>(null) }
    var error by remember(path) { mutableStateOf("") }
    LaunchedEffect(api, path, revision) {
        error = ""; data = null
        try { data = api.get("$path/quiz") } catch (e: Exception) { error = problem(e, lang) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr(lang, "Quiz questions", "Maswali ya jaribio"), style = MaterialTheme.typography.titleLarge)
        if (error.isNotBlank()) { Message(error); OutlinedButton(onClick = { revision++ }) { Text(tr(lang, "Try again", "Jaribu tena")) } }
        val current = data
        if (current == null && error.isBlank()) CircularProgressIndicator()
        if (current != null) {
            current.optJSONArray("questions")?.objects().orEmpty().forEach { question -> QuizForm(api, lang, path, question) { revision++ } }
            Text(tr(lang, "New question", "Swali jipya"), style = MaterialTheme.typography.titleMedium)
            QuizForm(api, lang, path, null) { revision++ }
        }
    }
}

@Composable
private fun QuizForm(api: NativeApi, lang: String, path: String, question: JSONObject?, reload: () -> Unit) {
    var text by remember(question) { mutableStateOf(question?.value("question").orEmpty()) }
    var textSw by remember(question) { mutableStateOf(question?.value("question_sw").orEmpty()) }
    fun options(key: String): String = question?.optJSONArray(key)?.let { a -> (0 until a.length()).joinToString("\n") { a.optString(it) } }.orEmpty()
    var opts by remember(question) { mutableStateOf(options("options")) }
    var optsSw by remember(question) { mutableStateOf(options("options_sw")) }
    var correct by remember(question) { mutableStateOf(((question?.optInt("correct_index") ?: 0) + 1).toString()) }
    var reviewed by remember(question) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (question != null) Text(tr(lang, "Existing question", "Swali lililopo") + " · " + question.value("translation_source"))
        OutlinedTextField(text, { text = it }, label = { Text(tr(lang, "Question", "Swali")) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(textSw, { textSw = it }, label = { Text("Question · Kiswahili") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(opts, { opts = it }, label = { Text(tr(lang, "Options, one per line (2–6)", "Chaguo, moja kwa kila mstari (2–6)")) }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        OutlinedTextField(optsSw, { optsSw = it }, label = { Text("Options · Kiswahili") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        OutlinedTextField(correct, { correct = it }, label = { Text(tr(lang, "Correct option number (starting at 1)", "Nambari ya jibu sahihi (kuanzia 1)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        Row { Checkbox(reviewed, { reviewed = it }); Text(tr(lang, "I reviewed the translations and answer", "Nimekagua tafsiri na jibu")) }
        Action(if (question == null) tr(lang, "Add question", "Ongeza swali") else tr(lang, "Save question", "Hifadhi swali"), lang) {
            val choices = opts.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val translated = if (optsSw.isBlank()) emptyList() else optsSw.lines().map { it.trim() }
            val body = JSONObject().put("question", text).put("question_sw", textSw).put("options", JSONArray(choices)).put("options_sw", JSONArray(translated)).put("correct_index", (correct.toIntOrNull() ?: 0) - 1).put("translation_reviewed", reviewed)
            if (question == null) api.post("$path/quiz", body) else api.patch("$path/quiz/${question.optInt("id")}", body)
            reload()
        }
        if (question != null) Action(tr(lang, "Delete question", "Futa swali"), lang, confirm = true) { api.delete("$path/quiz/${question.optInt("id")}"); reload() }
        HorizontalDivider()
    }
}

@Composable
fun Administration(api: NativeApi, lang: String, superadmin: Boolean) {
    var tab by remember { mutableStateOf("content") }
    Fetch(api, "/api/dashboard", lang) { data, reload -> Page {
        Heading(tr(lang, "Administration", "Usimamizi"), tr(lang, "Review changes carefully. Permissions are checked by the server.", "Kagua mabadiliko kwa makini. Seva hukagua ruhusa."))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("content" to tr(lang, "Content", "Maudhui"), "experts" to tr(lang, "Experts", "Wataalamu"), "users" to tr(lang, "Users", "Watumiaji"), "site" to tr(lang, "Site", "Tovuti")).forEach { (key, label) -> FilterChip(selected = tab == key, onClick = { tab = key }, label = { Text(label) }) }
        }
        when (tab) {
            "content" -> data.optJSONArray("content")?.objects().orEmpty().forEach { item -> AdminContent(api, lang, item, reload) }
            "experts" -> data.optJSONArray("experts")?.objects().orEmpty().forEach { expert ->
                Text("${expert.value("name")} · ${expert.value("specialty")} · ${expert.value("region")}", style = MaterialTheme.typography.titleMedium)
                Text(expert.value("qualification")); Text(tr(lang, "Verified: ", "Imethibitishwa: ") + (expert.optInt("verified") == 1))
                if (expert.optInt("demo") == 1) Text(tr(lang, "Demonstration profile", "Wasifu wa mfano")) else {
                    val verify = expert.optInt("verified") != 1
                    Action(if (verify) tr(lang, "Verify expert", "Thibitisha mtaalamu") else tr(lang, "Remove verification", "Ondoa uthibitisho"), lang, confirm = true) { api.patch("/api/experts/${expert.optInt("id")}", JSONObject().put("verified", verify)); reload() }
                }
                HorizontalDivider()
            }
            "users" -> data.optJSONArray("users")?.objects().orEmpty().forEach { user ->
                Text("${user.value("name")} · ${user.value("email")} · ${user.value("role")}")
                if (superadmin && user.value("role") != "superadmin") AdminRole(api, lang, user, reload)
                HorizontalDivider()
            }
            "site" -> SiteEditor(api, lang)
        }
    } }
}

@Composable
private fun AdminContent(api: NativeApi, lang: String, item: JSONObject, reload: () -> Unit) {
    val keys = listOf("title" to "Title / Jina", "title_sw" to "Title · Kiswahili", "description" to "Description / Maelezo", "description_sw" to "Description · Kiswahili", "category" to "Category / Kategoria", "crop" to "Crop / Zao", "language" to "Language: English or Kiswahili", "format" to "Format / Muundo")
    val values = remember(item) { mutableStateMapOf<String, String>().apply { putAll(fields(item, keys.map { it.first })) } }
    var expanded by remember(item) { mutableStateOf(false) }; var reviewed by remember(item) { mutableStateOf(false) }
    Column {
        Text("${item.value("title")} · ${item.value("type")} · ${item.value("status")}", style = MaterialTheme.typography.titleMedium)
        Text("Translation: ${item.value("translation_source")}" + if (item.optInt("demo") == 1) " · DEMO" else "")
        TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) tr(lang, "Close", "Funga") else tr(lang, "Edit and review", "Hariri na kagua")) }
        if (expanded) {
            EditableFields(values, keys)
            Row { Checkbox(reviewed, { reviewed = it }); Text(tr(lang, "I reviewed translations", "Nimekagua tafsiri")) }
            Action(tr(lang, "Save content", "Hifadhi maudhui"), lang) { api.patch("/api/content/${item.optInt("id")}", payload(values).put("translation_reviewed", reviewed)); reload() }
            listOf("draft", "review", "published", "archived").filter { it != item.value("status") }.forEach { status ->
                Action(tr(lang, "Set status: ", "Weka hali: ") + status, lang, confirm = true) { api.patch("/api/content/${item.optInt("id")}", JSONObject().put("status", status)); reload() }
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun AdminRole(api: NativeApi, lang: String, user: JSONObject, reload: () -> Unit) {
    var role by remember(user) { mutableStateOf(user.value("role")) }
    Column {
        Text(tr(lang, "Choose role", "Chagua jukumu"))
        listOf("farmer", "agent", "trainer", "researcher", "expert", "admin").forEach { r -> Row { RadioButton(selected = role == r, onClick = { role = r }); Text(r) } }
        Action(tr(lang, "Change role", "Badilisha jukumu"), lang, confirm = true, enabled = role != user.value("role")) { api.patch("/api/users/${user.optInt("id")}/role", JSONObject().put("role", role)); reload() }
    }
}

@Composable
private fun SiteEditor(api: NativeApi, lang: String) {
    var language by remember { mutableStateOf("en") }; var key by remember { mutableStateOf("") }; var value by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<JSONObject>>(emptyList()) }; var error by remember { mutableStateOf("") }; var revision by remember { mutableIntStateOf(0) }
    LaunchedEffect(api, language, revision) {
        try { entries = api.get("/api/site-content?language=$language").optJSONArray("items")?.objects().orEmpty(); error = "" }
        catch (e: Exception) { entries = emptyList(); error = problem(e, lang) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr(lang, "Edit a site-content key. Changes affect the website; review links and translations first. The list contains saved overrides, not all possible keys.", "Hariri ufunguo wa maudhui. Mabadiliko yanaathiri tovuti; kagua viungo na tafsiri kwanza. Orodha ina mabadiliko yaliyohifadhiwa tu."))
        Row { listOf("en", "sw").forEach { code -> FilterChip(selected = language == code, onClick = { language = code; value = "" }, label = { Text(code) }) } }
        if (error.isNotBlank()) Message(error)
        OutlinedTextField(key, { key = it }, label = { Text(tr(lang, "Content key", "Ufunguo wa maudhui")) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value, { value = it }, label = { Text(tr(lang, "Value", "Thamani")) }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        Action(tr(lang, "Save site content", "Hifadhi maudhui ya tovuti"), lang, confirm = true) { api.put("/api/site-content", JSONObject().put("key", key).put("language", language).put("value", value)); revision++ }
        Action(tr(lang, "Reset site content", "Rejesha maudhui ya tovuti"), lang, confirm = true) { api.delete("/api/site-content", JSONObject().put("key", key).put("language", language)); value = ""; revision++ }
        Text(tr(lang, "Saved overrides", "Mabadiliko yaliyohifadhiwa"), style = MaterialTheme.typography.titleMedium)
        entries.forEach { item -> TextButton(onClick = { key = item.value("key"); value = item.value("value") }) { Text(item.value("key")) } }
    }
}
