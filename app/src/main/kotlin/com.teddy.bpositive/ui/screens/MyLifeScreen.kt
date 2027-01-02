package com.teddy.bpositive.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teddy.bpositive.data.MyLifeRepository
import com.teddy.bpositive.data.SupabaseSessionManager
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.time.LocalDate

private data class LifeField(val key: String, val label: String, val hint: String = "", val multiline: Boolean = false)
private data class LifeSection(val title: String, val description: String, val fields: List<LifeField>)

private val lifeSections = listOf(
    LifeSection("Daily routine & schedule", "দিনের কাজ, সময় এবং সম্পন্ন/অসম্পন্ন কাজ লিখে রাখো।", listOf(
        LifeField("schedule", "আজকের Schedule / Activities", "সময় অনুযায়ী কাজ লিখো; প্রতিটি কাজের পাশে Done / Not done লিখতে পারো।", true),
        LifeField("wake_time", "ঘুম থেকে ওঠার সময়", "যেমন 06:30 AM"),
        LifeField("morning_exercise", "সকালের ব্যায়াম", "কী করেছ এবং কতক্ষণ"),
        LifeField("afternoon_walk", "বিকেলের হাঁটা", "কতক্ষণ / কত দূর"),
        LifeField("sports", "খেলাধুলা", "খেলার ধরন ও সময়"),
        LifeField("day_nap", "দুপুরের ঘুম", "শুরু–শেষ সময় অথবা মোট মিনিট"),
        LifeField("night_sleep", "রাতে ঘুমানোর সময়", "যেমন 11:00 PM"),
        LifeField("sleep_duration", "রাতের ঘুমের মোট সময়", "যেমন 7 ঘণ্টা 30 মিনিট")
    )),
    LifeSection("Meals & hydration", "খাবারের বিবরণ ও পানি পান।", listOf(
        LifeField("breakfast", "সকালের নাশতা", "কী খেয়েছ এবং কয়টায়", true),
        LifeField("lunch", "দুপুরের খাবার", "কী খেয়েছ এবং কয়টায়", true),
        LifeField("dinner", "রাতের খাবার", "কী খেয়েছ এবং কয়টায়", true),
        LifeField("water", "পানি পান", "গ্লাস / লিটার")
    )),
    LifeSection("Prayer log", "প্রতিটি ওয়াক্তের অবস্থা ও সময়।", listOf(
        LifeField("fajr", "ফজর", "পড়েছ কি না এবং সময়"),
        LifeField("dhuhr", "যোহর", "পড়েছ কি না এবং সময়"),
        LifeField("asr", "আসর", "পড়েছ কি না এবং সময়"),
        LifeField("maghrib", "মাগরিব", "পড়েছ কি না এবং সময়"),
        LifeField("isha", "এশা", "পড়েছ কি না এবং সময়")
    )),
    LifeSection("Study, English & learning", "পড়াশোনা, নতুন শব্দ এবং Duolingo।", listOf(
        LifeField("study_duration", "মোট পড়াশোনার সময়", "যেমন 2 ঘণ্টা 15 মিনিট"),
        LifeField("study_details", "কী পড়েছ", "বিষয় ও অগ্রগতি", true),
        LifeField("english_word_count", "নতুন English শব্দের সংখ্যা"),
        LifeField("english_words", "আজ শেখা English শব্দের তালিকা", "শব্দ — অর্থ", true),
        LifeField("duolingo_done", "Duolingo সম্পন্ন?", "Yes / No"),
        LifeField("duolingo_lessons", "Duolingo lesson সংখ্যা")
    )),
    LifeSection("Phone usage", "প্রথম সংস্করণে Screen Time ও Top 5 অ্যাপ হাতে লিখে রাখো।", listOf(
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
        LifeField("special_day", "আজ কি বিশেষ কোনো দিন?", "Yes / No"),
        LifeField("special_reason", "বিশেষ হওয়ার কারণ", "", true),
        LifeField("other_notes", "অতিরিক্ত নোট", "", true)
    ))
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyLifeScreen(
    session: SupabaseSessionManager.Session,
    contentPadding: PaddingValues,
    onBack: () -> Unit
) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time) }
    var selectedDate by remember(session.userId) { mutableStateOf(if (today.startsWith("2027")) today else "2027-01-02") }
    var selectedMonth by remember(session.userId) { mutableStateOf(selectedDate.take(7)) }
    val values = remember(session.userId) { mutableStateMapOf<String, String>() }
    var stage by remember(session.userId) { mutableStateOf("draft") }
    var entries by remember(session.userId) { mutableStateOf<List<MyLifeRepository.Entry>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var expandedSection by remember { mutableStateOf<String?>(lifeSections.first().title) }
    var showHistory by remember { mutableStateOf(true) }

    fun loadMonth() {
        if (!selectedMonth.matches(Regex("2027-(0[1-9]|1[0-2])"))) {
            status = "মাসটি YYYY-MM ফরম্যাটে লিখো (২০২৭ সালের মধ্যে)।"
            return
        }
        loading = true
        MyLifeRepository.loadMonth(session, selectedMonth) { result ->
            if (result.success) {
                entries = result.data.orEmpty()
                val existing = entries.firstOrNull { it.date == selectedDate }
                if (existing != null) {
                    values.clear()
                    existing.payload.keys().forEach { key -> values[key] = existing.payload.optString(key) }
                    stage = existing.stage
                } else {
                    values.clear()
                    stage = "draft"
                }
                status = ""
            } else status = result.message
            loading = false
        }
    }

    LaunchedEffect(session.userId, selectedMonth) { loadMonth() }

    fun chooseEntry(entry: MyLifeRepository.Entry) {
        selectedDate = entry.date
        values.clear()
        entry.payload.keys().forEach { key -> values[key] = entry.payload.optString(key) }
        stage = entry.stage
        status = ""
    }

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
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Daily record", fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = selectedDate,
                    onValueChange = { candidate ->
                        if (candidate.length <= 10) {
                            selectedDate = candidate
                            if (candidate.length >= 7 && candidate.substring(0, 7).matches(Regex("2027-(0[1-9]|1[0-2])"))) {
                                selectedMonth = candidate.substring(0, 7)
                            }
                        }
                    },
                    label = { Text("তারিখ (YYYY-MM-DD)") },
                    supportingText = { Text("২০২৭ সালের তারিখ লিখে পুরোনো রেকর্ড খুলতে পারো।") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Record status", fontSize = 13.sp)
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
                    TextButton(onClick = { loadMonth() }, enabled = !loading) { Text("Reload") }
                }
            }
        }

        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("2027 progress snapshot", fontWeight = FontWeight.SemiBold)
                val completed = entries.count { it.stage == "completed" }
                val monthlySpend = entries.sumOf { it.payload.optString("money_spent").toDoubleOrNull() ?: 0.0 }
                val monthlyWords = entries.sumOf { it.payload.optString("english_word_count").toIntOrNull() ?: 0 }
                Text("এই মাসে রেকর্ড: ${entries.size} দিন  •  Completed: $completed দিন")
                Text("নথিভুক্ত খরচ: ৳${String.format(Locale.US, "%.2f", monthlySpend)}  •  নতুন শব্দ: $monthlyWords")
                Text("প্রতিদিনের তথ্য পূরণ না করলেও পরে ফিরে এসে যোগ করতে পারবে।", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Text("Daily routine & review", fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text("ফর্মের যেকোনো অংশ পূরণ করে Draft হিসেবে সেভ করতে পারো। ফাঁকা মানে Not entered; নিজে Not done লিখলে সেটিই রেকর্ড হবে।",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

        lifeSections.forEach { section ->
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clickable { expandedSection = if (expandedSection == section.title) null else section.title },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(section.title, fontWeight = FontWeight.SemiBold)
                            Text(section.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(if (expandedSection == section.title) "−" else "+", fontSize = 22.sp, color = MaterialTheme.colorScheme.primary)
                    }
                    if (expandedSection == section.title) {
                        section.fields.forEach { field ->
                            OutlinedTextField(
                                value = values[field.key].orEmpty(),
                                onValueChange = { values[field.key] = it },
                                label = { Text(field.label) },
                                placeholder = { if (field.hint.isNotBlank()) Text(field.hint) },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = if (field.multiline) 3 else 1,
                                maxLines = if (field.multiline) 6 else 1
                            )
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                val validDate = runCatching { LocalDate.parse(selectedDate).year == 2027 }.getOrDefault(false)
                if (!validDate) {
                    status = "সঠিক ২০২৭ সালের তারিখ লিখো (YYYY-MM-DD)।"
                } else {
                    saving = true
                    status = "Saving your private record..."
                    val payload = JSONObject()
                    values.forEach { (key, value) -> payload.put(key, value) }
                    MyLifeRepository.save(session, selectedDate, stage, payload) { result ->
                        saving = false
                        status = if (result.success) "Saved securely. Your record is private to this account." else result.message
                        if (result.success) loadMonth()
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

        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Monthly history", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { showHistory = !showHistory }) { Text(if (showHistory) "Hide" else "Show") }
                }
                OutlinedTextField(
                    value = selectedMonth,
                    onValueChange = { if (it.length <= 7) selectedMonth = it },
                    label = { Text("মাস (YYYY-MM)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (showHistory) {
                    if (entries.isEmpty() && !loading) Text("এই মাসে এখনো কোনো রেকর্ড নেই।", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    entries.forEach { entry ->
                        Row(
                            Modifier.fillMaxWidth().clickable { chooseEntry(entry) }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(entry.date, fontWeight = FontWeight.Medium)
                                Text(when (entry.stage) { "completed" -> "Completed"; "in_progress" -> "In progress"; else -> "Draft" },
                                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("Open ›", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
        Text("Privacy: শুধু তোমার সাইন-ইন করা অ্যাকাউন্টের মালিকানা-ভিত্তিক রেকর্ড। অ্যাডমিন প্যানেলে My Life ডেটা দেখানোর কোনো ব্যবস্থা নেই।",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
