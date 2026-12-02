package com.example.quickcalorielogger

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    private lateinit var csvExportLauncher:
        androidx.activity.result.ActivityResultLauncher<String>
    private lateinit var bodyCsvExportLauncher:
        androidx.activity.result.ActivityResultLauncher<String>
    private var pendingCsvExport: String? = null
    private var pendingBodyCsvExport: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        csvExportLauncher = registerForActivityResult(
            ActivityResultContracts.CreateDocument("text/csv")
        ) { uri ->
            if (uri == null) return@registerForActivityResult
            val csv = pendingCsvExport
            pendingCsvExport = null
            if (csv == null) return@registerForActivityResult
            try {
                contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(csv) }
                Toast.makeText(this, "Nutrition data exported", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(this, "Unable to export CSV", Toast.LENGTH_SHORT).show()
            }
        }
        bodyCsvExportLauncher = registerForActivityResult(
            ActivityResultContracts.CreateDocument("text/csv")
        ) { uri ->
            if (uri == null) return@registerForActivityResult
            val csv = pendingBodyCsvExport
            pendingBodyCsvExport = null
            if (csv == null) return@registerForActivityResult
            try {
                contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(csv) }
                Toast.makeText(this, "Body composition data exported", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(this, "Unable to export CSV", Toast.LENGTH_SHORT).show()
            }
        }
        setContent { LargeLanguageMealsScreen() }
    }

    fun exportCsv(csv: String) {
        pendingCsvExport = csv
        csvExportLauncher.launch("large-language-meals-${LocalDate.now()}.csv")
    }

    fun exportBodyCsv(csv: String) {
        pendingBodyCsvExport = csv
        bodyCsvExportLauncher.launch("large-language-body-composition-${LocalDate.now()}.csv")
    }
}

enum class ExportRange(val label: String) {
    LAST_WEEK("Last week"),
    LAST_MONTH("Last month"),
    LAST_6_MONTHS("Last 6 months"),
    LAST_YEAR("Last year"),
    ALL_TIME("All time"),
    CUSTOM("Custom range")
}

enum class RecentMealsRange(val label: String) {
    LAST_DAY("Last day"),
    LAST_WEEK("Last week"),
    LAST_MONTH("Last month"),
    CUSTOM("Custom range")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LargeLanguageMealsScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val healthConnect = remember { HealthConnectManager(context) }
    val gemini = remember { GeminiRepository() }
    val foodStore = remember { FoodPresetStore(context) }
    val scope = rememberCoroutineScope()
    var description by remember { mutableStateOf(TextFieldValue("")) }
    var mealDate by remember { mutableStateOf(LocalDate.now()) }
    var selectedModel by remember { mutableStateOf(GeminiModel.HYDROGEN) }
    var lastMeals by remember { mutableStateOf<List<ParsedMeal>>(emptyList()) }
    var recentMeals by remember { mutableStateOf<List<ParsedMeal>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    var recentStatus by remember { mutableStateOf<String?>(null) }
    var recentRange by remember { mutableStateOf(RecentMealsRange.LAST_DAY) }
    var recentRangeMenuExpanded by remember { mutableStateOf(false) }
    var recentCustomStartDate by remember { mutableStateOf(LocalDate.now().minusDays(1)) }
    var recentCustomEndDate by remember { mutableStateOf(LocalDate.now()) }
    var recentCustomStartPickerOpen by remember { mutableStateOf(false) }
    var recentCustomEndPickerOpen by remember { mutableStateOf(false) }
    var recentMealsMinimized by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var pendingRequest by remember { mutableStateOf<Pair<String, LocalDate>?>(null) }
    var pendingSupplementDate by remember { mutableStateOf<LocalDate?>(null) }
    var isLoggingSupplement by remember { mutableStateOf(false) }
    var pendingDeleteMeal by remember { mutableStateOf<ParsedMeal?>(null) }
    var pendingRefresh by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf(false) }
    var exportRange by remember { mutableStateOf(ExportRange.LAST_MONTH) }
    var exportMenuExpanded by remember { mutableStateOf(false) }
    var exportDialogOpen by remember { mutableStateOf(false) }
    var customStartDate by remember { mutableStateOf(LocalDate.now().minusMonths(1)) }
    var customEndDate by remember { mutableStateOf(LocalDate.now()) }
    var customStartPickerOpen by remember { mutableStateOf(false) }
    var customEndPickerOpen by remember { mutableStateOf(false) }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var isExporting by remember { mutableStateOf(false) }
    var pendingBodyExport by remember { mutableStateOf(false) }
    var bodyExportRange by remember { mutableStateOf(ExportRange.LAST_MONTH) }
    var bodyExportMenuExpanded by remember { mutableStateOf(false) }
    var bodyCustomStartDate by remember { mutableStateOf(LocalDate.now().minusMonths(1)) }
    var bodyCustomEndDate by remember { mutableStateOf(LocalDate.now()) }
    var bodyCustomStartPickerOpen by remember { mutableStateOf(false) }
    var bodyCustomEndPickerOpen by remember { mutableStateOf(false) }
    var bodyExportStatus by remember { mutableStateOf<String?>(null) }
    var isBodyExporting by remember { mutableStateOf(false) }
    var datePickerOpen by remember { mutableStateOf(false) }
    var modelMenuExpanded by remember { mutableStateOf(false) }
    var addFoodDialogOpen by remember { mutableStateOf(false) }
    var editingFood by remember { mutableStateOf<FoodPreset?>(null) }
    var foodActionsPreset by remember { mutableStateOf<FoodPreset?>(null) }
    var presets by remember { mutableStateOf(foodStore.load()) }
    val foodHighlightTransformation = remember(presets) {
        FoodHighlightTransformation(presets)
    }

