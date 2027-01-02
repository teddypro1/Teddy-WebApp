package com.teddy.bpositive.ui.screens

import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teddy.bpositive.data.MyLifeRepository
import com.teddy.bpositive.data.MyLifeUsageStats
import com.teddy.bpositive.data.SupabaseSessionManager
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class LifeField(val key: String, val label: String, val hint: String = "", val multiline: Boolean = false, val options: List<String> = emptyList())
private data class LifeSection(val title: String, val description: String, val fields: List<LifeField>)

private val lifeSections = listOf(
    LifeSection("Daily routine & schedule", "দিনের কাজ, সময় এবং সম্পন্ন/অসম্পন্ন কাজ লিখে রাখো।", listOf(
        LifeField("schedule", "আজকের Schedule / Activities", "সময় অনুযায়ী কাজ লিখো; প্রতিটি কাজের পাশে Done / Not done লিখতে পারো।", true),
        LifeField("wake_time", "ঘুম থেকে ওঠার সময়", "যেমন 06:30 AM"),
        LifeField("morning_exercise", "সকালের ব্যায়াম", "কী করেছ এবং কতক্ষণ"),
        LifeField("afternoon_walk", "বিকেলের হাঁটা", "কতক্ষণ / কত দূর"),
        LifeField("sports", "খেলাধুলা", "খেলার ধরন ও সময়"),
        LifeField("nap_start", "দুপুরের ঘুম — শুরু", "যেমন 01:15 PM"),
        LifeField("nap_end", "দুপুরের ঘুম — শেষ", "যেমন 02:00 PM"),
        LifeField("day_nap", "দুপুরের ঘুমের মোট সময়", "সময় থেকে স্বয়ংক্রিয় হিসাব হবে; নইলে নিজে লিখো"),
        LifeField("night_sleep", "গত রাতে ঘুমাতে যাওয়ার সময়", "যেমন 11:00 PM"),
        LifeField("sleep_duration", "রাতের ঘুমের মোট সময়", "ঘুমাতে যাওয়া ও ওঠার সময় দিলে স্বয়ংক্রিয় হিসাব হবে")
    )),
    LifeSection("Meals & hydration", "খাবারের বিবরণ ও পানি পান।", listOf(
        LifeField("breakfast", "সকালের নাশতা", "কী খেয়েছ এবং কয়টায়", true),
        LifeField("lunch", "দুপুরের খাবার", "কী খেয়েছ এবং কয়টায়", true),
        LifeField("dinner", "রাতের খাবার", "কী খেয়েছ এবং কয়টায়", true),
        LifeField("water", "পানি পান", "গ্লাস / লিটার")
    )),
    LifeSection("Prayer log", "প্রতিটি ওয়াক্তের অবস্থা ও পড়ার সময় আলাদাভাবে রাখো।", listOf(
        LifeField("fajr_status", "ফজর — অবস্থা", options = listOf("পড়েছি", "পড়িনি", "কাজা", "Not entered")),
        LifeField("fajr_time", "ফজর — সময়", "যেমন 05:10 AM"),
        LifeField("dhuhr_status", "যোহর — অবস্থা", options = listOf("পড়েছি", "পড়িনি", "কাজা", "Not entered")),
        LifeField("dhuhr_time", "যোহর — সময়", "যেমন 01:15 PM"),
        LifeField("asr_status", "আসর — অবস্থা", options = listOf("পড়েছি", "পড়িনি", "কাজা", "Not entered")),
        LifeField("asr_time", "আসর — সময়", "যেমন 04:30 PM"),
        LifeField("maghrib_status", "মাগরিব — অবস্থা", options = listOf("পড়েছি", "পড়িনি", "কাজা", "Not entered")),
        LifeField("maghrib_time", "মাগরিব — সময়", "যেমন 06:10 PM"),
        LifeField("isha_status", "এশা — অবস্থা", options = listOf("পড়েছি", "পড়িনি", "কাজা", "Not entered")),
        LifeField("isha_time", "এশা — সময়", "যেমন 08:00 PM")
    )),
    LifeSection("Study, English & learning", "পড়াশোনা, নতুন শব্দ এবং Duolingo।", listOf(
        LifeField("study_duration", "মোট পড়াশোনার সময়", "যেমন 2 ঘণ্টা 15 মিনিট"),
        LifeField("study_details", "কী পড়েছ", "বিষয় ও অগ্রগতি", true),
        LifeField("english_word_count", "নতুন English শব্দের সংখ্যা", "যেমন 8"),
        LifeField("english_words", "আজ শেখা English শব্দের তালিকা", "শব্দ — অর্থ", true),
        LifeField("duolingo_done", "Duolingo সম্পন্ন?", options = listOf("হ্যাঁ", "না", "Not entered")),
        LifeField("duolingo_lessons", "Duolingo lesson সংখ্যা", "যেমন 2")
    )),
    LifeSection("Phone usage", "Screen Time স্বয়ংক্রিয়ভাবে আনতে চাইলে নিচের Usage Access অপশন ব্যবহার করো; চাইলে হাতে লিখতেও পারো।", listOf(
        LifeField("phone_total", "মোট ফোন ব্যবহারের সময়", "যেমন 4 ঘণ্টা 20 মিনিট"),
        LifeField("top_apps", "Top 5 Apps ও ব্যবহারের সময়", "প্রতি লাইনে App — সময়", true)
    )),
    LifeSection("Mood & wellbeing", "প্রতিটি অনুভূতির শতাংশ আলাদাভাবে দাও; মোট ১০০% হওয়া বাধ্যতামূলক নয়।", listOf(
        LifeField("mood_happy", "Happy (%)", "0–100"),
        LifeField("mood_sad", "Sad (%)", "0–100"),
        LifeField("mood_angry", "Angry (%)", "0–100"),
        LifeField("reflection", "আজকের অনুভূতি / দিনের সংক্ষিপ্ত বিবরণ", "", true)
    )),
    LifeSection("Money & expenses", "খরচের পরিমাণ ও কারণ লিখে রাখো।", listOf(
        LifeField("money_spent", "আজ মোট কত টাকা খরচ হয়েছে?", "BDT"),
        LifeField("expense_reasons", "কোথায় / কেন খরচ করেছ", "প্রতি লাইনে পরিমাণ — কারণ", true)
    )),
    LifeSection("Teddy-WebApp development", "আজ Repository-তে কী কাজ বা পরিবর্তন হয়েছে।", listOf(
        LifeField("repo_work", "আজকের Repository কাজ", "কী implement / fix / test / commit করেছ", true)
    )),
    LifeSection("Special day & notes", "দিনটি বিশেষ হলে কারণ লিখে রাখো।", listOf(
        LifeField("special_day", "আজ কি বিশেষ কোনো দিন?", options = listOf("হ্যাঁ", "না", "Not entered")),
        LifeField("special_reason", "বিশেষ হওয়ার কারণ", "", true),
        LifeField("other_notes", "অতিরিক্ত নোট", "", true)
    ))
)

