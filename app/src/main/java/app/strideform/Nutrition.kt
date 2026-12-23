package app.strideform

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val slots = listOf("Breakfast", "Lunch", "Dinner", "Snack")

@Composable
fun Nutrition(j: Journal, date: String, today: String, save: Save, settings: () -> Unit) {
    var editor by rememberSaveable { mutableStateOf(false) }
    var plan by rememberSaveable { mutableStateOf(false) }
    val entries = j.meals.filter { it.date == date }
    val planned = entries.filter { it.planned }
    val meals = if (date > today) planned else j.eaten(date)
    Tile {
        Label(if (date > today) "Planned" else "Consumed", Lime)
        val kcal = meals.sumOf { it.kcal }.roundToInt()
        val protein = meals.sumOf { it.protein }.roundToInt()
        Title("$kcal kcal", 36)
        j.settings.kcal?.let { Target(kcal, it, "kcal", Lime) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Macro("Protein", protein, Aqua)
            Macro("Carbs", meals.sumOf { it.carbs }.roundToInt(), Lilac)
            Macro("Fat", meals.sumOf { it.fat }.roundToInt(), Peach)
        }
        j.settings.protein?.let { Target(protein, it, "g protein", Aqua) }
        TextButton(onClick = settings) { Text("Edit targets") }
    }
    if (date <= today) Action("Log food", icon = Icons.Rounded.Add) { plan = false; editor = true }
    OutlinedButton(onClick = { plan = true; editor = true }, Modifier.fillMaxWidth()) { Text("Plan a meal") }
    if (planned.isNotEmpty() && date <= today) {
        Detail("Planned separately  •  ${planned.sumOf { it.kcal }.roundToInt()} kcal")
    }
    if (entries.isEmpty()) Tile {
        LineRow("Build your menu", "Search USDA foods or enter a meal from its label.", Icons.Rounded.RestaurantMenu)
    }
    slots.forEach { slot ->
        val group = entries.filter { it.slot == slot }
        if (group.isNotEmpty()) {
            Title(slot)
            group.forEach { meal ->
                Tile {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            Label(if (meal.planned) "Planned" else "Eaten", if (meal.planned) Lilac else Lime)
                        }
                        Remove("food") { save { it.copy(meals = it.meals - meal) } }
                    }
                    Text(meal.name)
                    Detail("${meal.kcal.roundToInt()} kcal  •  P ${meal.protein.fmt()}g  /  C ${meal.carbs.fmt()}g  /  F ${meal.fat.fmt()}g")
                    Detail(meal.source)
                    TextButton(onClick = { save { journal ->
                        journal.copy(meals = journal.meals.map { if (it.id == meal.id) it.copy(planned = !meal.planned) else it })
                    } }, enabled = date <= today) { Text(if (meal.planned) "Mark eaten" else "Move to plan") }
                }
            }
        }
    }
    if (editor) FoodEditor(date, plan, j.meals, { editor = false }) { meal ->
        save { it.copy(meals = it.meals + meal) }
        editor = false
    }
}

@Composable
private fun Macro(title: String, grams: Int, color: Color) {
    Column {
        Label(title, color)
        Title("$grams g", 24)
    }
}

