package com.example.quickcalorielogger

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class ParsedMeal(
    val recordId: String? = null,
    val reasoning: String = "",
    val mealName: String,
    val mealType: String,
    val totalCaloriesKcal: Double,
    val energyFromFatKcal: Double = 0.0,
    val proteinGrams: Double,
    val totalCarbohydrateGrams: Double,
    val dietaryFiberGrams: Double = 0.0,
    val sugarGrams: Double = 0.0,
    val totalFatGrams: Double,
    val saturatedFatGrams: Double = 0.0,
    val unsaturatedFatGrams: Double = 0.0,
    val monounsaturatedFatGrams: Double = 0.0,
    val polyunsaturatedFatGrams: Double = 0.0,
    val transFatGrams: Double = 0.0,
    val cholesterolMg: Double = 0.0,
    val sodiumMg: Double = 0.0,
    val potassiumMg: Double = 0.0,
    val calciumMg: Double = 0.0,
    val ironMg: Double = 0.0,
    val magnesiumMg: Double = 0.0,
    val phosphorusMg: Double = 0.0,
    val zincMg: Double = 0.0,
    val copperMg: Double = 0.0,
    val manganeseMg: Double = 0.0,
    val chlorideMg: Double = 0.0,
    val seleniumMcg: Double = 0.0,
    val iodineMcg: Double = 0.0,
    val chromiumMcg: Double = 0.0,
    val molybdenumMcg: Double = 0.0,
    val vitaminAMcg: Double = 0.0,
    val vitaminCMg: Double = 0.0,
    val vitaminDMcg: Double = 0.0,
    val vitaminEMg: Double = 0.0,
    val vitaminKMcg: Double = 0.0,
    val thiaminMg: Double = 0.0,
    val riboflavinMg: Double = 0.0,
    val niacinMg: Double = 0.0,
    val pantothenicAcidMg: Double = 0.0,
    val vitaminB6Mg: Double = 0.0,
    val biotinMcg: Double = 0.0,
    val folateMcg: Double = 0.0,
    val folicAcidMcg: Double = 0.0,
    val vitaminB12Mcg: Double = 0.0,
    val caffeineMg: Double = 0.0,
    val mealDate: LocalDate
)

data class BodyCompositionRecord(
    val timestamp: Instant,
    val weightKg: Double? = null,
    val bodyFatPercent: Double? = null
)

class HealthConnectManager(context: Context) {
    private val client = HealthConnectClient.getOrCreate(context)

    val requiredPermissions = setOf(
        HealthPermission.getReadPermission(NutritionRecord::class),
        HealthPermission.getWritePermission(NutritionRecord::class)
    )
    private val readPermissions = setOf(
        HealthPermission.getReadPermission(NutritionRecord::class)
    )
    val bodyCompositionPermissions = setOf(
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(BodyFatRecord::class)
    )

    suspend fun hasNutritionPermission(): Boolean =
        client.permissionController.getGrantedPermissions().containsAll(requiredPermissions)

    suspend fun hasNutritionReadPermission(): Boolean =
        client.permissionController.getGrantedPermissions().containsAll(readPermissions)

    suspend fun hasBodyCompositionReadPermission(): Boolean =
        client.permissionController.getGrantedPermissions().containsAll(bodyCompositionPermissions)