private val prayerStatusKeys = listOf("fajr_status", "dhuhr_status", "asr_status", "maghrib_status", "isha_status")

private val yearMonths = (1..12).map { month ->
    LocalDate.of(2027, month, 1).format(DateTimeFormatter.ofPattern("yyyy-MM"))
}

private fun parseDateOrNull(value: String): LocalDate? =
    runCatching { LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE).takeIf { it.year == 2027 } }.getOrNull()

private fun parseDurationMinutes(value: String): Int {
    val text = value.lowercase(Locale.ROOT)
    val hours = Regex("(\\d+)\\s*(h|hr|hrs|hour|hours|ঘণ্টা)").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    val minutes = Regex("(\\d+)\\s*(m|min|mins|minute|minutes|মিনিট)").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    return hours * 60 + minutes
}



private fun parseClockMinutes(value: String): Int? {
    val text = value.trim().uppercase(Locale.ROOT)
    val formatters = listOf(
        DateTimeFormatter.ofPattern("h:mm a", Locale.US),
        DateTimeFormatter.ofPattern("hh:mm a", Locale.US),
        DateTimeFormatter.ofPattern("H:mm", Locale.US),
        DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    )
    return formatters.firstNotNullOfOrNull { formatter ->
        runCatching { java.time.LocalTime.parse(text, formatter) }.getOrNull()?.let {
            it.hour * 60 + it.minute
        }
    }
}

private fun durationBetween(start: String, end: String): String? {
    val startMinutes = parseClockMinutes(start) ?: return null
    val endMinutes = parseClockMinutes(end) ?: return null
    val duration = (endMinutes - startMinutes + 1440) % 1440
    if (duration <= 0) return null
    return "${duration / 60}h ${duration % 60}m"
}

