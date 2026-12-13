package app.strideform

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        val stream = journal.data.catch {
            Toast.makeText(this@MainActivity, "Couldn’t read your journal. Reopen the app to retry.", Toast.LENGTH_LONG).show()
        }
        lifecycleScope.launch {
            if (stream.firstOrNull()?.drive?.pending == true) queueBackup()
        }
        val save: Save = { change ->
            lifecycleScope.launch {
                try {
                    val updated = journal.updateData { it.edited(change) }
                    if (updated.drive?.pending == true) queueBackup()
                } catch (e: java.io.IOException) {
                    Toast.makeText(this@MainActivity, "Couldn’t save. Check available storage and retry.", Toast.LENGTH_LONG).show()
                }
            }
        }
        setContent {
            val data by stream.collectAsStateWithLifecycle(null)
            MaterialTheme(colorScheme = scheme) {
                Surface(color = Ink, modifier = Modifier.fillMaxSize()) {
                    data?.let { App(it, save) }
                }
            }
        }
    }
}

private val tabs = listOf("Today", "Train", "Food", "Life", "Trends")
private val icons = listOf(Icons.Rounded.Home, Icons.Rounded.FitnessCenter, Icons.Rounded.Restaurant,
    Icons.Rounded.Favorite, Icons.Rounded.BarChart)

@Composable
internal fun App(j: Journal, save: Save) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var today by remember { mutableStateOf(LocalDate.now().toString()) }
    var date by rememberSaveable { mutableStateOf(today) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var profile by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            val newDay = LocalDate.now().toString()
            if (date == today) date = newDay
            today = newDay
            delay(15000)
        }
    }
    BackHandler(tab != 0 || date != today) { tab = 0; date = today }
    Scaffold(containerColor = Ink, bottomBar = {
        NavigationBar(containerColor = Panel, tonalElevation = 0.dp) {
            tabs.forEachIndexed { i, title ->
                NavigationBarItem(tab == i, onClick = { tab = i },
                    icon = { Icon(icons[i], null) }, label = { Text(title) },
                    colors = NavigationBarItemDefaults.colors(selectedTextColor = Lime,
                        unselectedIconColor = Muted, unselectedTextColor = Muted))
            }
        }
    }) { padding ->
        Column(Modifier.padding(padding)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.stride), null, Modifier.size(42.dp))
                Text("STRIDEFORM", fontFamily = Condensed, fontSize = 21.sp, letterSpacing = 1.1.sp)
                Spacer(Modifier.weight(1f))
                if (date != today) TextButton(onClick = { date = today }) { Text("Today") }
                IconButton(onClick = { profile = true }) {
                    Icon(Icons.Rounded.AccountCircle, "Profile and backup",
                        tint = if (j.drive?.problem != null) Peach else White)
                }
                IconButton(onClick = { settings = true }) { Icon(Icons.Rounded.Tune, "Preferences") }
            }
            key(tab, date, tab == 1 && j.active != null) {
                val scroll = rememberScrollState()
                Column(Modifier.fillMaxSize().verticalScroll(scroll)
                    .padding(horizontal = 18.dp).padding(bottom = 28.dp), verticalArrangement = Gap) {
                    if (tab != 1 || j.active == null) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Title(if (tab == 0 && date != today) "Day" else tabs[tab], 40)
                            DateButton(date) { date = it }
                        }
                    }
                    when (tab) {
                        0 -> Dashboard(j, date, today, save, { date = it }, { tab = it })
                        1 -> Training(j, date, today, save, scroll) { tab = 4 }
                        2 -> Nutrition(j, date, today, save) { settings = true }
                        3 -> Life(j, date, today, save) { settings = true }
                        4 -> Trends(j, date, save)
                    }
                }
            }
        }
    }
    if (profile) ProfileSheet(j, save, onRestore = { tab = 0; date = today }) { profile = false }
    if (settings) Preferences(j.settings, { settings = false }) { value ->
        save { it.copy(settings = value) }
        settings = false
    }
}

@Composable
private fun Preferences(p: Settings, close: () -> Unit, done: (Settings) -> Unit) {
    var choice by remember { mutableStateOf(p) }
    var kcal by remember { mutableStateOf(p.kcal?.toString().orEmpty()) }
    var protein by remember { mutableStateOf(p.protein?.toString().orEmpty()) }
    Sheet("Preferences", close) {
        Label("Training goal")
        Choices(listOf("Muscle", "Strength", "Endurance"), choice.focus) { choice = choice.copy(focus = it) }
        Label("Available equipment")
        Choices(listOf("Gym", "Dumbbells", "Bodyweight"), choice.gear) { choice = choice.copy(gear = it) }
        Label("Training days per week")
        Choices((1..7).map { it.toString() }, choice.days.toString()) { choice = choice.copy(days = it.toInt()) }
        Label("Weight unit")
        Choices(listOf("kg", "lb"), choice.unit) { choice = choice.copy(unit = it) }
        Label("Rest between sets · seconds")
        Choices(listOf("30", "60", "90", "120", "180"), choice.rest.toString()) { choice = choice.copy(rest = it.toInt()) }
        Label("Optional daily targets")
        Row(horizontalArrangement = Gap) {
            Field("Calories", kcal, Modifier.weight(1f), true) { kcal = it }
            Field("Protein (g)", protein, Modifier.weight(1f), true) { protein = it }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Andro / cycle journal", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Switch(choice.showCycles, { choice = choice.copy(showCycles = it) })
        }
        Detail("Hiding cycles keeps your entries. Backups include hidden cycles. Manage Google Drive in Profile.")
        val valid = listOf(kcal, protein).all { it.isEmpty() || (it.toIntOrNull() ?: 0) > 0 }
        if (!valid) Detail("Use positive whole numbers or leave blank.", Peach)
        Action("Save preferences", valid) {
            done(choice.copy(kcal = kcal.toIntOrNull(), protein = protein.toIntOrNull()))
        }
    }
}
