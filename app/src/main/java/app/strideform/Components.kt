package app.strideform

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

val Ink = Color(0xff0d1012)
val Panel = Color(0xff191d20)
val Muted = Color(0xffa7b0b4)
val Line = Color(0xff303639)
val Lime = Color(0xffc6fa60)
val Aqua = Color(0xff71dcea)
val Peach = Color(0xffffad82)
val Lilac = Color(0xffc9aeff)
val White = Color(0xfff5f6f3)
val Condensed = FontFamily(Font(R.font.barlow))
val Shape = RoundedCornerShape(20.dp)
val Gap = Arrangement.spacedBy(12.dp)
val scheme = darkColorScheme(primary = Lime, onPrimary = Ink, background = Ink,
    surface = Panel, onSurface = White, onBackground = White, surfaceVariant = Line,
    onSurfaceVariant = Muted, outline = Color(0xff687174), secondaryContainer = Lime, onSecondaryContainer = Ink)

@Composable
fun Title(text: String, size: Int = 28, color: Color = White) {
    Text(text.uppercase(), fontFamily = Condensed, fontSize = size.sp, color = color,
        lineHeight = (size + 2).sp)
}

@Composable
fun Detail(text: String, color: Color = Muted) {
    Text(text, fontSize = 14.sp, lineHeight = 20.sp, color = color)
}

@Composable
fun Label(text: String, color: Color = Muted) {
    Text(text.uppercase(), color = color, fontSize = 11.sp,
        letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold)
}

@Composable
fun Tile(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().background(Panel, Shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
fun Action(text: String, enabled: Boolean = true, icon: ImageVector? = null, click: () -> Unit) {
    Button(onClick = click, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
        shape = RoundedCornerShape(14.dp)) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

@Composable
fun LineRow(title: String, sub: String = "", icon: ImageVector? = null, color: Color = Lime,
            action: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().then(if (action != null) Modifier.clickable(onClick = action) else Modifier)
        .heightIn(min = 48.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Gap) {
        if (icon != null) Icon(icon, null, Modifier.size(25.dp), tint = color)
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (sub.isNotBlank()) Detail(sub)
        }
        if (action != null) Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
    }
}

@Composable
fun Field(label: String, value: String, modifier: Modifier = Modifier, number: Boolean = false,
          multi: Boolean = false, change: (String) -> Unit) {
    OutlinedTextField(value, { raw ->
        if (!number) change(raw.take(if (multi) 1500 else 200))
        else {
            val cleaned = raw.replace(',', '.')
            if (cleaned.matches(Regex("[0-9]{0,6}([.][0-9]{0,2})?"))) change(cleaned)
        }
    }, label = { Text(label) }, singleLine = !multi, modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text))
}

@Composable
fun Choices(options: List<String>, chosen: String, select: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { label ->
            FilterChip(chosen == label, { select(label) }, label = { Text(label) },
                shape = RoundedCornerShape(20.dp))
        }
    }
}

@Composable
fun Remove(label: String, onRemove: () -> Unit) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { confirm = true }) {
        Icon(Icons.Rounded.DeleteOutline, "Delete $label", tint = Muted)
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Delete $label?") },
        confirmButton = { TextButton(onClick = { confirm = false; onRemove() }) { Text("Delete", color = Peach) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = close, containerColor = Panel,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 32.dp), verticalArrangement = Gap) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Title(title, 32) }
                IconButton(close) { Icon(Icons.Rounded.Close, "Close") }
            }
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateButton(date: String, label: String = "", onPick: (String) -> Unit) {
    var show by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { show = true }) {
        Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label + LocalDate.parse(date).format(DateTimeFormatter.ofPattern("MMM d, yyyy")))
    }
    if (show) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = LocalDate.parse(date).toEpochDay() * 86400000)
        DatePickerDialog(onDismissRequest = { show = false }, confirmButton = {
            TextButton(onClick = {
                picker.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(it / 86400000).toString()) }
                show = false
            }) { Text("Select") }
        }) { DatePicker(picker) }
    }
}