private fun countVocabularyLines(value: String): Int =
    value.lineSequence().count { it.trim().isNotEmpty() }

private fun sumExpenseLines(value: String): Double =
    value.lineSequence().mapNotNull { line ->
        Regex("^\\s*(\\d+(?:\\.\\d+)?)").find(line)?.groupValues?.get(1)?.toDoubleOrNull()
    }.sum()

private fun longestCompletedStreak(entries: List<MyLifeRepository.Entry>): Int {
    val dates = entries.filter { it.stage == "completed" }
        .mapNotNull { parseDateOrNull(it.date) }.distinct().sorted()
    var best = 0
    var current = 0
    var previous: LocalDate? = null
    dates.forEach { date ->
        current = if (previous?.plusDays(1) == date) current + 1 else 1
        if (current > best) best = current
        previous = date
    }
    return best
}

private fun averageField(entries: List<MyLifeRepository.Entry>, key: String): Int? {
    val values = entries.mapNotNull { it.payload.optString(key).toIntOrNull()?.takeIf { number -> number in 0..100 } }
    return values.takeIf { it.isNotEmpty() }?.average()?.toInt()
}

private fun csvCell(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyLifeScreen(
    session: SupabaseSessionManager.Session,
    contentPadding: PaddingValues,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val today = remember { LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE) }
    var selectedDate by remember(session.userId) {
        mutableStateOf(if (today.startsWith("2027")) today else "2027-01-02")
    }
    var dateInput by remember(session.userId) { mutableStateOf(if (today.startsWith("2027")) today else "2027-01-02") }
    var yearLoaded by remember(session.userId) { mutableStateOf(false) }
    var selectedMonth by remember(session.userId) { mutableStateOf(selectedDate.take(7)) }
    var activeView by remember(session.userId) { mutableStateOf(1) }
    val values = remember(session.userId) { mutableStateMapOf<String, String>() }
    var stage by remember(session.userId) { mutableStateOf("draft") }
    var yearEntries by remember(session.userId) { mutableStateOf<List<MyLifeRepository.Entry>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var usageImporting by remember { mutableStateOf(false) }
    var usageAccessGranted by remember { mutableStateOf(MyLifeUsageStats.hasUsageAccess(context)) }
    var status by remember { mutableStateOf("") }
    var expandedSection by remember { mutableStateOf<String?>(lifeSections.first().title) }
    var showHistory by remember { mutableStateOf(true) }
    var showDatePicker by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            try {
                val fields = lifeSections.flatMap { it.fields }.distinctBy { it.key }
                context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                    writer.write((listOf("date", "status") + fields.map { it.key }).joinToString(",") { csvCell(it) })
                    writer.newLine()
                    yearEntries.sortedBy { it.date }.forEach { entry ->
                        val cells = listOf(entry.date, entry.stage) + fields.map { entry.payload.optString(it.key) }
                        writer.write(cells.joinToString(",") { csvCell(it) })
                        writer.newLine()
                    }
                } ?: throw IllegalStateException("Could not open the selected file.")
                status = "২০২৭ সালের ${yearEntries.size}টি রেকর্ড CSV হিসেবে export হয়েছে।"
            } catch (_: Exception) {
                status = "CSV export করা যায়নি। আবার চেষ্টা করো।"
            }
        }
    }

    fun loadYear() {
        loading = true
        MyLifeRepository.loadYear(session) { result ->
            if (result.success) {
                yearEntries = result.data.orEmpty()
                yearLoaded = true
                status = ""
            } else status = result.message
            loading = false
        }
    }

    LaunchedEffect(session.userId) {
        usageAccessGranted = MyLifeUsageStats.hasUsageAccess(context)
        loadYear()
    }

    LaunchedEffect(selectedDate, yearLoaded) {
        dateInput = selectedDate
        if (yearLoaded) {
            val entry = yearEntries.firstOrNull { it.date == selectedDate }
            values.clear()
            if (entry != null) {
                entry.payload.keys().forEach { key -> values[key] = entry.payload.optString(key) }
                stage = entry.stage
            } else {
                stage = "draft"
            }
        }
        selectedMonth = selectedDate.take(7)
    }

    val monthEntries = remember(yearEntries, selectedMonth) {
        yearEntries.filter { it.date.startsWith(selectedMonth) }
    }
    val completedDays = yearEntries.count { it.stage == "completed" }
    val totalPrayersCompleted = yearEntries.sumOf { entry -> prayerStatusKeys.count { entry.payload.optString(it) == "পড়েছি" } }
    val longestStreak = longestCompletedStreak(yearEntries)
    val happyAverage = averageField(yearEntries, "mood_happy")
    val sadAverage = averageField(yearEntries, "mood_sad")
    val angryAverage = averageField(yearEntries, "mood_angry")
    val inProgressDays = yearEntries.count { it.stage == "in_progress" }
    val totalSpend = yearEntries.sumOf { it.payload.optString("money_spent").toDoubleOrNull() ?: 0.0 }
    val totalWords = yearEntries.sumOf { it.payload.optString("english_word_count").toIntOrNull() ?: 0 }
    val totalStudyMinutes = yearEntries.sumOf { parseDurationMinutes(it.payload.optString("study_duration")) }
    val totalSleepMinutes = yearEntries.sumOf { parseDurationMinutes(it.payload.optString("sleep_duration")) }
    val monthSpend = monthEntries.sumOf { it.payload.optString("money_spent").toDoubleOrNull() ?: 0.0 }
    val monthWords = monthEntries.sumOf { it.payload.optString("english_word_count").toIntOrNull() ?: 0 }
    val maxMonthlySpend = (1..12).maxOfOrNull { month ->
        yearEntries.filter { it.date.startsWith("2027-${month.toString().padStart(2, '0')}") }
            .sumOf { it.payload.optString("money_spent").toDoubleOrNull() ?: 0.0 }
    }?.coerceAtLeast(1.0) ?: 1.0
    val maxMonthlyWords = (1..12).maxOfOrNull { month ->
        yearEntries.filter { it.date.startsWith("2027-${month.toString().padStart(2, '0')}") }
            .sumOf { it.payload.optString("english_word_count").toIntOrNull() ?: 0 }
    }?.coerceAtLeast(1) ?: 1

    Column(
        modifier = Modifier.fillMaxSize().padding(contentPadding)
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Settings") }
            Spacer(Modifier.weight(1f))
            Text("2027 • Year 1", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        }
        Text("My Life 2027", fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text("প্রতিদিনের জীবন, অভ্যাস ও অগ্রগতির ব্যক্তিগত ডায়েরি।", color = MaterialTheme.colorScheme.onSurfaceVariant)

        TabRow(selectedTabIndex = activeView) {
            listOf("Overview", "Daily log", "History").forEachIndexed { index, label ->
                Tab(
                    selected = activeView == index,
                    onClick = { activeView = index },
                    text = { Text(label) }
                )
            }
        }

        if (activeView == 0) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("2027 at a glance", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("Records", yearEntries.size.toString(), Modifier.weight(1f))
                        MetricTile("Completed", completedDays.toString(), Modifier.weight(1f))
                        MetricTile("In progress", inProgressDays.toString(), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("Expenses", "৳${String.format(Locale.US, "%.0f", totalSpend)}", Modifier.weight(1f))
                        MetricTile("New words", totalWords.toString(), Modifier.weight(1f))
                        MetricTile("Best streak", "$longestStreak days", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("Prayers", "$totalPrayersCompleted / ${yearEntries.size * 5}", Modifier.weight(1f))
                        MetricTile("Mood entries", yearEntries.count { it.payload.has("mood_happy") || it.payload.has("mood_sad") || it.payload.has("mood_angry") }.toString(), Modifier.weight(1f))
                    }
                    Text(
                        "Study: ${totalStudyMinutes / 60}h ${totalStudyMinutes % 60}m  •  Sleep recorded: ${totalSleepMinutes / 60}h ${totalSleepMinutes % 60}m",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    TextButton(onClick = { loadYear() }, enabled = !loading) { Text("Refresh yearly data") }
                }
            }
    
            Text("Yearly calendar", fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text("যে দিনগুলোর রেকর্ড আছে, সেগুলো রঙ দিয়ে চিহ্নিত। দিন নির্বাচন করে রেকর্ড খুলতে পারো।",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendItem(MaterialTheme.colorScheme.primary, "Completed")
                LegendItem(MaterialTheme.colorScheme.tertiary, "In progress")
                LegendItem(MaterialTheme.colorScheme.secondaryContainer, "Draft")
                LegendItem(MaterialTheme.colorScheme.surfaceVariant, "No entry")
            }
            yearMonths.forEach { month ->
                val monthDate = LocalDate.parse("$month-01")
                val monthRows = yearEntries.filter { it.date.startsWith(month) }.associateBy { it.date }
                val firstOffset = monthDate.dayOfWeek.value % 7
                val days = monthDate.lengthOfMonth()
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(monthDate.format(DateTimeFormatter.ofPattern("MMMM")), fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.weight(1f))
                            Text("${monthRows.size} recorded", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            listOf("S", "M", "T", "W", "T", "F", "S").forEach { day ->
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    Text(day, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        val cells = List(firstOffset) { null } + (1..days).map { it }
                        cells.chunked(7).forEach { week ->
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                week.forEach { day ->
                                    if (day == null) {
                                        Spacer(Modifier.weight(1f).height(27.dp))
                                    } else {
                                        val date = "$month-${day.toString().padStart(2, '0')}"
                                        val entry = monthRows[date]
                                        val fill = when (entry?.stage) {
                                            "completed" -> MaterialTheme.colorScheme.primary
                                            "in_progress" -> MaterialTheme.colorScheme.tertiary
                                            "draft" -> MaterialTheme.colorScheme.secondaryContainer
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        }
                                        Box(
                                            Modifier.weight(1f).height(27.dp).clip(RoundedCornerShape(7.dp))
                                                .background(fill)
                                                .clickable { selectedDate = date; dateInput = date; activeView = 1 },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(day.toString(), fontSize = 11.sp,
                                                color = if (entry?.stage == "completed" || entry?.stage == "in_progress")
                                                    MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = if (date == selectedDate) FontWeight.Bold else FontWeight.Normal)
                                        }
                                    }
                                }
                                repeat(7 - week.size) { Spacer(Modifier.weight(1f).height(27.dp)) }
                            }
                        }
                    }
                }
            }
    
            Text("Monthly trends", fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("Expenses (BDT)", fontWeight = FontWeight.SemiBold)
                    (1..12).forEach { month ->
                        val key = "2027-${month.toString().padStart(2, '0')}"
                        val amount = yearEntries.filter { it.date.startsWith(key) }
                            .sumOf { it.payload.optString("money_spent").toDoubleOrNull() ?: 0.0 }
                        TrendBar(monthName(month), amount, maxMonthlySpend, "৳${String.format(Locale.US, "%.0f", amount)}")
                    }
                    HorizontalDivider()
                    Text("New English words", fontWeight = FontWeight.SemiBold)
                    (1..12).forEach { month ->
                        val key = "2027-${month.toString().padStart(2, '0')}"
                        val count = yearEntries.filter { it.date.startsWith(key) }
                            .sumOf { it.payload.optString("english_word_count").toIntOrNull() ?: 0 }
                        TrendBar(monthName(month), count.toDouble(), maxMonthlyWords.toDouble(), count.toString())
                    }
                    HorizontalDivider()
                    Text("Study time (hours)", fontWeight = FontWeight.SemiBold)
                    val monthlyStudy = (1..12).map { month ->
                        val key = "2027-${month.toString().padStart(2, '0')}"
                        yearEntries.filter { it.date.startsWith(key) }
                            .sumOf { parseDurationMinutes(it.payload.optString("study_duration")) } / 60.0
                    }
                    val maxStudy = monthlyStudy.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
                    monthlyStudy.forEachIndexed { index, hours ->
                        TrendBar(monthName(index + 1), hours, maxStudy, String.format(Locale.US, "%.1fh", hours))
                    }
                    HorizontalDivider()
                    Text("Completed days", fontWeight = FontWeight.SemiBold)
                    (1..12).forEach { month ->
                        val key = "2027-${month.toString().padStart(2, '0')}"
                        val count = yearEntries.count { it.date.startsWith(key) && it.stage == "completed" }
                        TrendBar(monthName(month), count.toDouble(), 31.0, count.toString())
                    }
                    HorizontalDivider()
                    Text("Prayers completed", fontWeight = FontWeight.SemiBold)
                    (1..12).forEach { month ->
                        val key = "2027-${month.toString().padStart(2, '0')}"
                        val count = yearEntries.filter { it.date.startsWith(key) }.sumOf { entry ->
                            prayerStatusKeys.count { entry.payload.optString(it) == "পড়েছি" }
                        }
                        TrendBar(monthName(month), count.toDouble(), 155.0, count.toString())
                    }
                    HorizontalDivider()
                    Text("Mood by month (average %)", fontWeight = FontWeight.SemiBold)
                    (1..12).forEach { month ->
                        val key = "2027-${month.toString().padStart(2, '0')}"
                        val monthData = yearEntries.filter { it.date.startsWith(key) }
                        val happy = averageField(monthData, "mood_happy")?.let { "$it" } ?: "—"
                        val sad = averageField(monthData, "mood_sad")?.let { "$it" } ?: "—"
                        val angry = averageField(monthData, "mood_angry")?.let { "$it" } ?: "—"
                        Text("${monthName(month)}  •  Happy $happy%  •  Sad $sad%  •  Angry $angry%",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider()
                    Text("Yearly average recorded mood", fontWeight = FontWeight.SemiBold)
                    Text("Happy: ${happyAverage?.let { "$it%" } ?: "—"}   Sad: ${sadAverage?.let { "$it%" } ?: "—"}   Angry: ${angryAverage?.let { "$it%" } ?: "—"}",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
    
    
        }

        if (activeView == 1) {
            Text("Daily record", fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Selected date", fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { showDatePicker = true }) { Text("Choose date") }
                    }
                    OutlinedTextField(
                        value = dateInput,
                        onValueChange = { candidate -> if (candidate.length <= 10) dateInput = candidate },
                        label = { Text("Date (YYYY-MM-DD)") },
                        supportingText = { Text("২০২৭ সালের তারিখ ব্যবহার করো।") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = {
                            if (parseDateOrNull(dateInput) != null) {
                                selectedDate = dateInput
                            } else {
                                status = "সঠিক ২০২৭ সালের তারিখ লিখে Open চাপো।"
                            }
                        }) { Text("Open date") }
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            OutlinedButton(onClick = { menu = true }) {
                                Text(when (stage) { "completed" -> "Completed"; "in_progress" -> "In progress"; else -> "Draft" })
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                listOf("draft" to "Draft", "in_progress" to "In progress", "completed" to "Completed").forEach { (key, label) ->
                                    DropdownMenuItem(text = { Text(label) }, onClick = { stage = key; menu = false })
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { loadYear() }, enabled = !loading) { Text("Refresh history") }
                    }
                }
            }
    
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Automatic screen-time import", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Android Usage Access অনুমতি দিলে নির্বাচিত দিনের মোট foreground usage এবং Top 5 apps পড়তে পারবে। তথ্য শুধু এই বাটনে চাপলে পড়া হবে; ব্যাকগ্রাউন্ডে নজরদারি হবে না।",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (usageAccessGranted) "Usage Access granted" else "Usage Access not granted",
                            color = if (usageAccessGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium, fontSize = 13.sp)
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { usageAccessGranted = MyLifeUsageStats.hasUsageAccess(context) }) { Text("Refresh") }
                    }
                    if (!usageAccessGranted) {
                        OutlinedButton(
                            onClick = { context.startActivity(MyLifeUsageStats.usageAccessSettingsIntent()) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Grant Usage Access in Android Settings") }
                    }
                    Button(
                        onClick = {
                            usageAccessGranted = MyLifeUsageStats.hasUsageAccess(context)
                            if (!usageAccessGranted) {
                                status = "প্রথমে Android Settings থেকে Usage Access অনুমতি দাও।"
                                context.startActivity(MyLifeUsageStats.usageAccessSettingsIntent())
                            } else {
                                val date = parseDateOrNull(selectedDate)
                                if (date == null || date.isAfter(LocalDate.now())) {
                                    status = "ভবিষ্যতের দিনের screen time এখনো পাওয়া যাবে না।"
                                } else {
                                    usageImporting = true
                                    status = "Android থেকে usage data পড়া হচ্ছে..."
                                    Thread {
                                        val snapshot = runCatching { MyLifeUsageStats.readDay(context, date) }.getOrNull()
                                        Handler(Looper.getMainLooper()).post {
                                            usageImporting = false
                                            if (snapshot == null) {
                                                status = "Usage data পাওয়া যায়নি। Android-এর Usage Access অনুমতি আবার পরীক্ষা করো।"
                                            } else {
                                                values["phone_total"] = MyLifeUsageStats.formatDuration(snapshot.totalForegroundMs)
                                                values["top_apps"] = MyLifeUsageStats.formatTopApps(snapshot.topApps)
                                                values["screen_time_source"] = "Android Usage Access"
                                                values["screen_time_sampled_date"] = snapshot.sampledDate
                                                status = "Screen time ও Top 5 Apps ফর্মে এসেছে। Save daily record চাপলে সংরক্ষিত হবে।"
                                            }
                                        }
                                    }.start()
                                }
                            }
                        },
                        enabled = !usageImporting,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (usageImporting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Text("Import selected day's usage")
                    }
                    Text("Android/OEM-এর UsageStats সীমাবদ্ধতার কারণে পুরোনো দিনের ডেটা সবসময় পাওয়া নাও যেতে পারে।",
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
    
            Text("Daily routine & review", fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text("ফাঁকা মানে Not entered; কাজ না করলে স্পষ্টভাবে Not done লিখে রাখো। যেকোনো অংশ Draft হিসেবে সেভ করা যাবে।",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            lifeSections.forEach { section ->
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                expandedSection = if (expandedSection == section.title) null else section.title
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(section.title, fontWeight = FontWeight.SemiBold)
                                Text(section.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(if (expandedSection == section.title) "−" else "+", fontSize = 22.sp,
                                color = MaterialTheme.colorScheme.primary)
                        }
                        if (expandedSection == section.title) {
                            section.fields.forEach { field ->
                                if (field.options.isNotEmpty()) {
                                    var expanded by remember(field.key) { mutableStateOf(false) }
                                    Box(Modifier.fillMaxWidth()) {
                                        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                                            Text("${field.label}: ${values[field.key].takeUnless { it.isNullOrBlank() } ?: "Select"}")
                                        }
                                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                            field.options.forEach { option ->
                                                DropdownMenuItem(
                                                    text = { Text(option) },
                                                    onClick = { values[field.key] = option; expanded = false }
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    val numericField = field.key in setOf("mood_happy", "mood_sad", "mood_angry", "english_word_count", "duolingo_lessons", "money_spent")
                                    OutlinedTextField(
                                        value = values[field.key].orEmpty(),
                                        onValueChange = { values[field.key] = it },
                                        label = { Text(field.label) },
                                        placeholder = { if (field.hint.isNotBlank()) Text(field.hint) },
                                        modifier = Modifier.fillMaxWidth(),
                                        minLines = if (field.multiline) 3 else 1,
                                        maxLines = if (field.multiline) 6 else 1,
                                        keyboardOptions = if (numericField) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default
                                    )
                                }
                            }
                        }
                    }
                }
            }
    
            Button(
                onClick = {
                    val validDate = parseDateOrNull(selectedDate) != null
                    val moodValid = listOf("mood_happy", "mood_sad", "mood_angry").all { key ->
                        values[key].isNullOrBlank() || (values[key]?.toIntOrNull()?.let { it in 0..100 } == true)
                    }
                    val numericValid =
                        (values["money_spent"].isNullOrBlank() || (values["money_spent"]?.toDoubleOrNull()?.let { it >= 0 } == true)) &&
                        listOf("english_word_count", "duolingo_lessons").all { key ->
                            values[key].isNullOrBlank() || (values[key]?.toIntOrNull()?.let { it >= 0 } == true)
                        }
                    if (!validDate) {
                        status = "সঠিক ২০২৭ সালের তারিখ লিখো (YYYY-MM-DD)।"
                    } else if (!moodValid) {
                        status = "Mood-এর প্রতিটি শতাংশ ০ থেকে ১০০-এর মধ্যে হতে হবে।"
                    } else if (!numericValid) {
                        status = "খরচ, শব্দের সংখ্যা ও lesson সংখ্যা শূন্য বা তার বেশি সংখ্যা হতে হবে।"
                    } else {
                        saving = true
                        status = "Saving your private record..."
                        val payload = JSONObject()
                        values.forEach { (key, value) -> payload.put(key, value) }
                        durationBetween(values["night_sleep"].orEmpty(), values["wake_time"].orEmpty())?.let { calculated ->
                            payload.put("sleep_duration", calculated)
                            values["sleep_duration"] = calculated
                        }
                        durationBetween(values["nap_start"].orEmpty(), values["nap_end"].orEmpty())?.let { calculated ->
                            payload.put("day_nap", calculated)
                            values["day_nap"] = calculated
                        }
                        if (values["english_word_count"].isNullOrBlank() && !values["english_words"].isNullOrBlank()) {
                            val count = countVocabularyLines(values["english_words"].orEmpty())
                            payload.put("english_word_count", count.toString())
                            values["english_word_count"] = count.toString()
                        }
                        if (values["money_spent"].isNullOrBlank() && !values["expense_reasons"].isNullOrBlank()) {
                            val total = sumExpenseLines(values["expense_reasons"].orEmpty())
                            if (total > 0) {
                                payload.put("money_spent", total.toString())
                                values["money_spent"] = total.toString()
                            }
                        }
                        MyLifeRepository.save(session, selectedDate, stage, payload) { result ->
                            saving = false
                            if (result.success && result.data != null) {
                                yearEntries = (yearEntries.filterNot { it.date == result.data.date } + result.data).sortedByDescending { it.date }
                                status = "রেকর্ড সফলভাবে সংরক্ষিত হয়েছে।"
                            } else {
                                status = result.message
                            }
                        }
                    }
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text("Save daily record")
            }
            if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
    
    
        }

        if (activeView == 2) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Monthly history", fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { showHistory = !showHistory }) { Text(if (showHistory) "Hide" else "Show") }
                        }
                        var monthMenu by remember { mutableStateOf(false) }
                        Box {
                            OutlinedButton(onClick = { monthMenu = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(monthName(selectedMonth.takeLast(2).toIntOrNull() ?: 1) + " 2027")
                            }
                            DropdownMenu(expanded = monthMenu, onDismissRequest = { monthMenu = false }) {
                                yearMonths.forEach { month ->
                                    DropdownMenuItem(
                                        text = { Text(monthName(month.takeLast(2).toInt()) + " 2027") },
                                        onClick = { selectedMonth = month; monthMenu = false }
                                    )
                                }
                            }
                        }
                        Text("রেকর্ড: ${monthEntries.size} দিন • Completed: ${monthEntries.count { it.stage == "completed" }} • খরচ: ৳${String.format(Locale.US, "%.0f", monthSpend)} • শব্দ: $monthWords",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (showHistory) {
                            if (monthEntries.isEmpty()) Text("এই মাসে এখনো কোনো রেকর্ড নেই।", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            monthEntries.sortedByDescending { it.date }.forEach { entry ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { selectedDate = entry.date; dateInput = entry.date; activeView = 1 }.padding(vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(entry.date, fontWeight = FontWeight.Medium)
                                        Text(
                                            when (entry.stage) {
                                                "completed" -> "Completed"
                                                "in_progress" -> "In progress"
                                                else -> "Draft"
                                            },
                                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text("Open ›", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
        
                OutlinedButton(
                    onClick = { exportLauncher.launch("MyLife-2027.csv") },
                    enabled = yearEntries.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Export all 2027 records as CSV") }
                Text(
                    "Privacy: রেকর্ড শুধু তোমার সাইন-ইন করা অ্যাকাউন্টের জন্য। Screen Time কেবল তোমার অনুমতিতে, import বাটনে চাপলে পড়া হয়। CSV export নিজে নির্বাচন করে সংরক্ষণ করবে।",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
        }
    }

    if (showDatePicker) {
        val initialDate = parseDateOrNull(selectedDate) ?: LocalDate.of(2027, 1, 2)
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val year = java.time.Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).year
                    return year == 2027
                }
                override fun isSelectableYear(year: Int): Boolean = year == 2027
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val chosen = java.time.Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        selectedDate = chosen.format(DateTimeFormatter.ISO_LOCAL_DATE)
                        dateInput = selectedDate
                    }
                    showDatePicker = false
                }) { Text("Select") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

@Composable
private fun TrendBar(label: String, value: Double, maxValue: Double, valueLabel: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, modifier = Modifier.width(34.dp), fontSize = 11.sp)
        Box(
            Modifier.weight(1f).height(9.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            val fraction = (value / maxValue).toFloat().coerceIn(0f, 1f)
            Box(
                Modifier.fillMaxHeight().fillMaxWidth(fraction).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
        Text(valueLabel, modifier = Modifier.widthIn(min = 34.dp), fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun monthName(month: Int): String = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
).getOrElse(month - 1) { "Jan" }

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Text(label, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
