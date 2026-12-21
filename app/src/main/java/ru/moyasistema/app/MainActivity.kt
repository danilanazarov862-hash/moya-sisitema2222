package ru.moyasistema.app

import android.Manifest
import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlin.random.Random

private val Context.moyaStore by preferencesDataStore(name = "moya_sistema_v3")
private val Context.legacyStore by preferencesDataStore(name = "moya_sistema")
private val LEGACY_STATE_KEY = stringPreferencesKey("state_v2")
private val LEGACY_STATE_KEY_1 = stringPreferencesKey("state_v1")
private val STATE_KEY = stringPreferencesKey("complete_state_v3")

private val Bg = Color(0xFF0D0B13)
private val Surface1 = Color(0xFF191523)
private val Surface2 = Color(0xFF211B2E)
private val Gold = Color(0xFFFFB84D)
private val Purple = Color(0xFFB99AFF)
private val Purple2 = Color(0xFF8F69D6)
private val Muted = Color(0xFFAAA1B9)
private val Good = Color(0xFF87D8B0)
private val Warn = Color(0xFFFFC078)

private data class DailyTask(val id: Long, val title: String, val done: Boolean = false, val rewarded: Boolean = false)
private data class DayRecord(val date: String, val completed: Int, val total: Int, val recovery: Boolean)
private data class WeightPoint(val id: Long, val value: Double, val date: String)
private data class BodyPoint(val id: Long, val date: String, val waist: Double, val chest: Double, val arm: Double)
private data class TrainingLog(val id: Long, val kind: String, val exercise: String, val sets: Int, val reps: Int, val kg: Double, val date: String)
private data class MealLog(val id: Long, val title: String, val calories: Int, val protein: Double, val date: String)
private data class PracticeTask(val id: Long, val title: String, val area: String, val done: Boolean = false, val rewarded: Boolean = false)
private data class CareerStep(val id: Long, val title: String, val detail: String, val done: Boolean = false, val rewarded: Boolean = false)
private data class MoneyEntry(val id: Long, val title: String, val amount: Double, val type: String, val date: String)
private data class JournalEntry(val id: Long, val title: String, val body: String, val category: String, val photo: String, val audio: String, val date: String)

private fun today() = LocalDate.now().toString()

// Единая логика внешнего состояния спутника используется и на экране «Я», и в шапке остальных разделов.
private fun characterDrawable(s: AppState): Int = when {
    s.recoveryDay || s.mood == "Отдых" || effectiveScheduleType(s) == "Выходной" -> R.drawable.char_rest
    s.mood == "Устал" -> R.drawable.char_tired
    s.mood == "Голоден" -> R.drawable.char_hungry
    s.mood == "Собран" -> R.drawable.char_focus
    s.mood == "Грусть" || s.bond <= 1 -> R.drawable.char_sad
    s.mood == "Авто" && s.hunger >= 75 -> R.drawable.char_hungry
    s.mood == "Авто" && s.energy <= 25 -> R.drawable.char_tired
    s.tasks.isNotEmpty() && s.tasks.all { it.done } -> R.drawable.char_victory
    s.tasks.count { it.done } >= 2 -> R.drawable.char_happy
    else -> R.drawable.char_idle
}

private fun effectiveShift(s: AppState): String {
    if (!s.autoShift) return s.shift
    return try {
        val anchor = LocalDate.parse(s.shiftAnchorDate)
        val monday = LocalDate.now().with(java.time.DayOfWeek.MONDAY)
        val weeks = java.time.temporal.ChronoUnit.WEEKS.between(anchor, monday)
        val base = if (s.shift == "Вторая") "Вторая" else "Дневная"
        if (Math.floorMod(weeks, 2L) == 0L) base else if (base == "Дневная") "Вторая" else "Дневная"
    } catch (_: Exception) { if (s.shift == "Выходной") "Дневная" else s.shift }
}

private fun effectiveScheduleType(s: AppState): String {
    if (!s.autoWorkCycle) return effectiveShift(s)
    return try {
        val anchor = LocalDate.parse(s.workCycleAnchorDate)
        val days = java.time.temporal.ChronoUnit.DAYS.between(anchor, LocalDate.now())
        if (days < 0L) "Выходной" else if (Math.floorMod(days, 7L) < 4L) effectiveShift(s) else "Выходной"
    } catch (_: Exception) { effectiveShift(s) }
}

private fun isRestDayForDate(s: AppState, date: String): Boolean {
    if (s.recoveryDay) return true
    if (!s.autoWorkCycle) return s.shift == "Выходной"
    return try {
        val anchor = LocalDate.parse(s.workCycleAnchorDate)
        val target = LocalDate.parse(date)
        val days = java.time.temporal.ChronoUnit.DAYS.between(anchor, target)
        days < 0L || Math.floorMod(days, 7L) >= 4L
    } catch (_: Exception) { s.shift == "Выходной" }
}

private fun characterBodyDrawable(s: AppState): Int {
    val currentWeight = s.weight.replace(',', '.').toDoubleOrNull() ?: 64.0
    return when {
        currentWeight >= 68.5 -> R.drawable.char_body_70
        currentWeight >= 66.5 -> R.drawable.char_body_67
        else -> R.drawable.char_body_64
    }
}

private fun defaultDaily() = listOf(
    DailyTask(1, "Поесть по плану и набрать белок"),
    DailyTask(2, "Тренировка A/B или запланированное восстановление"),
    DailyTask(3, "10 страниц чтения или осмысленный разбор"),
    DailyTask(4, "Практика общения: один живой разговор"),
    DailyTask(5, "Записать итоги дня и подготовить завтра")
)
private fun defaultPractice() = listOf(
    PracticeTask(101, "Говорить 60 секунд на случайную тему без подготовки", "Речь"),
    PracticeTask(102, "Начать короткий разговор и задать 2 уточняющих вопроса", "Общение"),
    PracticeTask(103, "Пересказать прочитанное своими словами за 2 минуты", "Мышление"),
    PracticeTask(104, "Прочитать 10 страниц и выписать одну полезную мысль", "Мышление"),
    PracticeTask(105, "Сформулировать мнение по теме: тезис → причина → пример", "Речь"),
    PracticeTask(106, "Задать человеку открытый вопрос и внимательно выслушать ответ", "Общение"),
    PracticeTask(107, "Разобрать одну ситуацию: факты, интерпретации, вывод", "Мышление"),
    PracticeTask(108, "Выполнить 15 минут важного дела без телефона", "Дисциплина")
)
private fun defaultCareer() = listOf(
    CareerStep(201, "Разобраться в продукте", "Состав, свойства, применение и ограничения герметиков."),
    CareerStep(202, "Изучить рынок", "Сравнить 3 бренда: ассортимент, цены, упаковку и позиционирование."),
    CareerStep(203, "Понять клиента", "Записать типы покупателей, задачи и причины выбора."),
    CareerStep(204, "Освоить экономику категории", "Маржа, наценка, оборачиваемость, ABC/XYZ-анализ."),
    CareerStep(205, "Собрать мини-кейс", "Описать ассортиментную проблему и обосновать улучшение.")
)

private data class AppState(
    val dateKey: String = today(),
    val tasks: List<DailyTask> = defaultDaily(),
    val dailyHistory: List<DayRecord> = emptyList(),
    val name: String = "Даня",
    val birthday: String = "",
    val bio: String = "Твой напарник по прокачке реальной жизни.",
    val mood: String = "Авто",
    val energy: Int = 75,
    val hunger: Int = 30,
    val shift: String = "Дневная",
    val autoShift: Boolean = false,
    val shiftAnchorDate: String = today(),
    val autoWorkCycle: Boolean = false,
    val workCycleAnchorDate: String = today(),
    val recoveryDay: Boolean = false,
    val xp: Int = 0,
    val bond: Int = 5,
    val equippedItems: List<String> = emptyList(),
    val weight: String = "64",
    val bodyFat: String = "",
    val waist: String = "",
    val chest: String = "",
    val arm: String = "",
    val calorieGoal: String = "2550",
    val proteinGoal: String = "140",
    val weights: List<WeightPoint> = emptyList(),
    val bodyMetrics: List<BodyPoint> = emptyList(),
    val trainings: List<TrainingLog> = emptyList(),
    val meals: List<MealLog> = emptyList(),
    val rewardedTrainingDays: List<String> = emptyList(),
    val practices: List<PracticeTask> = defaultPractice(),
    val careers: List<CareerStep> = defaultCareer(),
    val money: List<MoneyEntry> = emptyList(),
    val monthlyBudget: String = "0",
    val notes: List<JournalEntry> = emptyList(),
    val progressPhotos: List<String> = emptyList()
)

private fun stateToJson(s: AppState): String {
    val root = JSONObject()
    root.put("dateKey", s.dateKey).put("name", s.name).put("birthday", s.birthday).put("bio", s.bio)
        .put("mood", s.mood).put("energy", s.energy).put("hunger", s.hunger)
        .put("shift", s.shift).put("autoShift", s.autoShift).put("shiftAnchorDate", s.shiftAnchorDate)
        .put("autoWorkCycle", s.autoWorkCycle).put("workCycleAnchorDate", s.workCycleAnchorDate)
        .put("recoveryDay", s.recoveryDay).put("xp", s.xp).put("bond", s.bond)
        .put("equippedItems", JSONArray().also { a -> s.equippedItems.forEach { a.put(it) } })
        .put("weight", s.weight).put("bodyFat", s.bodyFat).put("waist", s.waist).put("chest", s.chest).put("arm", s.arm)
        .put("calorieGoal", s.calorieGoal).put("proteinGoal", s.proteinGoal).put("monthlyBudget", s.monthlyBudget)
    fun arr(items: List<JSONObject>) = JSONArray().also { a -> items.forEach { a.put(it) } }
    root.put("tasks", arr(s.tasks.map { JSONObject().put("id", it.id).put("title", it.title).put("done", it.done).put("rewarded", it.rewarded) }))
    root.put("dailyHistory", arr(s.dailyHistory.map { JSONObject().put("date", it.date).put("completed", it.completed).put("total", it.total).put("recovery", it.recovery) }))
    root.put("weights", arr(s.weights.map { JSONObject().put("id", it.id).put("value", it.value).put("date", it.date) }))
    root.put("bodyMetrics", arr(s.bodyMetrics.map { JSONObject().put("id", it.id).put("date", it.date).put("waist", it.waist).put("chest", it.chest).put("arm", it.arm) }))
    root.put("rewardedTrainingDays", JSONArray().also { a -> s.rewardedTrainingDays.forEach { a.put(it) } })
    root.put("trainings", arr(s.trainings.map { JSONObject().put("id", it.id).put("kind", it.kind).put("exercise", it.exercise).put("sets", it.sets).put("reps", it.reps).put("kg", it.kg).put("date", it.date) }))
    root.put("meals", arr(s.meals.map { JSONObject().put("id", it.id).put("title", it.title).put("calories", it.calories).put("protein", it.protein).put("date", it.date) }))
    root.put("practices", arr(s.practices.map { JSONObject().put("id", it.id).put("title", it.title).put("area", it.area).put("done", it.done).put("rewarded", it.rewarded) }))
    root.put("careers", arr(s.careers.map { JSONObject().put("id", it.id).put("title", it.title).put("detail", it.detail).put("done", it.done).put("rewarded", it.rewarded) }))
    root.put("money", arr(s.money.map { JSONObject().put("id", it.id).put("title", it.title).put("amount", it.amount).put("type", it.type).put("date", it.date) }))
    root.put("notes", arr(s.notes.map { JSONObject().put("id", it.id).put("title", it.title).put("body", it.body).put("category", it.category).put("photo", it.photo).put("audio", it.audio).put("date", it.date) }))
    root.put("progressPhotos", JSONArray().also { a -> s.progressPhotos.forEach { a.put(it) } })
    return root.toString()
}