    suspend fun logNutritionToHealthConnect(meals: List<ParsedMeal>) {
        val records = meals.map { meal ->
            NutritionRecord(
                metadata = Metadata.manualEntry(),
                startTime = meal.mealDate.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant(),
                endTime = meal.mealDate.atTime(12, 0, 1).atZone(ZoneId.systemDefault()).toInstant(),
                startZoneOffset = null,
                endZoneOffset = null,
                name = meal.mealName,
                mealType = meal.mealType.toHealthConnectMealType(),
                energy = Energy.kilocalories(meal.totalCaloriesKcal),
                energyFromFat = Energy.kilocalories(meal.energyFromFatKcal),
                protein = Mass.grams(meal.proteinGrams),
                totalCarbohydrate = Mass.grams(meal.totalCarbohydrateGrams),
                dietaryFiber = Mass.grams(meal.dietaryFiberGrams),
                sugar = Mass.grams(meal.sugarGrams),
                totalFat = Mass.grams(meal.totalFatGrams),
                saturatedFat = Mass.grams(meal.saturatedFatGrams),
                unsaturatedFat = Mass.grams(meal.unsaturatedFatGrams),
                monounsaturatedFat = Mass.grams(meal.monounsaturatedFatGrams),
                polyunsaturatedFat = Mass.grams(meal.polyunsaturatedFatGrams),
                transFat = Mass.grams(meal.transFatGrams),
                cholesterol = Mass.milligrams(meal.cholesterolMg),
                sodium = Mass.milligrams(meal.sodiumMg),
                potassium = Mass.milligrams(meal.potassiumMg),
                calcium = Mass.milligrams(meal.calciumMg),
                iron = Mass.milligrams(meal.ironMg),
                magnesium = Mass.milligrams(meal.magnesiumMg),
                phosphorus = Mass.milligrams(meal.phosphorusMg),
                zinc = Mass.milligrams(meal.zincMg),
                copper = Mass.milligrams(meal.copperMg),
                manganese = Mass.milligrams(meal.manganeseMg),
                chloride = Mass.milligrams(meal.chlorideMg),
                selenium = Mass.micrograms(meal.seleniumMcg),
                iodine = Mass.micrograms(meal.iodineMcg),
                chromium = Mass.micrograms(meal.chromiumMcg),
                molybdenum = Mass.micrograms(meal.molybdenumMcg),
                vitaminA = Mass.micrograms(meal.vitaminAMcg),
                vitaminC = Mass.milligrams(meal.vitaminCMg),
                vitaminD = Mass.micrograms(meal.vitaminDMcg),
                vitaminE = Mass.milligrams(meal.vitaminEMg),
                vitaminK = Mass.micrograms(meal.vitaminKMcg),
                thiamin = Mass.milligrams(meal.thiaminMg),
                riboflavin = Mass.milligrams(meal.riboflavinMg),
                niacin = Mass.milligrams(meal.niacinMg),
                pantothenicAcid = Mass.milligrams(meal.pantothenicAcidMg),
                vitaminB6 = Mass.milligrams(meal.vitaminB6Mg),
                biotin = Mass.micrograms(meal.biotinMcg),
                folate = Mass.micrograms(meal.folateMcg),
                folicAcid = Mass.micrograms(meal.folicAcidMcg),
                vitaminB12 = Mass.micrograms(meal.vitaminB12Mcg),
                caffeine = Mass.milligrams(meal.caffeineMg)
            )
        }
        client.insertRecords(records)
    }

    suspend fun logDailySupplementStack(date: LocalDate) {
        val start = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()
        val record = NutritionRecord(
            metadata = Metadata.manualEntry(),
            startTime = start,
            endTime = start.plusSeconds(1),
            startZoneOffset = null,
            endZoneOffset = null,
            name = "Daily Supplement Stack (plus: 5g Creatine, 990mg EPA, 660mg DHA)",
            mealType = MealType.MEAL_TYPE_SNACK,
            energy = Energy.kilocalories(27.0),
            energyFromFat = Energy.kilocalories(27.0),
            totalFat = Mass.grams(3.0),
            unsaturatedFat = Mass.grams(3.0),
            polyunsaturatedFat = Mass.grams(1.65),
            magnesium = Mass.milligrams(400.0),
            vitaminB6 = Mass.milligrams(3.92),
            vitaminC = Mass.milligrams(1000.0),
            vitaminD = Mass.micrograms(100.0),
            vitaminK = Mass.micrograms(100.0)
        )
        client.insertRecords(listOf(record))
    }