    val activeToken = description.text.substringAfterLast(" ").let { token ->
        if (token.startsWith("@")) token.lowercase() else ""
    }
    val suggestions = if (activeToken.length > 1) {
        presets.filter { it.token.startsWith(activeToken) }
    } else {
        emptyList()
    }

    fun selectPreset(preset: FoodPreset) {
        val prefix = description.text.substringBeforeLast(" ", missingDelimiterValue = "")
        val replacement = if (prefix.isBlank()) "${preset.token} " else "$prefix ${preset.token} "
        description = TextFieldValue(
            text = replacement,
            selection = TextRange(replacement.length)
        )
    }

    fun processMeal(text: String, date: LocalDate) {
        scope.launch {
            isLoading = true
            status = null
            try {
                val expanded = presets.fold(text) { value, preset ->
                    value.replace(preset.token, preset.expansion(), ignoreCase = true)
                }
                val meals = gemini.parseMeals(expanded, date, selectedModel)
                healthConnect.logNutritionToHealthConnect(meals)
                lastMeals = meals
                status = "${meals.size} meal${if (meals.size == 1) "" else "s"} logged successfully to Health Connect!"
                description = TextFieldValue("")
            } catch (error: Exception) {
                status = error.message ?: "Unable to log meal."
            } finally {
                isLoading = false
            }
        }
    }

    fun refreshRecentMeals() {
        scope.launch {
            isRefreshing = true
            recentStatus = null
            try {
                val now = Instant.now()
                if (
                    recentRange == RecentMealsRange.CUSTOM &&
                    recentCustomStartDate.isAfter(recentCustomEndDate)
                ) {
                    recentStatus = "Start date must be before or equal to end date."
                    return@launch
                }
                val start = when (recentRange) {
                    RecentMealsRange.LAST_DAY -> now.minus(java.time.Duration.ofDays(1))
                    RecentMealsRange.LAST_WEEK -> now.minus(java.time.Duration.ofDays(7))
                    RecentMealsRange.LAST_MONTH -> now.atZone(ZoneId.systemDefault())
                        .minusMonths(1).toInstant()
                    RecentMealsRange.CUSTOM -> recentCustomStartDate
                        .atStartOfDay(ZoneId.systemDefault()).toInstant()
                }
                val end = if (recentRange == RecentMealsRange.CUSTOM) {
                    recentCustomEndDate.plusDays(1)
                        .atStartOfDay(ZoneId.systemDefault()).toInstant().minusMillis(1)
                } else {
                    now
                }
                recentMeals = healthConnect.readNutritionRecords(start, end)
                recentStatus = if (recentMeals.isEmpty()) {
                    "No nutrition logs found for ${recentRange.label.lowercase()}."
                } else {
                    "Synced ${recentMeals.size} log${if (recentMeals.size == 1) "" else "s"} from Health Connect."
                }
            } catch (error: Exception) {
                recentStatus = error.message ?: "Unable to read Health Connect nutrition logs."
            } finally {
                isRefreshing = false
            }
        }
    }