private fun jsonToState(raw: String): AppState {
    val o = JSONObject(raw)
    fun <T> readArray(key: String, block: (JSONObject) -> T): List<T> {
        val a = o.optJSONArray(key) ?: JSONArray()
        return (0 until a.length()).mapNotNull { i -> try { block(a.getJSONObject(i)) } catch (_: Exception) { null } }
    }
    val default = AppState()
    val tasks = if (o.has("tasks")) readArray("tasks") { DailyTask(it.optLong("id"), it.optString("title"), it.optBoolean("done"), it.optBoolean("rewarded")) } else default.tasks
    val dailyHistory = readArray("dailyHistory") { DayRecord(it.optString("date"), it.optInt("completed"), it.optInt("total"), it.optBoolean("recovery")) }
    val weights = readArray("weights") { WeightPoint(it.optLong("id"), it.optDouble("value"), it.optString("date")) }
    val bodyMetrics = readArray("bodyMetrics") { BodyPoint(it.optLong("id"), it.optString("date"), it.optDouble("waist"), it.optDouble("chest"), it.optDouble("arm")) }
    val rewardArray = o.optJSONArray("rewardedTrainingDays") ?: JSONArray()
    val rewardedTrainingDays = (0 until rewardArray.length()).map { rewardArray.optString(it) }.filter { it.isNotBlank() }
    val equipmentArray = o.optJSONArray("equippedItems") ?: JSONArray()
    val equippedItems = (0 until equipmentArray.length()).map { equipmentArray.optString(it) }.filter { it.isNotBlank() }.distinct()
    val trainings = readArray("trainings") { TrainingLog(it.optLong("id"), it.optString("kind"), it.optString("exercise"), it.optInt("sets"), it.optInt("reps"), it.optDouble("kg"), it.optString("date")) }
    val meals = readArray("meals") { MealLog(it.optLong("id"), it.optString("title"), it.optInt("calories"), it.optDouble("protein"), it.optString("date")) }
    val practices = if (o.has("practices")) readArray("practices") { PracticeTask(it.optLong("id"), it.optString("title"), it.optString("area"), it.optBoolean("done"), it.optBoolean("rewarded")) } else default.practices
    val careers = if (o.has("careers")) readArray("careers") { CareerStep(it.optLong("id"), it.optString("title"), it.optString("detail"), it.optBoolean("done"), it.optBoolean("rewarded")) } else default.careers
    val money = readArray("money") { MoneyEntry(it.optLong("id"), it.optString("title"), it.optDouble("amount"), it.optString("type"), it.optString("date")) }
    val notes = readArray("notes") { JournalEntry(it.optLong("id"), it.optString("title"), it.optString("body"), it.optString("category", "Личное"), it.optString("photo"), it.optString("audio"), it.optString("date")) }
    val photoArray = o.optJSONArray("progressPhotos") ?: JSONArray()
    val photos = (0 until photoArray.length()).map { photoArray.optString(it) }.filter { it.isNotBlank() }
    return AppState(
        dateKey = o.optString("dateKey", today()), tasks = tasks, dailyHistory = dailyHistory,
        name = o.optString("name", default.name), birthday = o.optString("birthday", default.birthday), bio = o.optString("bio", default.bio),
        mood = o.optString("mood", default.mood), energy = o.optInt("energy", default.energy), hunger = o.optInt("hunger", default.hunger),
        shift = o.optString("shift", default.shift), autoShift = o.optBoolean("autoShift", false), shiftAnchorDate = o.optString("shiftAnchorDate", today()),
        autoWorkCycle = o.optBoolean("autoWorkCycle", false), workCycleAnchorDate = o.optString("workCycleAnchorDate", today()),
        recoveryDay = o.optBoolean("recoveryDay", false), xp = o.optInt("xp", 0), bond = o.optInt("bond", default.bond), equippedItems = equippedItems,
        weight = o.optString("weight", default.weight), bodyFat = o.optString("bodyFat", ""), waist = o.optString("waist", ""), chest = o.optString("chest", ""), arm = o.optString("arm", ""),
        calorieGoal = o.optString("calorieGoal", default.calorieGoal), proteinGoal = o.optString("proteinGoal", default.proteinGoal),
        weights = weights, bodyMetrics = bodyMetrics, trainings = trainings, meals = meals, rewardedTrainingDays = rewardedTrainingDays,
        practices = practices, careers = careers, money = money, monthlyBudget = o.optString("monthlyBudget", "0"), notes = notes, progressPhotos = photos
    )
}

private fun exportAppBackup(context: Context, state: AppState, uri: Uri) {
    val output = context.contentResolver.openOutputStream(uri) ?: throw IllegalStateException("Не удалось открыть файл для записи")
    ZipOutputStream(output).use { zip ->
        val root = JSONObject(stateToJson(state))
        fun addMedia(path: String, archiveName: String): String {
            if (path.isBlank()) return ""
            val source = File(path)
            val appRoot = context.filesDir.canonicalPath + File.separator
            if (!source.isFile || !source.canonicalPath.startsWith(appRoot)) return ""
            zip.putNextEntry(ZipEntry(archiveName))
            source.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
            return archiveName
        }
        val photoArray = root.optJSONArray("progressPhotos") ?: JSONArray()
        val savedPhotos = JSONArray()
        for (i in 0 until photoArray.length()) {
            val relative = addMedia(photoArray.optString(i), "media/progress_$i")
            if (relative.isNotBlank()) savedPhotos.put(relative)
        }
        root.put("progressPhotos", savedPhotos)
        val notes = root.optJSONArray("notes") ?: JSONArray()
        for (i in 0 until notes.length()) {
            val note = notes.optJSONObject(i) ?: continue
            val id = note.optLong("id", i.toLong())
            note.put("photo", addMedia(note.optString("photo"), "media/note_${id}_photo"))
            note.put("audio", addMedia(note.optString("audio"), "media/note_${id}_audio"))
        }
        zip.putNextEntry(ZipEntry("state.json"))
        zip.write(root.toString().toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }
}

private fun importAppBackup(context: Context, uri: Uri): AppState {
    val source = context.contentResolver.openInputStream(uri) ?: throw IllegalStateException("Не удалось открыть архив")
    val restoreDir = File(context.filesDir, "restored_backup_media").apply { mkdirs() }
    val mediaMap = mutableMapOf<String, String>()
    var rawState: String? = null
    ZipInputStream(source).use { zip ->
        var entry = zip.nextEntry
        while (entry != null) {
            val name = entry.name
            if (!entry.isDirectory && name == "state.json") {
                rawState = zip.readBytes().toString(Charsets.UTF_8)
            } else if (!entry.isDirectory && name.startsWith("media/") && !name.contains("..") && !name.startsWith("/")) {
                val target = File(restoreDir, name.removePrefix("media/")).canonicalFile
                val safeRoot = restoreDir.canonicalPath + File.separator
                if (target.path.startsWith(safeRoot)) {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { zip.copyTo(it) }
                    mediaMap[name] = target.absolutePath
                }
            }
            zip.closeEntry()
            entry = zip.nextEntry
        }
    }
    val root = JSONObject(rawState ?: throw IllegalArgumentException("В архиве нет state.json"))
    val photos = root.optJSONArray("progressPhotos") ?: JSONArray()
    val restoredPhotos = JSONArray()
    for (i in 0 until photos.length()) {
        val old = photos.optString(i)
        val newPath = mediaMap[old]
        if (newPath != null) restoredPhotos.put(newPath)
    }
    root.put("progressPhotos", restoredPhotos)
    val notes = root.optJSONArray("notes") ?: JSONArray()
    for (i in 0 until notes.length()) {
        val note = notes.optJSONObject(i) ?: continue
        note.put("photo", mediaMap[note.optString("photo")] ?: "")
        note.put("audio", mediaMap[note.optString("audio")] ?: "")
    }
    return jsonToState(root.toString())
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MoyaSystemApp() }
    }
}