    suspend fun deleteNutritionRecord(recordId: String) {
        client.deleteRecords(
            recordType = NutritionRecord::class,
            recordIdsList = listOf(recordId),
            clientRecordIdsList = emptyList()
        )
    }

    suspend fun readRecentNutritionRecords(hours: Long = 24): List<ParsedMeal> {
        val end = Instant.now()
        val start = end.minus(java.time.Duration.ofHours(hours))
        return readNutritionRecords(start, end)
    }

    suspend fun readNutritionRecords(start: Instant, end: Instant): List<ParsedMeal> {
        val records = mutableListOf<NutritionRecord>()
        var pageToken: String? = null
        do {
            val request = ReadRecordsRequest(
                recordType = NutritionRecord::class,
                timeRangeFilter = TimeRangeFilter.between(start, end),
                pageSize = 5000,
                pageToken = pageToken
            )
            val response = client.readRecords(request)
            records += response.records
            pageToken = response.pageToken
        } while (!pageToken.isNullOrBlank())
        return records
            .sortedByDescending { it.startTime }
            .map { record ->
                ParsedMeal(
                    recordId = record.metadata.id,
                    mealName = record.name?.takeIf { it.isNotBlank() } ?: "Nutrition log",
                    mealType = "MEAL_TYPE_SNACK",
                    totalCaloriesKcal = record.energy?.readUnitDouble("getKilocalories") ?: 0.0,
                    energyFromFatKcal = record.energyFromFat?.readUnitDouble("getKilocalories") ?: 0.0,
                    proteinGrams = record.protein?.readUnitDouble("getGrams") ?: 0.0,
                    totalCarbohydrateGrams = record.totalCarbohydrate?.readUnitDouble("getGrams") ?: 0.0,
                    dietaryFiberGrams = record.dietaryFiber?.readUnitDouble("getGrams") ?: 0.0,
                    sugarGrams = record.sugar?.readUnitDouble("getGrams") ?: 0.0,
                    totalFatGrams = record.totalFat?.readUnitDouble("getGrams") ?: 0.0,
                    saturatedFatGrams = record.saturatedFat?.readUnitDouble("getGrams") ?: 0.0,
                    unsaturatedFatGrams = record.unsaturatedFat?.readUnitDouble("getGrams") ?: 0.0,
                    monounsaturatedFatGrams = record.monounsaturatedFat?.readUnitDouble("getGrams") ?: 0.0,
                    polyunsaturatedFatGrams = record.polyunsaturatedFat?.readUnitDouble("getGrams") ?: 0.0,
                    transFatGrams = record.transFat?.readUnitDouble("getGrams") ?: 0.0,
                    cholesterolMg = record.cholesterol?.readUnitDouble("getMilligrams") ?: 0.0,
                    sodiumMg = record.sodium?.readUnitDouble("getMilligrams") ?: 0.0,
                    potassiumMg = record.potassium?.readUnitDouble("getMilligrams") ?: 0.0,
                    calciumMg = record.calcium?.readUnitDouble("getMilligrams") ?: 0.0,
                    ironMg = record.iron?.readUnitDouble("getMilligrams") ?: 0.0,
                    magnesiumMg = record.magnesium?.readUnitDouble("getMilligrams") ?: 0.0,
                    phosphorusMg = record.phosphorus?.readUnitDouble("getMilligrams") ?: 0.0,
                    zincMg = record.zinc?.readUnitDouble("getMilligrams") ?: 0.0,
                    copperMg = record.copper?.readUnitDouble("getMilligrams") ?: 0.0,
                    manganeseMg = record.manganese?.readUnitDouble("getMilligrams") ?: 0.0,
                    chlorideMg = record.chloride?.readUnitDouble("getMilligrams") ?: 0.0,
                    seleniumMcg = record.selenium?.readUnitDouble("getMicrograms") ?: 0.0,
                    iodineMcg = record.iodine?.readUnitDouble("getMicrograms") ?: 0.0,
                    chromiumMcg = record.chromium?.readUnitDouble("getMicrograms") ?: 0.0,
                    molybdenumMcg = record.molybdenum?.readUnitDouble("getMicrograms") ?: 0.0,
                    vitaminAMcg = record.vitaminA?.readUnitDouble("getMicrograms") ?: 0.0,
                    vitaminCMg = record.vitaminC?.readUnitDouble("getMilligrams") ?: 0.0,
                    vitaminDMcg = record.vitaminD?.readUnitDouble("getMicrograms") ?: 0.0,
                    vitaminEMg = record.vitaminE?.readUnitDouble("getMilligrams") ?: 0.0,
                    vitaminKMcg = record.vitaminK?.readUnitDouble("getMicrograms") ?: 0.0,
                    thiaminMg = record.thiamin?.readUnitDouble("getMilligrams") ?: 0.0,
                    riboflavinMg = record.riboflavin?.readUnitDouble("getMilligrams") ?: 0.0,
                    niacinMg = record.niacin?.readUnitDouble("getMilligrams") ?: 0.0,
                    pantothenicAcidMg = record.pantothenicAcid?.readUnitDouble("getMilligrams") ?: 0.0,
                    vitaminB6Mg = record.vitaminB6?.readUnitDouble("getMilligrams") ?: 0.0,
                    biotinMcg = record.biotin?.readUnitDouble("getMicrograms") ?: 0.0,
                    folateMcg = record.folate?.readUnitDouble("getMicrograms") ?: 0.0,
                    folicAcidMcg = record.folicAcid?.readUnitDouble("getMicrograms") ?: 0.0,
                    vitaminB12Mcg = record.vitaminB12?.readUnitDouble("getMicrograms") ?: 0.0,
                    caffeineMg = record.caffeine?.readUnitDouble("getMilligrams") ?: 0.0,
                    mealDate = record.startTime.atZone(ZoneId.systemDefault()).toLocalDate()
                )
            }
    }