    fun deleteRecentMeal(meal: ParsedMeal) {
        scope.launch {
            val recordId = meal.recordId
            if (recordId.isNullOrBlank()) {
                recentStatus = "Unable to delete this record: missing Health Connect record ID."
                return@launch
            }
            try {
                healthConnect.deleteNutritionRecord(recordId)
                recentMeals = recentMeals.filterNot { it.recordId == recordId }
                recentStatus = "Deleted ${meal.mealName} from Health Connect."
                pendingDeleteMeal = null
            } catch (error: Exception) {
                recentStatus = error.message ?: "Unable to delete nutrition record."
            }
        }
    }

    fun logDailySupplements(date: LocalDate) {
        scope.launch {
            isLoggingSupplement = true
            try {
                healthConnect.logDailySupplementStack(date)
                status = "Daily supplements logged successfully to Health Connect!"
            } catch (error: Exception) {
                status = error.message ?: "Unable to log daily supplements."
            } finally {
                isLoggingSupplement = false
            }
        }
    }

    fun exportNutrition(range: ExportRange) {
        scope.launch {
            isExporting = true
            exportStatus = null
            try {
                val now = Instant.now()
                val start = when (range) {
                    ExportRange.LAST_WEEK -> now.minus(java.time.Duration.ofDays(7))
                    ExportRange.LAST_MONTH -> now.minus(java.time.Duration.ofDays(30))
                    ExportRange.LAST_6_MONTHS -> now.minus(java.time.Duration.ofDays(183))
                    ExportRange.LAST_YEAR -> now.minus(java.time.Duration.ofDays(365))
                    ExportRange.ALL_TIME -> Instant.EPOCH
                    ExportRange.CUSTOM -> customStartDate.atStartOfDay(ZoneId.systemDefault()).toInstant()
                }
                val end = if (range == ExportRange.CUSTOM) {
                    customEndDate.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
                        .minusMillis(1)
                } else {
                    now
                }
                val meals = healthConnect.readNutritionRecords(start, end)
                if (meals.isEmpty()) {
                    exportStatus = "No nutrition data found for this range."
                } else {
                    val activity = context as MainActivity
                    activity.exportCsv(meals.toNutritionCsv())
                    exportStatus = "Exported ${meals.size} nutrition record${if (meals.size == 1) "" else "s"}."
                }
            } catch (error: Exception) {
                exportStatus = error.message ?: "Unable to export nutrition data."
            } finally {
                isExporting = false
            }
        }
    }