@Composable
private fun Target(amount: Int, target: Int, unit: String, tint: Color) {
    LinearProgressIndicator(progress = { (amount.toFloat() / target).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth(), color = tint, trackColor = Line)
    Detail("$amount of $target $unit")
}

internal data class Food(val name: String, val id: String, val per100g: List<Double?>) {
    fun portion(date: String, slot: String, grams: Double, plan: Boolean): Meal {
        val n = per100g.map { it?.times(grams / 100) }
        return Meal(date, slot, "$name · ${grams.fmt()} g", n[0]!!, n[1]!!, n[2]!!, n[3]!!, plan,
            "USDA SR Legacy  •  FDC $id", n[4], n[5])
    }
}

@Composable
private fun FoodEditor(date: String, plan: Boolean, meals: List<Meal>,
                       close: () -> Unit, done: (Meal) -> Unit) {
    var target by rememberSaveable { mutableStateOf(date) }
    var slot by rememberSaveable { mutableStateOf(slots.first()) }
    var mode by rememberSaveable { mutableStateOf("USDA") }
    Sheet(if (plan) "Plan meal" else "Log food", close) {
        if (plan) DateButton(target) { target = it }
        Choices(slots, slot) { slot = it }
        Choices(listOf("USDA", "Manual", "Recent"), mode) { mode = it }
        when (mode) {
            "USDA" -> FoodSearch(target, slot, plan, done)
            "Manual" -> ManualFood(target, slot, plan, done)
            else -> {
                if (meals.isEmpty()) Detail("Your saved foods will appear here.")
                meals.asReversed().distinctBy { it.name }.take(15).forEach { meal ->
                    LineRow(meal.name, "${meal.kcal.roundToInt()} kcal  •  ${meal.source}", Icons.Rounded.Add) {
                        done(meal.copy(id = id(), date = target, slot = slot, planned = plan, planId = null))
                    }
                }
            }
        }
    }
}

@Composable
internal fun foodCatalog(): List<Food> {
    val context = LocalContext.current
    val foods by produceState(initialValue = emptyList<Food>()) {
        value = withContext(Dispatchers.IO) {
            context.assets.open("usda.tsv").bufferedReader().useLines { lines ->
                lines.map { line ->
                    val fields = line.split('\t')
                    Food(fields[0], fields[1], fields.drop(2).map { it.toDoubleOrNull() })
                }.toList()
            }
        }
    }
    return foods
}

@Composable
private fun FoodSearch(date: String, slot: String, plan: Boolean, done: (Meal) -> Unit) {
    val foods = foodCatalog()
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var grams by rememberSaveable { mutableStateOf("100") }
    val food = foods.find { it.id == selected }
    if (food == null) {
        Field("Search 7,448 foods", query) { query = it }
        val results = remember(query, foods) {
            val terms = query.trim().split(" ")
            if (query.isBlank()) foods.filter { it.id in listOf("171477","173944","168878","171287","170894","171688") }
            else foods.filter { item -> terms.all { item.name.contains(it, true) } }
                .sortedBy { it.name.length }.take(30)
        }
        if (foods.isEmpty()) LinearProgressIndicator()
        else if (results.isEmpty()) Detail("Try a shorter search or enter a custom meal.")
        results.forEach { f ->
            LineRow(f.name, "${f.per100g[0]?.fmt()} kcal per 100 g") { selected = f.id }
        }
    } else {
        Text(food.name)
        TextButton(onClick = { selected = null }) { Text("Change food") }
        Field("Portion (g)", grams, number = true) { grams = it }
        val amount = grams.toDoubleOrNull() ?: 0.0
        val meal = food.portion(date, slot, amount, plan)
        Detail(meal.source, Aqua)
        Title("${meal.kcal.roundToInt()} kcal")
        Detail("Protein ${meal.protein.fmt()} g  •  Carbs ${meal.carbs.fmt()} g  •  Fat ${meal.fat.fmt()} g")
        Detail("Fiber ${meal.fiber?.fmt() ?: "—"} g  •  Sodium ${meal.sodium?.fmt() ?: "—"} mg")
        Action("Add to ${slot.lowercase()}", amount > 0 && amount <= 10000) { done(meal) }
    }
}

@Composable
private fun ManualFood(date: String, slot: String, plan: Boolean, done: (Meal) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var kcal by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    var carbs by rememberSaveable { mutableStateOf("") }
    var fat by rememberSaveable { mutableStateOf("") }
    Field("Food or meal", name) { name = it }
    Field("Calories per portion", kcal, number = true) { kcal = it }
    Field("Protein (g)", protein, number = true) { protein = it }
    Field("Carbs (g)", carbs, number = true) { carbs = it }
    Field("Fat (g)", fat, number = true) { fat = it }
    Action("Add to ${slot.lowercase()}", name.isNotBlank() &&
        listOf(kcal, protein, carbs, fat).all { (it.toDoubleOrNull() ?: -1.0) in 0.0..50000.0 }) {
        done(Meal(date, slot, name.trim(), kcal.toDouble(), protein.toDouble(), carbs.toDouble(), fat.toDouble(), plan))
    }
}