    suspend fun readBodyCompositionRecords(start: Instant, end: Instant): List<BodyCompositionRecord> {
        val entries = mutableListOf<BodyCompositionRecord>()
        var pageToken: String? = null
        do {
            val request = ReadRecordsRequest(
                recordType = WeightRecord::class,
                timeRangeFilter = TimeRangeFilter.between(start, end),
                pageSize = 5000,
                pageToken = pageToken
            )
            val response = client.readRecords(request)
            entries += response.records.map { record ->
                BodyCompositionRecord(
                    timestamp = record.time,
                    weightKg = record.weight.readUnitDouble("getKilograms")
                )
            }
            pageToken = response.pageToken
        } while (!pageToken.isNullOrBlank())

        pageToken = null
        do {
            val request = ReadRecordsRequest(
                recordType = BodyFatRecord::class,
                timeRangeFilter = TimeRangeFilter.between(start, end),
                pageSize = 5000,
                pageToken = pageToken
            )
            val response = client.readRecords(request)
            entries += response.records.map { record ->
                BodyCompositionRecord(
                    timestamp = record.time,
                    bodyFatPercent = record.percentage.readPercentage()
                )
            }
            pageToken = response.pageToken
        } while (!pageToken.isNullOrBlank())

        return entries.sortedByDescending { it.timestamp }
    }

    private fun String.toHealthConnectMealType(): Int = when (this) {
        "MEAL_TYPE_BREAKFAST" -> MealType.MEAL_TYPE_BREAKFAST
        "MEAL_TYPE_LUNCH" -> MealType.MEAL_TYPE_LUNCH
        "MEAL_TYPE_DINNER" -> MealType.MEAL_TYPE_DINNER
        "MEAL_TYPE_SNACK" -> MealType.MEAL_TYPE_SNACK
        else -> MealType.MEAL_TYPE_UNKNOWN
    }
}

private fun Any.readUnitDouble(methodName: String): Double =
    javaClass.getMethod(methodName).invoke(this) as Double

private fun Any.readPercentage(): Double =
    javaClass.getMethod("getValue").invoke(this) as Double