    fun exportBodyComposition(range: ExportRange) {
        scope.launch {
            isBodyExporting = true
            bodyExportStatus = null
            try {
                val now = Instant.now()
                val start = when (range) {
                    ExportRange.LAST_WEEK -> now.minus(java.time.Duration.ofDays(7))
                    ExportRange.LAST_MONTH -> now.minus(java.time.Duration.ofDays(30))
                    ExportRange.LAST_6_MONTHS -> now.minus(java.time.Duration.ofDays(183))
                    ExportRange.LAST_YEAR -> now.minus(java.time.Duration.ofDays(365))
                    ExportRange.ALL_TIME -> Instant.EPOCH
                    ExportRange.CUSTOM -> bodyCustomStartDate.atStartOfDay(ZoneId.systemDefault()).toInstant()
                }
                val end = if (range == ExportRange.CUSTOM) {
                    bodyCustomEndDate.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
                        .minusMillis(1)
                } else {
                    now
                }
                val records = healthConnect.readBodyCompositionRecords(start, end)
                if (records.isEmpty()) {
                    bodyExportStatus = "No weight or body fat records found for this range."
                } else {
                    val activity = context as MainActivity
                    activity.exportBodyCsv(records.toBodyCompositionCsv())
                    bodyExportStatus = "Exported ${records.size} body composition record${if (records.size == 1) "" else "s"}."
                }
            } catch (error: Exception) {
                bodyExportStatus = error.message ?: "Unable to export body composition data."
            } finally {
                isBodyExporting = false
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) {
        if (pendingDeleteMeal != null) {
            pendingDeleteMeal?.let { deleteRecentMeal(it) }
            pendingDeleteMeal = null
        } else if (pendingSupplementDate != null) {
            pendingSupplementDate?.let { logDailySupplements(it) }
            pendingSupplementDate = null
        } else if (pendingRequest != null) {
            pendingRequest?.let { processMeal(it.first, it.second) }
            pendingRequest = null
        } else if (pendingRefresh) {
            refreshRecentMeals()
            pendingRefresh = false
        } else if (pendingExport) {
            exportNutrition(exportRange)
            pendingExport = false
        } else if (pendingBodyExport) {
            exportBodyComposition(bodyExportRange)
            pendingBodyExport = false
        }
    }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Color(0xFF176B5B),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFC7F1E5),
            onPrimaryContainer = Color(0xFF06483C),
            secondary = Color(0xFFE58B45),
            background = Color(0xFFF7FBF9),
            surface = Color.White,
            surfaceVariant = Color(0xFFEAF3F0),
            outline = Color(0xFFB7CCC6)
        )
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        Column {
                            Text(
                                "Large Language Meals",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                "Turn everyday meals into healthy habits",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Column {
                            Text("When did you eat?", style = MaterialTheme.typography.labelLarge)
                            Text(
                                mealDate.format(DateTimeFormatter.ofPattern("EEEE, MMM d")),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        OutlinedButton(
                            onClick = { datePickerOpen = true },
                            enabled = !isLoading,
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("Change date") }
                    }
                }
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        visualTransformation = foodHighlightTransformation,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("What did you eat?") },
                        supportingText = { Text("Tip: type @ to add one of your saved foods") },
                        minLines = 4,
                        enabled = !isLoading,
                        shape = RoundedCornerShape(16.dp)
                    )
                    if (suggestions.isNotEmpty()) {
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(top = 78.dp),
                            shape = RoundedCornerShape(16.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
                        ) {
                            Column {
                                Text(
                                    "Saved food suggestions",
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                suggestions.forEach { preset ->
                                    Column(
                                        modifier = Modifier.fillMaxWidth().clickable { selectPreset(preset) }
                                            .padding(horizontal = 16.dp, vertical = 10.dp)
                                    ) {
                                        Text(preset.name, style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            "${preset.calories.formatNumber()} kcal  ·  P ${preset.proteinGrams.formatNumber()}g  ·  " +
                                                "F ${preset.fatGrams.formatNumber()}g  ·  C ${preset.carbGrams.formatNumber()}g",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                SavedFoodsTable(
                    presets = presets,
                    onAdd = {
                        editingFood = null
                        addFoodDialogOpen = true
                    },
                    onLongPress = { foodActionsPreset = it }
                )
                status?.let {
                    Surface(
                        color = if (it.contains("successfully")) Color(0xFFE4F6EC)
                        else MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            it,
                            modifier = Modifier.padding(12.dp),
                            color = if (it.contains("successfully")) Color(0xFF176B5B)
                            else MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
                if (isLoading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.height(24.dp).width(24.dp), strokeWidth = 3.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Analyzing your meal…", color = MaterialTheme.colorScheme.primary)
                    }
                }
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { modelMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isLoading,
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("AI model  ·  ${selectedModel.label}") }
                    DropdownMenu(
                        expanded = modelMenuExpanded,
                        onDismissRequest = { modelMenuExpanded = false }
                    ) {
                        GeminiModel.entries.forEach { model ->
                            DropdownMenuItem(
                                text = { Text(model.label) },
                                onClick = {
                                    selectedModel = model
                                    modelMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        scope.launch {
                            if (healthConnect.hasNutritionPermission()) {
                                processMeal(description.text, mealDate)
                            } else {
                                pendingRequest = description.text to mealDate
                                permissionLauncher.launch(healthConnect.requiredPermissions)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    enabled = description.text.isNotBlank() && !isLoading,
                    shape = RoundedCornerShape(16.dp)
                ) { Text("Log meal", style = MaterialTheme.typography.titleMedium) }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            if (healthConnect.hasNutritionPermission()) {
                                logDailySupplements(mealDate)
                            } else {
                                pendingSupplementDate = mealDate
                                permissionLauncher.launch(healthConnect.requiredPermissions)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    enabled = !isLoading && !isLoggingSupplement,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        if (isLoggingSupplement) "Logging supplements…" else "Log Daily Supplements",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF8EE))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    "Recently logged",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    "Health Connect · ${recentRange.label.lowercase()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        if (healthConnect.hasNutritionReadPermission()) {
                                            refreshRecentMeals()
                                        } else {
                                            pendingRefresh = true
                                            permissionLauncher.launch(healthConnect.requiredPermissions)
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                enabled = !isRefreshing,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(if (isRefreshing) "Syncing…" else "Refresh")
                            }
                            OutlinedButton(
                                onClick = { recentMealsMinimized = !recentMealsMinimized },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(if (recentMealsMinimized) "Expand" else "Minimize")
                            }
                        }
                        if (!recentMealsMinimized) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { recentRangeMenuExpanded = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(recentRange.label)
                                }
                                DropdownMenu(
                                    expanded = recentRangeMenuExpanded,
                                    onDismissRequest = { recentRangeMenuExpanded = false }
                                ) {
                                    RecentMealsRange.entries.forEach { range ->
                                        DropdownMenuItem(
                                            text = { Text(range.label) },
                                            onClick = {
                                                recentRange = range
                                                recentRangeMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                            if (recentRange == RecentMealsRange.CUSTOM) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { recentCustomStartPickerOpen = true },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(recentCustomStartDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy")))
                                    }
                                    OutlinedButton(
                                        onClick = { recentCustomEndPickerOpen = true },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(recentCustomEndDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy")))
                                    }
                                }
                            }
                            recentStatus?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            recentMeals.forEach { meal ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            MaterialTheme.colorScheme.surface,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .padding(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                    ) {
                                        Text(
                                            meal.mealName,
                                            style = MaterialTheme.typography.titleSmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = {
                                            scope.launch {
                                                if (healthConnect.hasNutritionPermission()) {
                                                    pendingDeleteMeal = meal
                                                    deleteRecentMeal(meal)
                                                } else {
                                                    pendingDeleteMeal = meal
                                                    permissionLauncher.launch(healthConnect.requiredPermissions)
                                                }
                                            }
                                        }) {
                                            Text("Delete", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                    Text(
                                        meal.mealDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy")),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "${meal.totalCaloriesKcal.formatNumber()} kcal  ·  P ${meal.proteinGrams.formatNumber()}g  ·  " +
                                            "F ${meal.totalFatGrams.formatNumber()}g  ·  C ${meal.totalCarbohydrateGrams.formatNumber()}g",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Export nutrition", style = MaterialTheme.typography.titleMedium)
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { exportMenuExpanded = true },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isExporting,
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(exportRange.label)
                            }
                            DropdownMenu(
                                expanded = exportMenuExpanded,
                                onDismissRequest = { exportMenuExpanded = false }
                            ) {
                                ExportRange.entries.forEach { range ->
                                    DropdownMenuItem(
                                        text = { Text(range.label) },
                                        onClick = {
                                            exportRange = range
                                            exportMenuExpanded = false
                                            if (range == ExportRange.CUSTOM) exportDialogOpen = true
                                        }
                                    )
                                }
                            }
                        }
                        if (exportRange == ExportRange.CUSTOM) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { customStartPickerOpen = true },
                                    modifier = Modifier.weight(1f),
                                    enabled = !isExporting
                                ) {
                                    Text(customStartDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy")))
                                }
                                OutlinedButton(
                                    onClick = { customEndPickerOpen = true },
                                    modifier = Modifier.weight(1f),
                                    enabled = !isExporting
                                ) {
                                    Text(customEndDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy")))
                                }
                            }
                        }
                        Button(
                            onClick = {
                                if (customStartDate.isAfter(customEndDate)) {
                                    exportStatus = "Start date must be before or equal to end date."
                                } else {
                                    scope.launch {
                                        if (healthConnect.hasNutritionReadPermission()) {
                                            exportNutrition(exportRange)
                                        } else {
                                            pendingExport = true
                                            permissionLauncher.launch(healthConnect.requiredPermissions)
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !isExporting,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(if (isExporting) "Preparing CSV…" else "Download CSV")
                        }
                        exportStatus?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Export body composition", style = MaterialTheme.typography.titleMedium)
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { bodyExportMenuExpanded = true },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isBodyExporting,
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(bodyExportRange.label)
                            }
                            DropdownMenu(
                                expanded = bodyExportMenuExpanded,
                                onDismissRequest = { bodyExportMenuExpanded = false }
                            ) {
                                ExportRange.entries.forEach { range ->
                                    DropdownMenuItem(
                                        text = { Text(range.label) },
                                        onClick = {
                                            bodyExportRange = range
                                            bodyExportMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        if (bodyExportRange == ExportRange.CUSTOM) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { bodyCustomStartPickerOpen = true },
                                    modifier = Modifier.weight(1f),
                                    enabled = !isBodyExporting
                                ) {
                                    Text(bodyCustomStartDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy")))
                                }
                                OutlinedButton(
                                    onClick = { bodyCustomEndPickerOpen = true },
                                    modifier = Modifier.weight(1f),
                                    enabled = !isBodyExporting
                                ) {
                                    Text(bodyCustomEndDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy")))
                                }
                            }
                        }
                        Button(
                            onClick = {
                                if (bodyCustomStartDate.isAfter(bodyCustomEndDate)) {
                                    bodyExportStatus = "Start date must be before or equal to end date."
                                } else {
                                    scope.launch {
                                        if (healthConnect.hasBodyCompositionReadPermission()) {
                                            exportBodyComposition(bodyExportRange)
                                        } else {
                                            pendingBodyExport = true
                                            permissionLauncher.launch(healthConnect.bodyCompositionPermissions)
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !isBodyExporting,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(if (isBodyExporting) "Preparing CSV…" else "Download CSV")
                        }
                        bodyExportStatus?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (datePickerOpen) {
        val pickerState = androidx.compose.material3.rememberDatePickerState(
            initialSelectedDateMillis = mealDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { datePickerOpen = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        mealDate = Instant.ofEpochMilli(it).atZone(ZoneId.of("UTC")).toLocalDate()
                    }
                    datePickerOpen = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { datePickerOpen = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }

    if (recentCustomStartPickerOpen) {
        val pickerState = androidx.compose.material3.rememberDatePickerState(
            initialSelectedDateMillis = recentCustomStartDate.atStartOfDay(ZoneId.of("UTC"))
                .toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { recentCustomStartPickerOpen = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        recentCustomStartDate =
                            Instant.ofEpochMilli(it).atZone(ZoneId.of("UTC")).toLocalDate()
                    }
                    recentCustomStartPickerOpen = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { recentCustomStartPickerOpen = false }) { Text("Cancel") }
            }
        ) { DatePicker(state = pickerState) }
    }

    if (recentCustomEndPickerOpen) {
        val pickerState = androidx.compose.material3.rememberDatePickerState(
            initialSelectedDateMillis = recentCustomEndDate.atStartOfDay(ZoneId.of("UTC"))
                .toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { recentCustomEndPickerOpen = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        recentCustomEndDate =
                            Instant.ofEpochMilli(it).atZone(ZoneId.of("UTC")).toLocalDate()
                    }
                    recentCustomEndPickerOpen = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { recentCustomEndPickerOpen = false }) { Text("Cancel") }
            }
        ) { DatePicker(state = pickerState) }
    }

    if (customStartPickerOpen) {
        val pickerState = androidx.compose.material3.rememberDatePickerState(
            initialSelectedDateMillis = customStartDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { customStartPickerOpen = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        customStartDate = Instant.ofEpochMilli(it).atZone(ZoneId.of("UTC")).toLocalDate()
                    }
                    customStartPickerOpen = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { customStartPickerOpen = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }

    if (customEndPickerOpen) {
        val pickerState = androidx.compose.material3.rememberDatePickerState(
            initialSelectedDateMillis = customEndDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { customEndPickerOpen = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        customEndDate = Instant.ofEpochMilli(it).atZone(ZoneId.of("UTC")).toLocalDate()
                    }
                    customEndPickerOpen = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { customEndPickerOpen = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }

    if (bodyCustomStartPickerOpen) {
        val pickerState = androidx.compose.material3.rememberDatePickerState(
            initialSelectedDateMillis = bodyCustomStartDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { bodyCustomStartPickerOpen = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        bodyCustomStartDate = Instant.ofEpochMilli(it).atZone(ZoneId.of("UTC")).toLocalDate()
                    }
                    bodyCustomStartPickerOpen = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { bodyCustomStartPickerOpen = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }

    if (bodyCustomEndPickerOpen) {
        val pickerState = androidx.compose.material3.rememberDatePickerState(
            initialSelectedDateMillis = bodyCustomEndDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { bodyCustomEndPickerOpen = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        bodyCustomEndDate = Instant.ofEpochMilli(it).atZone(ZoneId.of("UTC")).toLocalDate()
                    }
                    bodyCustomEndPickerOpen = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { bodyCustomEndPickerOpen = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }

    if (addFoodDialogOpen) {
        androidx.compose.runtime.key(editingFood?.token ?: "new-food") {
            AddFoodDialog(
                presets = presets,
                editingFood = editingFood,
                onDismiss = {
                    addFoodDialogOpen = false
                    editingFood = null
                },
                onSave = {
                    presets = it
                    foodStore.save(it)
                }
            )
        }
    }

    foodActionsPreset?.let { preset ->
        AlertDialog(
            onDismissRequest = { foodActionsPreset = null },
            title = { Text(preset.name) },
            text = { Text("What would you like to do with this saved food?") },
            confirmButton = {
                TextButton(onClick = {
                    foodActionsPreset = null
                    editingFood = preset
                    addFoodDialogOpen = true
                }) { Text("Edit") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        presets = presets.filterNot { it.token == preset.token }
                        foodStore.save(presets)
                        foodActionsPreset = null
                    }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { foodActionsPreset = null }) { Text("Cancel") }
                }
            }
        )
    }
}

@Composable
private fun SavedFoodsTable(
    presets: List<FoodPreset>,
    onAdd: () -> Unit,
    onLongPress: (FoodPreset) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 4.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Column {
                    Text("Your saved foods", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Quick nutrition shortcuts for meals you know",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onAdd) {
                    Text(
                        "+",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text("Food", modifier = Modifier.weight(3f), style = MaterialTheme.typography.labelMedium)
                Text("kcal", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                Text("Fat", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                Text("Carbs", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                Text("Protein", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(144.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(presets) { preset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(preset.token) {
                                detectTapGestures(onLongPress = { onLongPress(preset) })
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .height(18.dp)
                                .width(18.dp)
                                .background(Color(preset.color), RoundedCornerShape(6.dp))
                        )
                        Text(preset.name, modifier = Modifier.weight(3f), style = MaterialTheme.typography.bodySmall)
                        Text(preset.calories.formatNumber(), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text(preset.fatGrams.formatNumber(), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text(preset.carbGrams.formatNumber(), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text(preset.proteinGrams.formatNumber(), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddFoodDialog(
    presets: List<FoodPreset>,
    editingFood: FoodPreset?,
    onDismiss: () -> Unit,
    onSave: (List<FoodPreset>) -> Unit
) {
    var name by remember { mutableStateOf(editingFood?.name.orEmpty()) }
    var calories by remember { mutableStateOf(editingFood?.calories?.formatNumber().orEmpty()) }
    var protein by remember { mutableStateOf(editingFood?.proteinGrams?.formatNumber().orEmpty()) }
    var fat by remember { mutableStateOf(editingFood?.fatGrams?.formatNumber().orEmpty()) }
    var carbs by remember { mutableStateOf(editingFood?.carbGrams?.formatNumber().orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editingFood == null) "Add saved food" else "Edit saved food") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(calories, { calories = it }, label = { Text("Calories") }, singleLine = true)
                OutlinedTextField(protein, { protein = it }, label = { Text("Protein grams") }, singleLine = true)
                OutlinedTextField(fat, { fat = it }, label = { Text("Fat grams") }, singleLine = true)
                OutlinedTextField(carbs, { carbs = it }, label = { Text("Carbs grams") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val item = FoodPreset(
                    name = name.trim(),
                    calories = calories.toDoubleOrNull() ?: 0.0,
                    proteinGrams = protein.toDoubleOrNull() ?: 0.0,
                    fatGrams = fat.toDoubleOrNull() ?: 0.0,
                    carbGrams = carbs.toDoubleOrNull() ?: 0.0,
                    color = editingFood?.color ?: FOOD_COLORS[presets.size % FOOD_COLORS.size]
                )
                if (item.name.isNotBlank()) {
                    val updated = if (editingFood == null) {
                        presets + item
                    } else {
                        presets.map { if (it.token == editingFood.token) item else it }
                    }
                    onSave(updated.distinctBy { it.token })
                }
                onDismiss()
            }) { Text(if (editingFood == null) "Save food" else "Save changes") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

private fun List<BodyCompositionRecord>.toBodyCompositionCsv(): String {
    fun csvValue(value: Any?): String {
        val text = value?.toString().orEmpty()
        return "\"" + text.replace("\"", "\"\"") + "\""
    }
    val headers = listOf("timestamp", "weightKg", "bodyFatPercent")
        .joinToString(",") { csvValue(it) }
    val rows = map { record ->
        listOf(record.timestamp.toString(), record.weightKg, record.bodyFatPercent)
            .joinToString(",") { csvValue(it) }
    }
    return (listOf(headers) + rows).joinToString("\n")
}

private fun List<ParsedMeal>.toNutritionCsv(): String {
    val headers = listOf(
        "mealDate", "mealName", "mealType", "reasoning", "totalCaloriesKcal",
        "energyFromFatKcal", "proteinGrams", "totalCarbohydrateGrams",
        "dietaryFiberGrams", "sugarGrams", "totalFatGrams",
        "saturatedFatGrams", "unsaturatedFatGrams", "monounsaturatedFatGrams",
        "polyunsaturatedFatGrams", "transFatGrams", "cholesterolMg", "sodiumMg",
        "potassiumMg", "calciumMg", "ironMg", "magnesiumMg", "phosphorusMg",
        "zincMg", "copperMg", "manganeseMg", "chlorideMg", "seleniumMcg",
        "iodineMcg", "chromiumMcg", "molybdenumMcg", "vitaminAMcg",
        "vitaminCMg", "vitaminDMcg", "vitaminEMg", "vitaminKMcg",
        "thiaminMg", "riboflavinMg", "niacinMg", "pantothenicAcidMg",
        "vitaminB6Mg", "biotinMcg", "folateMcg", "folicAcidMcg",
        "vitaminB12Mcg", "caffeineMg"
    )
    fun csvValue(value: Any?): String {
        val text = value?.toString().orEmpty()
        return "\"" + text.replace("\"", "\"\"") + "\""
    }
    val rows = map { meal ->
        listOf(
            meal.mealDate, meal.mealName, meal.mealType, meal.reasoning,
            meal.totalCaloriesKcal, meal.energyFromFatKcal, meal.proteinGrams,
            meal.totalCarbohydrateGrams, meal.dietaryFiberGrams, meal.sugarGrams,
            meal.totalFatGrams, meal.saturatedFatGrams, meal.unsaturatedFatGrams,
            meal.monounsaturatedFatGrams, meal.polyunsaturatedFatGrams,
            meal.transFatGrams, meal.cholesterolMg, meal.sodiumMg, meal.potassiumMg,
            meal.calciumMg, meal.ironMg, meal.magnesiumMg, meal.phosphorusMg,
            meal.zincMg, meal.copperMg, meal.manganeseMg, meal.chlorideMg,
            meal.seleniumMcg, meal.iodineMcg, meal.chromiumMcg, meal.molybdenumMcg,
            meal.vitaminAMcg, meal.vitaminCMg, meal.vitaminDMcg, meal.vitaminEMg,
            meal.vitaminKMcg, meal.thiaminMg, meal.riboflavinMg, meal.niacinMg,
            meal.pantothenicAcidMg, meal.vitaminB6Mg, meal.biotinMcg, meal.folateMcg,
            meal.folicAcidMcg, meal.vitaminB12Mcg, meal.caffeineMg
        ).joinToString(",") { csvValue(it) }
    }
    return (listOf(headers.joinToString(",") { csvValue(it) }) + rows).joinToString("\n")
}

private class FoodHighlightTransformation(
    private val presets: List<FoodPreset>
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val highlighted = AnnotatedString.Builder(text.text)
        presets.forEach { preset ->
            var start = text.text.indexOf(preset.token, ignoreCase = true)
            while (start >= 0) {
                highlighted.addStyle(
                    SpanStyle(background = Color(preset.color).copy(alpha = 0.35f)),
                    start,
                    start + preset.token.length
                )
                start = text.text.indexOf(
                    preset.token,
                    startIndex = start + preset.token.length,
                    ignoreCase = true
                )
            }
        }
        return TransformedText(
            text = highlighted.toAnnotatedString(),
            offsetMapping = object : androidx.compose.ui.text.input.OffsetMapping {
                override fun originalToTransformed(offset: Int): Int = offset
                override fun transformedToOriginal(offset: Int): Int = offset
            }
        )
    }
}