@Composable
private fun MoyaSystemApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf(AppState()) }
    var loaded by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf("Сегодня") }

    fun save(next: AppState) {
        data = next
        scope.launch { context.moyaStore.edit { it[STATE_KEY] = stateToJson(next) } }
    }

    val exportBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) try {
            exportAppBackup(context, data, uri)
            Toast.makeText(context, "Резервная копия сохранена вместе с фото и аудио", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Ошибка экспорта: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
    val importBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            save(importAppBackup(context, uri))
            Toast.makeText(context, "Данные и вложения восстановлены", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Не удалось восстановить архив: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(Unit) {
        context.moyaStore.data.collect { prefs ->
            if (!loaded) {
                val raw = prefs[STATE_KEY]
                if (!raw.isNullOrBlank()) {
                    try { data = jsonToState(raw) } catch (_: Exception) { data = AppState() }
                } else {
                    // Migrate the first prototype's saved profile, task list and notes when possible.
                    try {
                        val oldPrefs = context.legacyStore.data.first()
                        val oldRaw = oldPrefs[LEGACY_STATE_KEY] ?: oldPrefs[LEGACY_STATE_KEY_1]
                        if (!oldRaw.isNullOrBlank()) {
                            val old = JSONObject(oldRaw)
                            val migratedTasksArray = old.optJSONArray("tasks") ?: JSONArray()
                            val migratedTasks = (0 until migratedTasksArray.length()).mapNotNull { i ->
                                try { val t = migratedTasksArray.getJSONObject(i); DailyTask(t.optLong("id", i.toLong() + 1), t.optString("title"), t.optBoolean("done"), false) } catch (_: Exception) { null }
                            }.ifEmpty { defaultDaily() }
                            data = AppState(
                                tasks = migratedTasks,
                                name = old.optString("characterName", "Даня"),
                                birthday = old.optString("birthDate", ""),
                                bio = old.optString("characterBio", "Твой напарник по прокачке реальной жизни."),
                                weight = old.optString("weight", "64")
                            )
                        }
                    } catch (_: Exception) { data = AppState() }
                }
                loaded = true
                if (data.dateKey != today()) {
                    val wasRestDay = isRestDayForDate(data, data.dateKey)
                    val missed = !wasRestDay && data.tasks.any { !it.done }
                    val dayRecord = DayRecord(data.dateKey, data.tasks.count { it.done }, data.tasks.size, wasRestDay)
                    val history = (data.dailyHistory.filterNot { it.date == data.dateKey } + dayRecord).takeLast(60)
                    save(data.copy(dateKey = today(), tasks = data.tasks.map { it.copy(done = false, rewarded = false) }, dailyHistory = history, recoveryDay = false, mood = "Авто", bond = (data.bond - if (missed) 1 else 0).coerceAtLeast(0)))
                }
            }
        }
    }

    val nav = listOf("Сегодня", "Я", "Форма", "Развитие", "Карьера", "Финансы", "Заметки")
    val navIcons = listOf(Icons.Default.Today, Icons.Default.Person, Icons.Default.FitnessCenter, Icons.Default.Psychology, Icons.Default.Work, Icons.Default.AccountBalanceWallet, Icons.Default.Edit)

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Gold, onPrimary = Bg, secondary = Purple2, background = Bg, surface = Surface1,
        onBackground = Color.White, onSurface = Color.White, error = Color(0xFFFF8181)
    )) {
        Scaffold(
            containerColor = Bg,
            bottomBar = {
                NavigationBar(containerColor = Surface1, tonalElevation = 0.dp) {
                    nav.forEachIndexed { index, label ->
                        NavigationBarItem(
                            selected = tab == label,
                            onClick = { tab = label },
                            icon = { Icon(navIcons[index], contentDescription = label, modifier = Modifier.size(19.dp)) },
                            label = { Text(label, fontSize = 8.sp, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = Purple, selectedTextColor = Purple, indicatorColor = Color(0xFF382A4F), unselectedIconColor = Muted, unselectedTextColor = Muted)
                        )
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 13.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("МОЯ СИСТЕМА", color = Purple, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Text(LocalDate.now().format(DateTimeFormatter.ofPattern("dd MMMM yyyy")), color = Muted, fontSize = 12.sp)
                    }
                    Image(
                        painter = painterResource(characterDrawable(data)),
                        contentDescription = "Спутник реагирует на твой прогресс",
                        modifier = Modifier.size(42.dp).clickable { tab = "Я" }
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text("УР. ${1 + data.xp / 100}", color = Purple, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("${data.xp % 100}/100 XP", color = Muted, fontSize = 10.sp)
                    }
                }
                Text(when (tab) {
                    "Сегодня" -> "Твой день. Твои решения."
                    "Я" -> "Твой персонаж и путь."
                    "Форма" -> "Строим сильное тело."
                    "Развитие" -> "Характер формируется делами."
                    "Карьера" -> "От производства к управлению категорией."
                    "Финансы" -> "Деньги под контролем."
                    else -> "Фиксируй важное."
                }, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold)
                Text(when (tab) {
                    "Сегодня" -> "Спутник ждёт твоего следующего действия."
                    "Я" -> "Нажми на портрет, чтобы увидеть его реакцию."
                    "Форма" -> "Фиксируй реальные данные, а не ощущения на глаз."
                    "Развитие" -> "Маленькая практика лучше абстрактного обещания."
                    "Карьера" -> "Каждый этап должен превращаться в конкретный навык или кейс."
                    "Финансы" -> "Суммы считаются из записанных операций."
                    else -> "Записи и вложения хранятся локально."
                }, color = Muted, fontSize = 11.sp)
                CompanionReminder(tab, data)

                when (tab) {
                    "Сегодня" -> TodayScreen(data, ::save)
                    "Я" -> CharacterScreen(data, ::save, { exportBackup.launch("Моя-система-backup.zip") }, { importBackup.launch(arrayOf("application/zip")) })
                    "Форма" -> FormScreen(data, ::save)
                    "Развитие" -> DevelopmentScreen(data, ::save)
                    "Карьера" -> CareerScreen(data, ::save)
                    "Финансы" -> FinanceScreen(data, ::save)
                    else -> NotesScreen(data, ::save)
                }
                Text("Локальное сохранение · без регистрации · твои данные остаются на устройстве", color = Muted, fontSize = 10.sp, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun CompanionReminder(tab: String, s: AppState) {
    val unfinished = s.tasks.count { !it.done }
    val pendingPractice = s.practices.count { !it.done }
    val pendingCareer = s.careers.count { !it.done }
    val todayMeals = s.meals.filter { it.date == today() }
    val reminder = when (tab) {
        "Сегодня" -> if (unfinished > 0) "У тебя осталось $unfinished дела. Выбери одно и закрой его — не пытайся сделать всё сразу." else "Все задачи дня закрыты. Зафиксируй результат и подготовь следующий шаг."
        "Я" -> if (s.birthday.isBlank()) "Заполни профиль и проверь состояние. Я буду отражать твой реальный прогресс." else "Проверь состояние, навыки и экипировку. Отдых тоже часть прокачки."
        "Форма" -> when { s.weights.none { it.date == today() } -> "Не забудь записать сегодняшний вес. После этого проверь питание и план тренировки."; todayMeals.isEmpty() -> "Пока нет записей питания за сегодня. Добавь приёмы пищи, чтобы видеть калории и белок."; else -> "Проверь питание и запланированную тренировку. Не работай через боль в плече." }
        "Развитие" -> if (pendingPractice > 0) "На сегодня осталось $pendingPractice упражнений. Начни с одного: речь, общение, мышление или дисциплина." else "Практика выполнена. Запиши, что получилось и что завтра попробуешь улучшить."
        "Карьера" -> if (pendingCareer > 0) "В карьерном маршруте осталось $pendingCareer шагов. Сегодня изучи один продукт или сравни конкурентов." else "Этапы маршрута закрыты. Собери результат в мини-кейс для портфолио."
        "Финансы" -> if (s.money.none { it.date == today() }) "Не забудь внести сегодняшние расходы и доходы. Даже маленькие суммы важны." else "Проверь баланс месяца и ближайший платёж по кредиту."
        else -> if (s.notes.none { it.date == today() }) "Есть мысль или наблюдение? Сохрани её в заметках, пока не забыл." else "Загляни в заметки и дополни важную мысль, если появилось продолжение."
    }
    val phrase = when (tab) {
        "Сегодня" -> "«Кучерявый, не теряй фокус. Один следующий шаг — и двигаемся дальше»."
        "Я" -> "«Я рядом. Смотри не только на уровень, но и на то, что реально изменилось»."
        "Форма" -> "«Сильное тело строится регулярно. Записывай данные и не гонись за быстрым результатом»."
        "Развитие" -> "«Уверенность тренируется. Сегодня не теория — сегодня конкретное упражнение»."
        "Карьера" -> "«Каждый изученный продукт приближает тебя к управлению категорией»."
        "Финансы" -> "«Контроль начинается с учёта. Не избегай цифр — внеси их»."
        else -> "«Не держи всё в голове. Запиши важное — вернёшься к этому позже»."
    }
    val bob by rememberInfiniteTransition(label = "companion-$tab").animateFloat(
        initialValue = -2f, targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(1450, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "companion-bob"
    )
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(painterResource(characterDrawable(s)), contentDescription = "Анимированный персонаж", modifier = Modifier.size(66.dp).graphicsLayer { translationY = bob })
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ТВОЙ НАПАРНИК", color = Purple, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text(phrase, fontSize = 12.sp, lineHeight = 17.sp)
                Text(reminder, color = Warn, fontSize = 11.sp, lineHeight = 16.sp)
            }
        }
    }
}

@Composable
private fun TodayScreen(s: AppState, save: (AppState) -> Unit) {
    var newTask by remember { mutableStateOf("") }
    var editingTaskId by remember { mutableStateOf<Long?>(null) }
    var editingTaskText by remember { mutableStateOf("") }
    val done = s.tasks.count { it.done }
    val progress = if (s.tasks.isEmpty()) 0f else done.toFloat() / s.tasks.size
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("ПРОГРЕСС ДНЯ", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                Text("$done из ${s.tasks.size} задач", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Text("${(progress * 100).roundToInt()}%", color = Purple, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(9.dp).clip(CircleShape), color = Purple, trackColor = Color(0xFF393044))
        Text("За выполнение начисляется опыт. Отмена отметки не отнимает ранее полученный опыт.", color = Muted, fontSize = 11.sp)
    }
    val currentShift = effectiveScheduleType(s)
    if (s.dailyHistory.isNotEmpty()) {
        Panel {
            Text("ИСТОРИЯ ДНЕЙ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
                s.dailyHistory.takeLast(7).forEach { day ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val ratio = if (day.total == 0) 0f else day.completed.toFloat() / day.total
                        Box(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(6.dp)).background(Surface2), contentAlignment = Alignment.BottomCenter) {
                            Box(Modifier.fillMaxWidth().fillMaxHeight(ratio.coerceIn(0f, 1f)).background(if (day.recovery) Good else Purple, RoundedCornerShape(6.dp)))
                        }
                        Text("${day.completed}/${day.total}", color = Color.White, fontSize = 9.sp)
                        Text(day.date.takeLast(5), color = Muted, fontSize = 8.sp)
                    }
                }
            }
            Text("Восстановительные дни отмечаются отдельно и не считаются провалом.", color = Muted, fontSize = 9.sp)
        }
    }
    Panel {
        Text("ГРАФИК СМЕН", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf("Дневная", "Вторая", "Выходной").forEach { shift ->
                ChoiceChip(shift, currentShift == shift) { save(s.copy(shift = shift, autoShift = false, autoWorkCycle = false)) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (s.autoShift) "Чередование недель включено" else "Автоматическое чередование выключено", color = if (s.autoShift) Good else Muted, fontSize = 11.sp)
                Text("Дневная ↔ вторая; тип этой недели берётся из выбранной смены.", color = Muted, fontSize = 10.sp)
            }
            Switch(checked = s.autoShift, onCheckedChange = { enabled ->
                val base = if (s.shift == "Вторая") "Вторая" else "Дневная"
                save(s.copy(shift = base, autoShift = enabled, shiftAnchorDate = LocalDate.now().with(java.time.DayOfWeek.MONDAY).toString()))
            })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Автоматический цикл 4/3", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("4 рабочих дня, затем 3 выходных — повторять по кругу", color = Muted, fontSize = 10.sp)
            }
            Switch(checked = s.autoWorkCycle, onCheckedChange = { enabled ->
                val base = if (s.shift == "Вторая") "Вторая" else "Дневная"
                save(s.copy(shift = base, autoWorkCycle = enabled, workCycleAnchorDate = if (enabled) today() else s.workCycleAnchorDate))
            })
        }
        if (s.autoWorkCycle) {
            LabeledField("Дата первого рабочего дня цикла (ГГГГ-ММ-ДД)", s.workCycleAnchorDate, {
                save(s.copy(workCycleAnchorDate = it))
            })
            Text("Сейчас: ${if (currentShift == "Выходной") "выходной" else "рабочий день"}. По умолчанию цикл начинается сегодня; укажи фактическую дату первого рабочего дня.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
        }
        Text(when (currentShift) {
            "Дневная" -> "Работа примерно 06:45–15:55. Не забивай на сон: ранний подъём требует раннего отбоя."
            "Вторая" -> "Работа примерно 15:20–00:40. Оставляй время на еду, зал или восстановление до смены."
            else -> "Сегодня можно восстановиться, закрыть бытовые дела и подготовить следующую неделю."
        }, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
        Text("Автоматизация чередует тип недели, но не определяет твои 4 рабочих и 3 выходных дня — отмечай выходной вручную.", color = Warn, fontSize = 10.sp, lineHeight = 15.sp)
    }
    SectionTitle("Задачи на сегодня", "Отмечай только то, что действительно сделал")
    s.tasks.forEach { task ->
        Row(Modifier.fillMaxWidth().background(Surface1, RoundedCornerShape(14.dp)).padding(start = 9.dp, end = 7.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            if (editingTaskId == task.id) {
                DarkField(editingTaskText, { editingTaskText = it }, "Название задачи", Modifier.weight(1f))
                IconButton(onClick = {
                    if (editingTaskText.isNotBlank()) save(s.copy(tasks = s.tasks.map { if (it.id == task.id) it.copy(title = editingTaskText.trim()) else it }))
                    editingTaskId = null
                }) { Icon(Icons.Default.Save, null, tint = Good) }
                IconButton(onClick = { editingTaskId = null }) { Icon(Icons.Default.Close, null, tint = Muted) }
            } else {
                Checkbox(checked = task.done, onCheckedChange = { checked ->
                    val earned = checked && !task.rewarded
                    val updated = s.tasks.map { if (it.id == task.id) it.copy(done = checked, rewarded = it.rewarded || earned) else it }
                    save(s.copy(tasks = updated, xp = s.xp + if (earned) 15 else 0, bond = s.bond + if (earned) 1 else 0))
                }, colors = CheckboxDefaults.colors(checkedColor = Purple, checkmarkColor = Bg, uncheckedColor = Muted))
                Text(task.title, modifier = Modifier.weight(1f), color = if (task.done) Muted else Color.White, fontSize = 13.sp)
                IconButton(onClick = { editingTaskId = task.id; editingTaskText = task.title }) { Icon(Icons.Default.Edit, null, tint = Purple, modifier = Modifier.size(16.dp)) }
                IconButton(onClick = { save(s.copy(tasks = s.tasks.filterNot { it.id == task.id })) }) { Icon(Icons.Default.Delete, null, tint = Muted, modifier = Modifier.size(17.dp)) }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        DarkField(newTask, { newTask = it }, "Добавить задачу", Modifier.weight(1f))
        IconButton(onClick = { if (newTask.isNotBlank()) { save(s.copy(tasks = s.tasks + DailyTask(System.currentTimeMillis(), newTask.trim()))); newTask = "" } }, modifier = Modifier.size(48.dp).background(Purple, RoundedCornerShape(13.dp))) { Icon(Icons.Default.Add, null, tint = Bg) }
    }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (s.recoveryDay) "РЕЖИМ ВОССТАНОВЛЕНИЯ" else "САМООТНОШЕНИЕ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(if (s.recoveryDay) "Сегодня восстановление — это план." else "Болезнь, боль и отдых не считаются провалом.", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Switch(checked = s.recoveryDay, onCheckedChange = { save(s.copy(recoveryDay = it, mood = if (it) "Отдых" else "Авто")) })
        }
        Text("Режим меняет реакцию персонажа. Он не обнуляет опыт и не отнимает достижения.", color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun CharacterScreen(s: AppState, save: (AppState) -> Unit, onExportBackup: () -> Unit, onImportBackup: () -> Unit) {
    var diceResult by remember { mutableStateOf<Int?>(null) }
    var tapLine by remember { mutableStateOf<String?>(null) }
    val level = 1 + s.xp / 100
    val imageId = characterDrawable(s)
    val bodyImageId = characterBodyDrawable(s)
    val line = when {
        s.recoveryDay || s.mood == "Отдых" || effectiveScheduleType(s) == "Выходной" -> "«Сегодня восстанавливаемся, браток. Умение вовремя отдохнуть — тоже дисциплина»."
        s.mood == "Устал" || (s.mood == "Авто" && s.energy <= 25) -> "«Вижу, ты вымотался. Не геройствуй через боль и недосып. Сделай минимум и восстановись»."
        s.mood == "Голоден" || (s.mood == "Авто" && s.hunger >= 75) -> "«Кучерявый, сначала нормально поешь. На пустом баке далеко не уедем»."
        s.mood == "Собран" -> "«Вот это настрой. Не думай о всей горе — сделай следующий шаг»."
        s.tasks.isNotEmpty() && s.tasks.all { it.done } -> "«Да, браток! День закрыт. От тебя я другого и не ожидал»."
        s.tasks.count { it.done } >= 2 -> "«Неплохо идёшь. Продолжай, не распыляйся»."
        s.bond <= 1 -> "«Кучерявый, мы оба знаем: ты можешь лучше. Давай без новых обещаний — просто начни»."
        else -> "«Ну что, Кучерявый, с чего начнём? Одно выполненное дело лучше десяти обещаний»."
    }
    val characterMotion = rememberInfiniteTransition(label = "character-motion")
    val bob by characterMotion.animateFloat(initialValue = 0f, targetValue = 5f, animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")
    val breath by characterMotion.animateFloat(initialValue = 1f, targetValue = 1.018f, animationSpec = infiniteRepeatable(tween(2100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath")
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("ТВОЙ ПЕРСОНАЖ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                Text(s.name, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("Уровень $level · ${s.xp} XP", color = Muted, fontSize = 12.sp)
            }
            Text("✦", color = Purple, fontSize = 30.sp)
        }
        Box(Modifier.fillMaxWidth().height(285.dp).background(Color(0xFF120F1A), RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
            Image(painterResource(bodyImageId), contentDescription = "Визуальный этап физического прогресса по текущему весу", modifier = Modifier.fillMaxHeight().width(230.dp).graphicsLayer { translationY = bob; scaleX = breath; scaleY = breath }.clickable {
                tapLine = listOf("«Я рядом, Кучерявый. Что делаем дальше?»", "«Проверил задачи? Я слежу за прогрессом».", "«Не пытайся изменить всё за день. Сделай следующий шаг».", "«Помни: отдых — часть системы, а не поражение».").random()
            })
            Column(Modifier.align(Alignment.TopEnd).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(imageId), contentDescription = "Текущее настроение персонажа", modifier = Modifier.size(72.dp))
                Text(when { s.recoveryDay -> "Отдых"; s.mood == "Устал" || (s.mood == "Авто" && s.energy <= 25) -> "Устал"; s.mood == "Голоден" || (s.mood == "Авто" && s.hunger >= 75) -> "Голоден"; else -> "Состояние" }, color = Muted, fontSize = 9.sp)
            }
        }
        Text("Внешний вид тела меняется по записанному весу: до 66,5 кг · 66,5–68,4 кг · от 68,5 кг. Это игровые этапы, а не прогноз реального состава тела.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
        Text(tapLine ?: line, fontSize = 14.sp, lineHeight = 21.sp)
        LinearProgressIndicator(progress = { (s.xp % 100) / 100f }, modifier = Modifier.fillMaxWidth().height(7.dp), color = Purple, trackColor = Color(0xFF393044))
        Text("До следующего уровня: ${100 - (s.xp % 100)} XP", color = Muted, fontSize = 11.sp)
    }
    SectionTitle("Состояние персонажа", "Выбери состояние — внешний вид и реплика изменятся")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        listOf("Авто", "Собран", "Устал", "Голоден", "Грусть", "Отдых").forEach { mood -> ChoiceChip(mood, s.mood == mood) { save(s.copy(mood = mood, recoveryDay = mood == "Отдых")) } }
    }
    Panel {
        Text("САМОЧУВСТВИЕ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text("Энергия: ${s.energy}%", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Slider(value = s.energy.toFloat(), onValueChange = { save(s.copy(energy = it.roundToInt(), mood = "Авто")) }, valueRange = 0f..100f)
        Text("Голод: ${s.hunger}%", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Slider(value = s.hunger.toFloat(), onValueChange = { save(s.copy(hunger = it.roundToInt(), mood = "Авто")) }, valueRange = 0f..100f)
        Text("В режиме «Авто» персонаж сам меняет позу при низкой энергии, сильном голоде и выполнении задач. Это самооценка, не датчики телефона.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
    }
    Panel {
        Text("ПРОФИЛЬ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        LabeledField("Имя персонажа", s.name, { save(s.copy(name = it)) })
        LabeledField("Дата рождения (ГГГГ-ММ-ДД)", s.birthday, { save(s.copy(birthday = it)) })
        val age = try { LocalDate.parse(s.birthday).takeIf { !it.isAfter(LocalDate.now()) }?.let { Period.between(it, LocalDate.now()).years } } catch (_: Exception) { null }
        Text("Возраст: ${age?.let { "$it лет" } ?: "укажи дату рождения"}", color = Muted, fontSize = 12.sp)
        LabeledField("Описание", s.bio, { save(s.copy(bio = it)) })
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            OutlinedButton(onClick = onExportBackup, modifier = Modifier.weight(1f)) { Text("Экспорт", fontSize = 11.sp) }
            OutlinedButton(onClick = onImportBackup, modifier = Modifier.weight(1f)) { Text("Импорт", fontSize = 11.sp) }
        }
        Text("Архив включает профиль, задачи, историю, заметки и вложенные фото/аудио. Импорт заменяет текущее состояние приложения.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
    }
    Panel {
        Text("ХАРАКТЕРИСТИКИ", color = Purple, fontWeight = FontWeight.Bold, fontSize = 10.sp)
        StatLine("Дисциплина", "${(s.bond * 2 + if ("bracelet" in s.equippedItems) 5 else 0).coerceAtMost(100)} / 100", "Опыт за выполненные обещания и браслет")
        StatLine("Сила", "${s.trainings.size + if ("gloves" in s.equippedItems) 5 else 0}", "Тренировки и надетые перчатки")
        StatLine("Мышление", "${s.practices.count { it.done } + if ("cloak" in s.equippedItems) 5 else 0}", "Практика и фокус от экипировки")
        StatLine("Связь с напарником", "${s.bond} очков", "Растёт за выполненные задачи, не падает за отдых")
    }
    Panel {
        Text("ИНВЕНТАРЬ И ДОСТИЖЕНИЯ", color = Purple, fontWeight = FontWeight.Bold, fontSize = 10.sp)
        val achievements = listOf(
            "Первый шаг" to (s.xp >= 15),
            "Первые 100 XP" to (s.xp >= 100),
            "Первая тренировка" to s.trainings.isNotEmpty(),
            "Системный подход" to (s.tasks.isNotEmpty() && s.tasks.all { it.done }),
            "Дневник наблюдений" to s.notes.isNotEmpty(),
            "Первый карьерный шаг" to s.careers.any { it.done }
        )
        achievements.forEach { (name, unlocked) -> Row(verticalAlignment = Alignment.CenterVertically) { Text(if (unlocked) "🏆" else "🔒", fontSize = 18.sp); Spacer(Modifier.width(9.dp)); Text(name, Modifier.weight(1f), color = if (unlocked) Color.White else Muted, fontSize = 13.sp); if (unlocked) Text("Открыто", color = Good, fontSize = 10.sp) } }
        Divider(color = Color(0xFF423650))
        Text("ИНВЕНТАРЬ И ЭКИПИРОВКА", color = Purple, fontWeight = FontWeight.Bold, fontSize = 10.sp)
        Text("Предметы открываются за реальные действия. Надетые предметы дают небольшой игровой бонус к характеристикам.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
        val gear = listOf(
            Triple("bracelet", "Браслет дисциплины", s.xp >= 100) to " +5 к дисциплине",
            Triple("gloves", "Перчатки бойца", s.trainings.size >= 5) to " +5 к силе",
            Triple("cloak", "Плащ постоянства", s.xp >= 300) to " +5 к фокусу"
        )
        gear.forEach { (item, bonus) ->
            val (id, name, unlocked) = item
            val equipped = id in s.equippedItems
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (unlocked) "✦ $name" else "🔒 $name", color = if (unlocked) Color.White else Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (unlocked) bonus.trim() else when (id) { "bracelet" -> "Откроется на 100 XP"; "gloves" -> "Откроется после 5 тренировок"; else -> "Откроется на 300 XP" }, color = Muted, fontSize = 10.sp)
                }
                if (unlocked) OutlinedButton(onClick = {
                    val updated = if (equipped) s.equippedItems - id else s.equippedItems + id
                    save(s.copy(equippedItems = updated))
                }) { Text(if (equipped) "Снять" else "Надеть", fontSize = 10.sp, color = if (equipped) Warn else Purple) }
                else Text("Закрыто", color = Muted, fontSize = 9.sp)
            }
        }
        Text("Надето: ${s.equippedItems.size} предмета", color = Muted, fontSize = 10.sp)
    }
    Panel {
        Text("СЛУЧАЙНОЕ ИСПЫТАНИЕ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text("Брось D20 и получи маленькое действие на сегодня.", color = Muted, fontSize = 12.sp)
        Button(onClick = { diceResult = Random.nextInt(1, 21) }, colors = ButtonDefaults.buttonColors(containerColor = Purple, contentColor = Bg)) { Text("Бросить D20") }
        diceResult?.let { Text("Выпало $it — ${when { it == 20 -> "легендарный бросок! Сделай важный шаг."; it >= 15 -> "сильный бросок. 15 минут на главное дело."; it >= 8 -> "обычный бросок. Убери одно отвлечение."; else -> "тихий бросок. Наведи порядок в одной мелочи." }}", fontSize = 13.sp) }
    }
}

@Composable
private fun FormScreen(s: AppState, save: (AppState) -> Unit) {
    var exercise by remember { mutableStateOf("") }
    var sets by remember { mutableStateOf("3") }
    var reps by remember { mutableStateOf("10") }
    var kg by remember { mutableStateOf("20") }
    var kind by remember { mutableStateOf("A") }
    var editingTrainingId by remember { mutableStateOf<Long?>(null) }
    var mealTitle by remember { mutableStateOf("") }
    var mealCalories by remember { mutableStateOf("") }
    var mealProtein by remember { mutableStateOf("") }
    var editingMealId by remember { mutableStateOf<Long?>(null) }
    var openedPhoto by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val dir = File(context.filesDir, "progress_photos").apply { mkdirs() }
                val target = File(dir, "progress_${System.currentTimeMillis()}.jpg")
                context.contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use { output -> input.copyTo(output) } }
                save(s.copy(progressPhotos = s.progressPhotos + target.absolutePath))
            } catch (_: Exception) { }
        }
    }
    Panel {
        Text("ТЕКУЩАЯ ФОРМА", color = Purple, fontWeight = FontWeight.Bold, fontSize = 10.sp)
        LabeledField("Вес утром, кг", s.weight, { save(s.copy(weight = it.filter { c -> c.isDigit() || c == '.' || c == ',' })) }, KeyboardType.Decimal)
        LabeledField("Жир, % (только если измеряешь)", s.bodyFat, { save(s.copy(bodyFat = it.filter { c -> c.isDigit() || c == '.' || c == ',' })) }, KeyboardType.Decimal)
        LabeledField("Талия, см (по желанию)", s.waist, { save(s.copy(waist = it.filter { c -> c.isDigit() || c == '.' || c == ',' })) }, KeyboardType.Decimal)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val value = s.weight.replace(',', '.').toDoubleOrNull()
                if (value != null && value in 30.0..250.0) {
                    val reward = if (s.weights.any { it.date == today() }) 0 else 5
                    save(s.copy(weights = s.weights + WeightPoint(System.currentTimeMillis(), value, today()), xp = s.xp + reward))
                }
            }, colors = ButtonDefaults.buttonColors(containerColor = Purple, contentColor = Bg)) { Text("Зафиксировать вес +5 XP") }
        }
        Text("Цель: 70 кг · ориентир по жиру: 13–14%", color = Purple, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(if (s.bodyFat.isBlank()) "Процент жира пока не записан — не будем его придумывать." else "Последнее введённое значение: ${s.bodyFat}% · ориентир 13–14%", color = Muted, fontSize = 11.sp)
        Text("Текущая дистанция до цели: ${((70.0 - (s.weight.replace(',', '.').toDoubleOrNull() ?: 64.0)).coerceAtLeast(0.0)).format1()} кг", color = Muted, fontSize = 12.sp)
    }
    if (s.weights.isNotEmpty()) {
        Panel {
            Text("ДИНАМИКА ВЕСА", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("Последние ${s.weights.size.coerceAtMost(14)} измерений", color = Muted, fontSize = 10.sp)
            WeightTrendChart(s.weights.takeLast(14))
            s.weights.takeLast(12).reversed().forEach { point ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(point.date, color = Muted, fontSize = 12.sp)
                    Text("${point.value.format1()} кг", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    IconButton(onClick = { save(s.copy(weights = s.weights.filterNot { it.id == point.id })) }) { Icon(Icons.Default.Delete, null, tint = Muted, modifier = Modifier.size(15.dp)) }
                }
            }
        }
    }
    Panel {
        Text("ЗАМЕРЫ ТЕЛА", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text("Записывай раз в 2–4 недели в одинаковых условиях.", color = Muted, fontSize = 10.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Column(Modifier.weight(1f)) { LabeledField("Талия, см", s.waist, { save(s.copy(waist = it.filter { c -> c.isDigit() || c == '.' || c == ',' })) }, KeyboardType.Decimal) }
            Column(Modifier.weight(1f)) { LabeledField("Грудь, см", s.chest, { save(s.copy(chest = it.filter { c -> c.isDigit() || c == '.' || c == ',' })) }, KeyboardType.Decimal) }
            Column(Modifier.weight(1f)) { LabeledField("Рука, см", s.arm, { save(s.copy(arm = it.filter { c -> c.isDigit() || c == '.' || c == ',' })) }, KeyboardType.Decimal) }
        }
        Button(onClick = {
            val w = s.waist.replace(',', '.').toDoubleOrNull() ?: 0.0
            val c = s.chest.replace(',', '.').toDoubleOrNull() ?: 0.0
            val a = s.arm.replace(',', '.').toDoubleOrNull() ?: 0.0
            if (w > 0 || c > 0 || a > 0) save(s.copy(bodyMetrics = s.bodyMetrics + BodyPoint(System.currentTimeMillis(), today(), w, c, a)))
        }, colors = ButtonDefaults.buttonColors(containerColor = Purple, contentColor = Bg)) { Text("Сохранить замеры") }
        s.bodyMetrics.takeLast(8).reversed().forEach { point ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${point.date} · талия ${point.waist.takeIf { it > 0 }?.format1() ?: "—"} · грудь ${point.chest.takeIf { it > 0 }?.format1() ?: "—"} · рука ${point.arm.takeIf { it > 0 }?.format1() ?: "—"} см",
                    modifier = Modifier.weight(1f), color = Muted, fontSize = 10.sp
                )
                IconButton(onClick = { save(s.copy(bodyMetrics = s.bodyMetrics.filterNot { it.id == point.id })) }) {
                    Icon(Icons.Default.Delete, null, tint = Muted, modifier = Modifier.size(15.dp))
                }
            }
        }
    }
    val todayMeals = s.meals.filter { it.date == today() }
    val eatenCalories = todayMeals.sumOf { it.calories }
    val eatenProtein = todayMeals.sumOf { it.protein }
    val calorieTarget = s.calorieGoal.toIntOrNull()?.coerceAtLeast(1) ?: 2550
    val proteinTarget = s.proteinGoal.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(1.0) ?: 140.0
    Panel {
        Text("ПИТАНИЕ И ДНЕВНИК ЕДЫ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) { LabeledField("Ккал / день", s.calorieGoal, { save(s.copy(calorieGoal = it.filter(Char::isDigit))) }, KeyboardType.Number) }
            Column(Modifier.weight(1f)) { LabeledField("Белок, г", s.proteinGoal, { save(s.copy(proteinGoal = it.filter { c -> c.isDigit() || c == '.' || c == ',' })) }, KeyboardType.Decimal) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Калории", fontSize = 12.sp, fontWeight = FontWeight.SemiBold); Text("$eatenCalories / $calorieTarget ккал", color = Muted, fontSize = 10.sp) }
            Text("${(eatenCalories.toFloat() / calorieTarget).coerceIn(0f, 1f).times(100).roundToInt()}%", color = Purple, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(progress = { (eatenCalories.toFloat() / calorieTarget).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(8.dp), color = Purple, trackColor = Color(0xFF393044))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Белок", fontSize = 12.sp, fontWeight = FontWeight.SemiBold); Text("${eatenProtein.format1()} / ${proteinTarget.format1()} г", color = Muted, fontSize = 10.sp) }
            Text("${(eatenProtein / proteinTarget).toFloat().coerceIn(0f, 1f).times(100).roundToInt()}%", color = Good, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(progress = { (eatenProtein / proteinTarget).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(8.dp), color = Good, trackColor = Color(0xFF393044))
        Text("Рабочий ориентир: 2 500–2 600 ккал и 140 г белка. Можно вести рацион из согласованных продуктов без рыбы и картофеля. Значения вводятся вручную по этикеткам или рецептам.", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
        Divider(color = Color(0xFF423650))
        Text(if (editingMealId == null) "ДОБАВИТЬ ПРИЁМ ПИЩИ" else "ИЗМЕНИТЬ ПРИЁМ ПИЩИ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        LabeledField("Что съел", mealTitle, { mealTitle = it })
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Column(Modifier.weight(1f)) { LabeledField("Ккал", mealCalories, { mealCalories = it.filter(Char::isDigit) }, KeyboardType.Number) }
            Column(Modifier.weight(1f)) { LabeledField("Белок, г", mealProtein, { mealProtein = it.filter { c -> c.isDigit() || c == '.' || c == ',' } }, KeyboardType.Decimal) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Button(onClick = {
                val kcal = mealCalories.toIntOrNull()
                val protein = mealProtein.replace(',', '.').toDoubleOrNull()
                if (mealTitle.isNotBlank() && kcal != null && kcal >= 0 && protein != null && protein >= 0) {
                    val entry = MealLog(editingMealId ?: System.currentTimeMillis(), mealTitle.trim(), kcal, protein, if (editingMealId == null) today() else s.meals.firstOrNull { it.id == editingMealId }?.date ?: today())
                    val updated = if (editingMealId == null) s.meals + entry else s.meals.map { if (it.id == editingMealId) entry else it }
                    save(s.copy(meals = updated)); mealTitle = ""; mealCalories = ""; mealProtein = ""; editingMealId = null
                }
            }, enabled = mealTitle.isNotBlank() && mealCalories.isNotBlank() && mealProtein.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = Purple, contentColor = Bg)) { Text(if (editingMealId == null) "Добавить" else "Обновить") }
            if (editingMealId != null) TextButton(onClick = { editingMealId = null; mealTitle = ""; mealCalories = ""; mealProtein = "" }) { Text("Отмена", color = Muted) }
        }
        if (todayMeals.isNotEmpty()) {
            Text("СЕГОДНЯ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            todayMeals.reversed().forEach { meal ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(meal.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold); Text("${meal.calories} ккал · ${meal.protein.format1()} г белка", color = Muted, fontSize = 10.sp) }
                    IconButton(onClick = { editingMealId = meal.id; mealTitle = meal.title; mealCalories = meal.calories.toString(); mealProtein = meal.protein.toString() }) { Icon(Icons.Default.Edit, null, tint = Purple, modifier = Modifier.size(16.dp)) }
                    IconButton(onClick = { if (editingMealId == meal.id) editingMealId = null; save(s.copy(meals = s.meals.filterNot { it.id == meal.id })) }) { Icon(Icons.Default.Delete, null, tint = Muted, modifier = Modifier.size(16.dp)) }
                }
            }
        } else Text("Пока нет записей еды за сегодня. Добавь первый приём пищи.", color = Muted, fontSize = 10.sp)
        val olderMeals = s.meals.filter { it.date != today() }.takeLast(20).reversed()
        if (olderMeals.isNotEmpty()) {
            Divider(color = Color(0xFF423650))
            Text("ПРОШЛЫЕ ДНИ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            olderMeals.forEach { meal ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(meal.title, fontSize = 12.sp); Text("${meal.date} · ${meal.calories} ккал · ${meal.protein.format1()} г белка", color = Muted, fontSize = 9.sp) }
                    IconButton(onClick = { editingMealId = meal.id; mealTitle = meal.title; mealCalories = meal.calories.toString(); mealProtein = meal.protein.toString() }) { Icon(Icons.Default.Edit, null, tint = Purple, modifier = Modifier.size(16.dp)) }
                    IconButton(onClick = { if (editingMealId == meal.id) editingMealId = null; save(s.copy(meals = s.meals.filterNot { it.id == meal.id })) }) { Icon(Icons.Default.Delete, null, tint = Muted, modifier = Modifier.size(16.dp)) }
                }
            }
        }
    }
    Panel {
        Text("ТРЕНИРОВКА A / B", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { ChoiceChip("A", kind == "A") { kind = "A" }; ChoiceChip("B", kind == "B") { kind = "B" } }
        Text(if (kind == "A") "База: жимовой паттерн без боли, тяга, ноги, корпус." else "База: тяга, жим под комфортным углом, ноги, плечевой пояс.", color = Muted, fontSize = 11.sp)
        LabeledField("Упражнение", exercise, { exercise = it })
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Column(Modifier.weight(1f)) { LabeledField("Подходы", sets, { sets = it.filter(Char::isDigit) }, KeyboardType.Number) }
            Column(Modifier.weight(1f)) { LabeledField("Повторы", reps, { reps = it.filter(Char::isDigit) }, KeyboardType.Number) }
            Column(Modifier.weight(1f)) { LabeledField("Вес, кг", kg, { kg = it.filter { c -> c.isDigit() || c == '.' || c == ',' } }, KeyboardType.Decimal) }
        }
        val rewardKey = today()
        val workoutRewarded = rewardKey in s.rewardedTrainingDays
        Button(onClick = {
            if (exercise.isNotBlank()) {
                val log = TrainingLog(editingTrainingId ?: System.currentTimeMillis(), kind, exercise.trim(), sets.toIntOrNull()?.coerceIn(1, 20) ?: 3, reps.toIntOrNull()?.coerceIn(1, 100) ?: 10, kg.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0, if (editingTrainingId == null) today() else s.trainings.firstOrNull { it.id == editingTrainingId }?.date ?: today())
                val freshSession = editingTrainingId == null && rewardKey !in s.rewardedTrainingDays
                val updatedLogs = if (editingTrainingId == null) s.trainings + log else s.trainings.map { if (it.id == editingTrainingId) log else it }
                save(s.copy(
                    trainings = updatedLogs,
                    rewardedTrainingDays = if (freshSession) s.rewardedTrainingDays + rewardKey else s.rewardedTrainingDays,
                    xp = s.xp + if (freshSession) 30 else 0,
                    bond = s.bond + if (freshSession) 1 else 0
                ))
                exercise = ""; editingTrainingId = null
            }
        }, colors = ButtonDefaults.buttonColors(containerColor = Purple, contentColor = Bg), enabled = exercise.isNotBlank()) {
            Icon(if (editingTrainingId == null) Icons.Default.Add else Icons.Default.Save, null); Spacer(Modifier.width(5.dp)); Text(when { editingTrainingId != null -> "Сохранить упражнение"; workoutRewarded -> "Добавить упражнение"; else -> "Закрыть тренировку +30 XP" })
        }
        if (editingTrainingId != null) TextButton(onClick = { editingTrainingId = null; exercise = "" }) { Text("Отмена", color = Muted) }
        Text(if (workoutRewarded) "Опыт за первую тренировку сегодня уже начислен. Остальные упражнения сохраняются без повторной награды." else "Награда начисляется один раз за день; добавление упражнений не даёт бесконечный XP.", color = Muted, fontSize = 10.sp)
    }
    if (s.trainings.isNotEmpty()) {
        SectionTitle("Журнал тренировок", "История сохраняется на телефоне")
        s.trainings.takeLast(20).reversed().forEach { log ->
            Row(Modifier.fillMaxWidth().background(Surface1, RoundedCornerShape(13.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("${log.kind} · ${log.exercise}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp); Text("${log.date} · ${log.sets}×${log.reps} · ${log.kg} кг", color = Muted, fontSize = 11.sp) }
                IconButton(onClick = { editingTrainingId = log.id; kind = log.kind; exercise = log.exercise; sets = log.sets.toString(); reps = log.reps.toString(); kg = log.kg.toString() }) { Icon(Icons.Default.Edit, null, tint = Purple) }
                IconButton(onClick = { save(s.copy(trainings = s.trainings.filterNot { it.id == log.id })) }) { Icon(Icons.Default.Delete, null, tint = Muted) }
            }
        }
    }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("ФОТОПРОГРЕСС", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold); Text("Снимай в одинаковом освещении и ракурсе раз в 3–4 недели.", color = Muted, fontSize = 11.sp) }
            IconButton(onClick = { photoPicker.launch(arrayOf("image/*")) }) { Icon(Icons.Default.Add, null, tint = Purple) }
        }
        Text("Сохранено фото: ${s.progressPhotos.size}", color = Color.White, fontSize = 13.sp)
        s.progressPhotos.takeLast(8).reversed().forEach { path ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                LocalPhoto(path, Modifier.size(84.dp).clip(RoundedCornerShape(10.dp)).clickable { openedPhoto = path })
                Column(Modifier.weight(1f).padding(start = 9.dp)) {
                    Text(File(path).name, color = Muted, fontSize = 10.sp)
                    Text("Фото прогресса", color = Color.White, fontSize = 12.sp)
                }
                IconButton(onClick = { File(path).delete(); save(s.copy(progressPhotos = s.progressPhotos.filterNot { it == path })) }) { Icon(Icons.Default.Delete, null, tint = Muted) }
            }
        }
    }
    openedPhoto?.let { path ->
        Dialog(onDismissRequest = { openedPhoto = null }) {
            Surface(color = Surface1, shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    LocalPhoto(path, Modifier.fillMaxWidth().heightIn(max = 560.dp).clip(RoundedCornerShape(12.dp)))
                    TextButton(onClick = { openedPhoto = null }) { Text("Закрыть", color = Purple) }
                }
            }
        }
    }
    Text("Важно: при боли в плече или нестабильности лопатки не продавливай жим через боль. Уменьши нагрузку и сначала разберись с техникой.", color = Warn, fontSize = 11.sp, lineHeight = 17.sp)
}

@Composable
private fun DevelopmentScreen(s: AppState, save: (AppState) -> Unit) {
    var title by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("Общение") }
    var editingId by remember { mutableStateOf<Long?>(null) }
    var editTitle by remember { mutableStateOf("") }
    val done = s.practices.count { it.done }
    Panel {
        Text("ПРАКТИКА РАЗВИТИЯ", color = Purple, fontWeight = FontWeight.Bold, fontSize = 10.sp)
        Text("$done из ${s.practices.size} выполнено", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        LinearProgressIndicator(progress = { if (s.practices.isEmpty()) 0f else done.toFloat() / s.practices.size }, modifier = Modifier.fillMaxWidth().height(8.dp), color = Purple, trackColor = Color(0xFF393044))
    }
    Panel {
        Text("ТРЕНИРОВКА НАВЫКОВ", color = Purple, fontWeight = FontWeight.Bold, fontSize = 10.sp)
        Text("Выбирай упражнения и отмечай выполнение. На рабочий день достаточно 10–15 минут.", color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
        val drills = listOf(
            Triple("Речь", "Монолог 60 секунд: тезис, аргумент, пример", 201L),
            Triple("Общение", "Начни разговор и задай два открытых вопроса", 202L),
            Triple("Мышление", "Прочитай 10 страниц и сформулируй главную мысль", 203L),
            Triple("Дисциплина", "15 минут работай над важным делом без телефона", 204L)
        )
        drills.forEach { drill ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(drill.first, color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(drill.second, fontSize = 12.sp, lineHeight = 16.sp)
                }
                val exists = s.practices.any { it.title == drill.second }
                OutlinedButton(onClick = {
                    if (!exists) save(s.copy(practices = s.practices + PracticeTask(System.currentTimeMillis() + drill.third, drill.second, drill.first)))
                }, enabled = !exists) { Text(if (exists) "Добавлено" else "Добавить", fontSize = 10.sp) }
            }
            Divider(color = Color(0xFF423650))
        }
    }
    s.practices.forEach { task ->
        Row(Modifier.fillMaxWidth().background(Surface1, RoundedCornerShape(14.dp)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(task.done, onCheckedChange = { checked ->
                val earned = checked && !task.rewarded
                save(s.copy(practices = s.practices.map { if (it.id == task.id) it.copy(done = checked, rewarded = it.rewarded || earned) else it }, xp = s.xp + if (earned) 10 else 0))
            }, colors = CheckboxDefaults.colors(checkedColor = Purple, checkmarkColor = Bg))
            if (editingId == task.id) {
                DarkField(editTitle, { editTitle = it }, "Название практики", Modifier.weight(1f))
                IconButton(onClick = { if (editTitle.isNotBlank()) save(s.copy(practices = s.practices.map { if (it.id == task.id) it.copy(title = editTitle.trim()) else it })); editingId = null }) { Icon(Icons.Default.Save, null, tint = Good) }
                IconButton(onClick = { editingId = null }) { Icon(Icons.Default.Close, null, tint = Muted) }
            } else {
                Column(Modifier.weight(1f)) { Text(task.title, fontSize = 13.sp); Text(task.area, color = Muted, fontSize = 10.sp) }
                IconButton(onClick = { editingId = task.id; editTitle = task.title }) { Icon(Icons.Default.Edit, null, tint = Purple, modifier = Modifier.size(16.dp)) }
                IconButton(onClick = { save(s.copy(practices = s.practices.filterNot { it.id == task.id })) }) { Icon(Icons.Default.Delete, null, tint = Muted, modifier = Modifier.size(17.dp)) }
            }
        }
    }
    Panel {
        Text("ДОБАВИТЬ ПРАКТИКУ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        LabeledField("Конкретное действие", title, { title = it })
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("Общение", "Речь", "Мышление", "Дисциплина").forEach { ChoiceChip(it, area == it) { area = it } } }
        Button(onClick = { if (title.isNotBlank()) { save(s.copy(practices = s.practices + PracticeTask(System.currentTimeMillis(), title.trim(), area))); title = "" } }, colors = ButtonDefaults.buttonColors(containerColor = Purple, contentColor = Bg)) { Text("Добавить") }
    }
    Panel {
        Text("ПРИНЦИП", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text("Уверенность не появляется от ожидания. Она растёт, когда ты регулярно делаешь маленькие действия, которые раньше откладывал.", color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun CareerScreen(s: AppState, save: (AppState) -> Unit) {
    var title by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf("") }
    var editingId by remember { mutableStateOf<Long?>(null) }
    var editTitle by remember { mutableStateOf("") }
    var editDetail by remember { mutableStateOf("") }
    val count = s.careers.count { it.done }
    Panel {
        Text("ЦЕЛЕВОЙ МАРШРУТ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text("Категорийный менеджер", fontWeight = FontWeight.Bold, fontSize = 22.sp)
        Text("Производство стройхимии → продукт и рынок → продажи / закупки / ассортимент → управление категорией.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
        Text("$count из ${s.careers.size} этапов закрыто", color = Purple, fontWeight = FontWeight.SemiBold)
        LinearProgressIndicator(progress = { if (s.careers.isEmpty()) 0f else count.toFloat() / s.careers.size }, modifier = Modifier.fillMaxWidth().height(8.dp), color = Purple, trackColor = Color(0xFF393044))
    }
    s.careers.forEachIndexed { index, step ->
        Row(Modifier.fillMaxWidth().background(Surface1, RoundedCornerShape(14.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(step.done, onCheckedChange = { checked -> val earned = checked && !step.rewarded
                save(s.copy(careers = s.careers.map { if (it.id == step.id) it.copy(done = checked, rewarded = it.rewarded || earned) else it }, xp = s.xp + if (earned) 25 else 0)) }, colors = CheckboxDefaults.colors(checkedColor = Purple, checkmarkColor = Bg))
            if (editingId == step.id) {
                Column(Modifier.weight(1f)) {
                    DarkField(editTitle, { editTitle = it }, "Название", Modifier.fillMaxWidth())
                    DarkField(editDetail, { editDetail = it }, "Описание", Modifier.fillMaxWidth())
                }
                IconButton(onClick = { if (editTitle.isNotBlank()) save(s.copy(careers = s.careers.map { if (it.id == step.id) it.copy(title = editTitle.trim(), detail = editDetail.trim()) else it })); editingId = null }) { Icon(Icons.Default.Save, null, tint = Good) }
                IconButton(onClick = { editingId = null }) { Icon(Icons.Default.Close, null, tint = Muted) }
            } else {
                Column(Modifier.weight(1f)) {
                    Text("${index + 1}. ${step.title}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text(step.detail, color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                }
                IconButton(onClick = { editingId = step.id; editTitle = step.title; editDetail = step.detail }) { Icon(Icons.Default.Edit, null, tint = Purple, modifier = Modifier.size(16.dp)) }
                IconButton(onClick = { save(s.copy(careers = s.careers.filterNot { it.id == step.id })) }) { Icon(Icons.Default.Delete, null, tint = Muted, modifier = Modifier.size(16.dp)) }
            }
        }
    }
    Panel {
        Text("СВОЙ ШАГ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        LabeledField("Название", title, { title = it })
        LabeledField("Что конкретно сделать", detail, { detail = it })
        Button(onClick = { if (title.isNotBlank()) { save(s.copy(careers = s.careers + CareerStep(System.currentTimeMillis(), title.trim(), detail.trim()))); title = ""; detail = "" } }, colors = ButtonDefaults.buttonColors(containerColor = Purple, contentColor = Bg)) { Text("Добавить этап") }
    }
    Panel {
        Text("ЧТО ИЗУЧАТЬ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text("Герметики и стройхимия · технические характеристики · конкурентный анализ · ценообразование и маржа · ассортиментная матрица · закупки · оборачиваемость · ABC/XYZ · переговоры с поставщиками.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
        Text("Диплом не является единственным способом показать компетентность: собирай конкретные кейсы и подтверждай результатами.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun FinanceScreen(s: AppState, save: (AppState) -> Unit) {
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("Расход") }
    var editingId by remember { mutableStateOf<Long?>(null) }
    val monthKey = today().take(7)
    val monthEntries = s.money.filter { it.date.startsWith(monthKey) }
    val income = monthEntries.filter { it.type == "Доход" }.sumOf { it.amount }
    val expense = monthEntries.filter { it.type == "Расход" }.sumOf { it.amount }
    val debt = monthEntries.filter { it.type == "Кредит" }.sumOf { it.amount }
    val allTimeIncome = s.money.filter { it.type == "Доход" }.sumOf { it.amount }
    val budget = s.monthlyBudget.replace(',', '.').toDoubleOrNull() ?: 0.0
    Panel {
        Text("ДЕНЕЖНЫЙ ПОТОК · ${monthKey}", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        StatLine("Доходы за месяц", "${income.format1()} ₽", "Всего за всё время: ${allTimeIncome.format1()} ₽")
        StatLine("Расходы за месяц", "${expense.format1()} ₽", "Не включая платежи по кредитам")
        StatLine("Остаток месяца", "${(income - expense - debt).format1()} ₽", "Доходы − расходы − кредиты")
        StatLine("Кредитные платежи", "${debt.format1()} ₽", "Фактически внесённые за месяц платежи")
    }
    Panel {
        Text("ЛИМИТ РАСХОДОВ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        LabeledField("План расходов на месяц, ₽ (0 — без лимита)", s.monthlyBudget, { save(s.copy(monthlyBudget = it.filter { c -> c.isDigit() || c == '.' || c == ',' })) }, KeyboardType.Decimal)
        if (budget > 0) {
            val progress = (expense / budget).toFloat().coerceIn(0f, 1f)
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(9.dp), color = if (expense > budget) Warn else Purple, trackColor = Color(0xFF393044))
            Text("Использовано ${((expense / budget) * 100).roundToInt()}% лимита · осталось ${(budget - expense).format1()} ₽", color = if (expense > budget) Warn else Muted, fontSize = 11.sp)
        } else Text("Укажи лимит, чтобы видеть, насколько близко подошёл к нему.", color = Muted, fontSize = 10.sp)
        val grouped = monthEntries.filter { it.type == "Расход" }.groupBy { it.title }.mapValues { it.value.sumOf { entry -> entry.amount } }.toList().sortedByDescending { it.second }.take(5)
        if (grouped.isNotEmpty()) {
            Text("КРУПНЕЙШИЕ КАТЕГОРИИ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            grouped.forEach { (category, sum) -> StatLine(category, "${sum.format1()} ₽", "Расходы текущего месяца") }
        }
    }
    Panel {
        Text(if (editingId == null) "ДОБАВИТЬ ОПЕРАЦИЮ" else "ИЗМЕНИТЬ ОПЕРАЦИЮ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("Доход", "Расход", "Кредит").forEach { ChoiceChip(it, kind == it) { kind = it } } }
        LabeledField("Название / категория", title, { title = it })
        LabeledField("Сумма, ₽", amount, { amount = it.filter { c -> c.isDigit() || c == '.' || c == ',' } }, KeyboardType.Decimal)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Button(onClick = {
                val value = amount.replace(',', '.').toDoubleOrNull()
                if (title.isNotBlank() && value != null && value > 0) {
                    val entry = MoneyEntry(editingId ?: System.currentTimeMillis(), title.trim(), value, kind, if (editingId == null) today() else s.money.firstOrNull { it.id == editingId }?.date ?: today())
                    val updated = if (editingId == null) s.money + entry else s.money.map { if (it.id == editingId) entry else it }
                    save(s.copy(money = updated)); title = ""; amount = ""; editingId = null
                }
            }, colors = ButtonDefaults.buttonColors(containerColor = Purple, contentColor = Bg), enabled = title.isNotBlank() && amount.isNotBlank()) { Text(if (editingId == null) "Сохранить" else "Обновить") }
            if (editingId != null) TextButton(onClick = { editingId = null; title = ""; amount = "" }) { Text("Отмена", color = Muted) }
        }
    }
    if (s.money.isNotEmpty()) {
        SectionTitle("История операций", "Редактируй или удаляй записи; сводка сверху считает текущий месяц")
        s.money.takeLast(60).reversed().forEach { entry ->
            Row(Modifier.fillMaxWidth().background(Surface1, RoundedCornerShape(13.dp)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(entry.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp); Text("${entry.date} · ${entry.type}", color = Muted, fontSize = 10.sp) }
                Text("${if (entry.type == "Доход") "+" else "−"}${entry.amount.format1()} ₽", color = if (entry.type == "Доход") Good else Warn, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = { editingId = entry.id; title = entry.title; amount = entry.amount.toString(); kind = entry.type }) { Icon(Icons.Default.Edit, null, tint = Purple, modifier = Modifier.size(16.dp)) }
                IconButton(onClick = { if (editingId == entry.id) editingId = null; save(s.copy(money = s.money.filterNot { it.id == entry.id })) }) { Icon(Icons.Default.Delete, null, tint = Muted, modifier = Modifier.size(16.dp)) }
            }
        }
    } else Text("Пока нет операций. Добавь расходы, доходы и платежи — тогда появится реальная статистика.", color = Muted, fontSize = 12.sp)
    Text("Кредитный платёж учитывается отдельно от обычных расходов, чтобы не считать его дважды. Записи вносятся вручную.", color = Muted, fontSize = 10.sp)
}

@Composable
private fun NotesScreen(s: AppState, save: (AppState) -> Unit) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Личное") }
    var query by remember { mutableStateOf("") }
    var photoPath by remember { mutableStateOf("") }
    var voicePath by remember { mutableStateOf("") }
    var editingId by remember { mutableStateOf<Long?>(null) }
    var recording by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playingId by remember { mutableStateOf<Long?>(null) }
    var openedPhoto by remember { mutableStateOf<String?>(null) }
    var recordPath by remember { mutableStateOf("") }
    DisposableEffect(Unit) {
        onDispose {
            try { if (recording) recorder?.stop() } catch (_: Exception) { }
            try { recorder?.release() } catch (_: Exception) { }
            try { player?.release() } catch (_: Exception) { }
        }
    }

    fun startRecording() {
        try {
            val dir = File(context.filesDir, "voice_notes").apply { mkdirs() }
            val file = File(dir, "voice_${System.currentTimeMillis()}.m4a")
            val r = makeRecorder(context)
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setOutputFile(file.absolutePath)
            r.prepare(); r.start()
            recorder = r; recordPath = file.absolutePath; recording = true
        } catch (_: Exception) { recording = false; recorder = null }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) startRecording() }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val dir = File(context.filesDir, "note_images").apply { mkdirs() }
                val file = File(dir, "note_${System.currentTimeMillis()}.jpg")
                context.contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { output -> input.copyTo(output) } }
                photoPath = file.absolutePath
            } catch (_: Exception) { }
        }
    }

    Panel {
        Text(if (editingId == null) "НОВАЯ ЗАПИСЬ" else "РЕДАКТИРОВАНИЕ", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        LabeledField("Заголовок", title, { title = it })
        Box(Modifier.fillMaxWidth().heightIn(min = 130.dp).background(Color(0xFF2A2436), RoundedCornerShape(12.dp)).padding(12.dp)) {
            if (body.isEmpty()) Text("Мысли, выводы, идеи, наблюдения за собой…", color = Muted, fontSize = 13.sp)
            BasicTextField(value = body, onValueChange = { body = it }, modifier = Modifier.fillMaxWidth(), textStyle = TextStyle(color = Color.White, fontSize = 14.sp, lineHeight = 21.sp))
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("Личное", "Мысли", "Работа", "Зал", "Идеи").forEach { ChoiceChip(it, category == it) { category = it } } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { imagePicker.launch(arrayOf("image/*")) }, modifier = Modifier.weight(1f)) { Text("Фото", fontSize = 12.sp) }
            OutlinedButton(onClick = { if (!recording) micPermission.launch(Manifest.permission.RECORD_AUDIO) else { try { recorder?.stop(); recorder?.release() } catch (_: Exception) { }; recorder = null; recording = false; voicePath = recordPath } }, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = if (recording) Warn else Purple)) { Icon(if (recording) Icons.Default.Stop else Icons.Default.Mic, null); Spacer(Modifier.width(4.dp)); Text(if (recording) "Стоп" else "Голос", fontSize = 12.sp) }
        }
        if (recording) Text("Идёт запись голоса. Нажми «Стоп», когда закончишь.", color = Warn, fontSize = 11.sp)
        if (photoPath.isNotBlank()) Text("Фото прикреплено", color = Good, fontSize = 11.sp)
        if (voicePath.isNotBlank()) Text("Голосовая запись прикреплена", color = Good, fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Button(onClick = {
                if (title.isNotBlank() || body.isNotBlank() || photoPath.isNotBlank() || voicePath.isNotBlank()) {
                    val entry = JournalEntry(editingId ?: System.currentTimeMillis(), title.trim().ifBlank { "Без заголовка" }, body.trim(), category, photoPath, voicePath, LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")))
                    val updated = if (editingId == null) listOf(entry) + s.notes else s.notes.map { if (it.id == editingId) entry else it }
                    save(s.copy(notes = updated)); title = ""; body = ""; photoPath = ""; voicePath = ""; editingId = null
                }
            }, colors = ButtonDefaults.buttonColors(containerColor = Purple, contentColor = Bg)) { Icon(Icons.Default.Save, null); Spacer(Modifier.width(5.dp)); Text(if (editingId == null) "Сохранить" else "Обновить") }
            if (editingId != null) TextButton(onClick = { title = ""; body = ""; photoPath = ""; voicePath = ""; editingId = null }) { Text("Отмена", color = Muted) }
        }
    }
    SectionTitle("Мои записи", "Можно искать, редактировать и удалять")
    DarkField(query, { query = it }, "Поиск по заметкам")
    val filtered = s.notes.filter { it.title.contains(query, true) || it.body.contains(query, true) || it.category.contains(query, true) }
    filtered.forEach { note ->
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(note.title, fontWeight = FontWeight.Bold, fontSize = 15.sp); Text("${note.category} · ${note.date}", color = Muted, fontSize = 10.sp) }
                IconButton(onClick = { editingId = note.id; title = note.title; body = note.body; category = note.category; photoPath = note.photo; voicePath = note.audio }) { Icon(Icons.Default.Edit, null, tint = Purple, modifier = Modifier.size(18.dp)) }
                IconButton(onClick = { if (playingId == note.id) { player?.release(); player = null; playingId = null }; s.notes.filter { it.id == note.id }.forEach { if (it.photo.isNotBlank()) File(it.photo).delete(); if (it.audio.isNotBlank()) File(it.audio).delete() }; save(s.copy(notes = s.notes.filterNot { it.id == note.id })) }) { Icon(Icons.Default.Delete, null, tint = Muted, modifier = Modifier.size(18.dp)) }
            }
            if (note.body.isNotBlank()) Text(note.body, fontSize = 13.sp, lineHeight = 19.sp)
            if (note.photo.isNotBlank() && File(note.photo).exists()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LocalPhoto(note.photo, Modifier.size(112.dp).clip(RoundedCornerShape(10.dp)).clickable { openedPhoto = note.photo })
                    Text("Фото прикреплено", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(start = 8.dp))
                }
            }
            if (note.audio.isNotBlank() && File(note.audio).exists()) OutlinedButton(onClick = {
                try {
                    if (playingId == note.id) { player?.stop(); player?.release(); player = null; playingId = null }
                    else { player?.release(); player = MediaPlayer().apply { setDataSource(note.audio); setOnCompletionListener { it.release(); player = null; playingId = null }; prepare(); start() }; playingId = note.id }
                } catch (_: Exception) { player = null; playingId = null }
            }) { Icon(if (playingId == note.id) Icons.Default.Pause else Icons.Default.PlayArrow, null); Text(if (playingId == note.id) "Остановить" else "Прослушать голос" , fontSize = 11.sp) }
        }
    }
    if (filtered.isEmpty()) Text("Нет записей по этому запросу.", color = Muted, fontSize = 12.sp)
    openedPhoto?.let { path ->
        Dialog(onDismissRequest = { openedPhoto = null }) {
            Surface(color = Surface1, shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    LocalPhoto(path, Modifier.fillMaxWidth().heightIn(max = 560.dp).clip(RoundedCornerShape(12.dp)))
                    TextButton(onClick = { openedPhoto = null }) { Text("Закрыть", color = Purple) }
                }
            }
        }
    }
}

@Composable
private fun WeightTrendChart(points: List<WeightPoint>) {
    if (points.size < 2) {
        Text("Для графика добавь ещё одно измерение веса.", color = Muted, fontSize = 10.sp)
        return
    }
    val values = points.map { it.value }
    val low = (values.minOrNull() ?: 0.0) - 0.5
    val high = (values.maxOrNull() ?: 1.0) + 0.5
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val left = 10.dp.toPx()
        val right = size.width - 10.dp.toPx()
        val top = 10.dp.toPx()
        val bottom = size.height - 10.dp.toPx()
        repeat(4) { i ->
            val y = top + (bottom - top) * i / 3f
            drawLine(Color(0xFF40364F), Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
        }
        val span = (high - low).coerceAtLeast(0.1)
        val coords = values.mapIndexed { index, value ->
            val x = if (values.size == 1) left else left + (right - left) * index / (values.size - 1).toFloat()
            val y = bottom - ((value - low) / span).toFloat() * (bottom - top)
            Offset(x, y)
        }
        coords.zipWithNext().forEach { (a, b) -> drawLine(Purple, a, b, strokeWidth = 3.dp.toPx()) }
        coords.forEach { drawCircle(Purple, radius = 4.dp.toPx(), center = it) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(points.first().date, color = Muted, fontSize = 9.sp)
        Text("${values.first().format1()} → ${values.last().format1()} кг", color = Purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(points.last().date, color = Muted, fontSize = 9.sp)
    }
}

@Composable
private fun LocalPhoto(path: String, modifier: Modifier = Modifier) {
    val bitmap = remember(path) { runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull() }
    if (bitmap != null) Image(bitmap = bitmap, contentDescription = "Локальная фотография", modifier = modifier, contentScale = ContentScale.Crop)
    else Box(modifier.background(Surface2), contentAlignment = Alignment.Center) { Text("Фото недоступно", color = Muted, fontSize = 9.sp) }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .background(Surface1, RoundedCornerShape(12.dp))
            .border(1.dp, Gold.copy(alpha = 0.72f), RoundedCornerShape(12.dp))
            .padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
private fun SectionTitle(title: String, subtitle: String = "") {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        if (subtitle.isNotBlank()) Text(subtitle, color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun LabeledField(label: String, value: String, onChange: (String) -> Unit, keyboard: KeyboardType = KeyboardType.Text) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = Muted, fontSize = 10.sp)
        OutlinedTextField(value = value, onValueChange = onChange, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = keyboard), textStyle = TextStyle(color = Color.White, fontSize = 13.sp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Purple, unfocusedBorderColor = Color(0xFF453A56), focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Purple))
    }
}

@Composable
private fun DarkField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    BasicTextField(value = value, onValueChange = onChange, modifier = modifier.background(Color(0xFF2A2436), RoundedCornerShape(12.dp)).padding(13.dp), singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 13.sp), decorationBox = { inner -> if (value.isEmpty()) Text(hint, color = Muted, fontSize = 12.sp); inner() })
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, color = if (selected) Color(0xFF3A2D50) else Surface2, shape = RoundedCornerShape(50), border = BorderStroke(1.dp, if (selected) Purple else Color(0xFF43394F))) {
        Text(label, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), fontSize = 11.sp, color = if (selected) Purple else Muted, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun StatLine(label: String, value: String, hint: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold); Text(hint, color = Muted, fontSize = 9.sp) }
        Text(value, color = Purple, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Suppress("DEPRECATION")
private fun makeRecorder(context: Context): MediaRecorder =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()

private fun Double.format1(): String = String.format(java.util.Locale.US, "%.1f", this)
