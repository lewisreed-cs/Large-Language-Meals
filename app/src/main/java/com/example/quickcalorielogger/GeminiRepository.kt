package com.example.quickcalorielogger

import com.example.quickcalorielogger.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class GeminiRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .retryOnConnectionFailure(false)
        .connectionPool(okhttp3.ConnectionPool(0, 1, TimeUnit.SECONDS))
        .connectTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()
) {
    suspend fun parseMeals(
        description: String,
        mealDate: LocalDate,
        model: GeminiModel
    ): List<ParsedMeal> = withContext(Dispatchers.IO) {
        require(BuildConfig.GEMINI_API_KEY != "YOUR_GEMINI_API_KEY") {
            "Set GEMINI_API_KEY in app/build.gradle.kts before logging a meal."
        }

        val prompt = description

        val systemInstruction = """
            You are a nutrition parser. For every meal, make "reasoning" the first key in its
            object and reason before producing any numeric values. First estimate the gram weight
            of each ingredient, then calculate the remaining calorie budget using Atwater factors:
            protein 4 kcal/g, carbohydrate 4 kcal/g, fat 9 kcal/g, and alcohol 7 kcal/g.
            Treat every number explicitly supplied by the user as a fixed constraint. For partial
            nutrition labels, keep the supplied values fixed and impute realistic values for
            unmentioned nutrients using real-world food composition data (USDA / UK McCance &
            Widdowson). Do not fill omitted nutrients with zero; use 0.0 only when the food
            genuinely lacks that nutrient.
            Keep the nutrition values internally consistent: totalCaloriesKcal should closely
            match (proteinGrams * 4) + (totalCarbohydrateGrams * 4) + (totalFatGrams * 9);
            totalCarbohydrateGrams must be at least dietaryFiberGrams + sugarGrams; totalFatGrams
            must be at least saturatedFatGrams + unsaturatedFatGrams + transFatGrams;
            unsaturatedFatGrams should roughly equal monounsaturatedFatGrams +
            polyunsaturatedFatGrams; energyFromFatKcal should roughly equal totalFatGrams * 9.
            Parse multiple meals independently and return exactly one array item per meal.
            Infer meal type from the description (breakfast, lunch, dinner, snack, or unknown).
            Follow the exact response schema and field names.
            Meal type must be one of MEAL_TYPE_BREAKFAST, MEAL_TYPE_LUNCH, MEAL_TYPE_DINNER,
            MEAL_TYPE_SNACK, or MEAL_TYPE_UNKNOWN.
        """.trimIndent()
        val requestJson = JSONObject()
            .put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstruction))
                )
            )
            .put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("responseSchema", responseSchema())
            )

        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/${model.apiName}:generateContent?key=${BuildConfig.GEMINI_API_KEY}")
            .header("Connection", "close")
            .post(requestJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        var lastFailure: IOException? = null
        repeat(2) { attempt ->
            try {
                client.newCall(request).execute().use { response ->
                    val responseBody = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val detail = responseBody.take(300)
                        error("Gemini request failed with ${model.label} (${response.code}): $detail")
                    }
                    return@withContext parseResponse(responseBody, mealDate)
                }
            } catch (error: IOException) {
                lastFailure = error
                if (attempt < 1) delay(1_000L)
            }
        }
        error("Gemini request timed out or could not connect: ${lastFailure?.message ?: "service unavailable"}")
    }

    private fun responseSchema(): JSONObject {
        val properties = JSONObject()
        fun addProperty(name: String, type: String, format: String? = null, enumValues: List<String>? = null) {
            val property = JSONObject().put("type", type)
            format?.let { property.put("format", it) }
            enumValues?.let { property.put("enum", JSONArray(it)) }
            properties.put(name, property)
        }

        addProperty("reasoning", "string")
        addProperty("mealName", "string")
        addProperty(
            "mealType",
            "string",
            enumValues = listOf(
                "MEAL_TYPE_BREAKFAST",
                "MEAL_TYPE_LUNCH",
                "MEAL_TYPE_DINNER",
                "MEAL_TYPE_SNACK",
                "MEAL_TYPE_UNKNOWN"
            )
        )
        addProperty("totalCaloriesKcal", "number")
        addProperty("energyFromFatKcal", "number")
        addProperty("proteinGrams", "number")
        addProperty("totalCarbohydrateGrams", "number")
        addProperty("dietaryFiberGrams", "number")
        addProperty("sugarGrams", "number")
        addProperty("totalFatGrams", "number")
        addProperty("saturatedFatGrams", "number")
        addProperty("unsaturatedFatGrams", "number")
        addProperty("monounsaturatedFatGrams", "number")
        addProperty("polyunsaturatedFatGrams", "number")
        addProperty("transFatGrams", "number")
        addProperty("cholesterolMg", "number")
        addProperty("sodiumMg", "number")
        addProperty("potassiumMg", "number")
        addProperty("calciumMg", "number")
        addProperty("ironMg", "number")
        addProperty("magnesiumMg", "number")
        addProperty("phosphorusMg", "number")
        addProperty("zincMg", "number")
        addProperty("copperMg", "number")
        addProperty("manganeseMg", "number")
        addProperty("chlorideMg", "number")
        addProperty("seleniumMcg", "number")
        addProperty("iodineMcg", "number")
        addProperty("chromiumMcg", "number")
        addProperty("molybdenumMcg", "number")
        addProperty("vitaminAMcg", "number")
        addProperty("vitaminCMg", "number")
        addProperty("vitaminDMcg", "number")
        addProperty("vitaminEMg", "number")
        addProperty("vitaminKMcg", "number")
        addProperty("thiaminMg", "number")
        addProperty("riboflavinMg", "number")
        addProperty("niacinMg", "number")
        addProperty("pantothenicAcidMg", "number")
        addProperty("vitaminB6Mg", "number")
        addProperty("biotinMcg", "number")
        addProperty("folateMcg", "number")
        addProperty("folicAcidMcg", "number")
        addProperty("vitaminB12Mcg", "number")
        addProperty("caffeineMg", "number")

        val required = JSONArray()
        val propertyKeys = properties.keys()
        while (propertyKeys.hasNext()) {
            required.put(propertyKeys.next())
        }
        val mealSchema = JSONObject()
            .put("type", "object")
            .put("properties", properties)
            .put("required", required)
        return JSONObject()
            .put("type", "array")
            .put("items", mealSchema)
    }

    private fun parseResponse(responseBody: String, mealDate: LocalDate): List<ParsedMeal> {
        val text = JSONObject(responseBody)
            .getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts").getJSONObject(0)
            .getString("text").trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val meals = JSONArray(text)
        require(meals.length() > 0) { "Gemini returned no meals." }
        return List(meals.length()) { index ->
            val json = meals.getJSONObject(index)
            ParsedMeal(
                reasoning = json.optString("reasoning", ""),
                mealName = json.getString("mealName"),
                mealType = json.getString("mealType"),
                totalCaloriesKcal = json.optDouble("totalCaloriesKcal", 0.0),
                energyFromFatKcal = json.optDouble("energyFromFatKcal", 0.0),
                proteinGrams = json.optDouble("proteinGrams", 0.0),
                totalCarbohydrateGrams = json.optDouble("totalCarbohydrateGrams", 0.0),
                dietaryFiberGrams = json.optDouble("dietaryFiberGrams", 0.0),
                sugarGrams = json.optDouble("sugarGrams", 0.0),
                totalFatGrams = json.optDouble("totalFatGrams", 0.0),
                saturatedFatGrams = json.optDouble("saturatedFatGrams", 0.0),
                unsaturatedFatGrams = json.optDouble("unsaturatedFatGrams", 0.0),
                monounsaturatedFatGrams = json.optDouble("monounsaturatedFatGrams", 0.0),
                polyunsaturatedFatGrams = json.optDouble("polyunsaturatedFatGrams", 0.0),
                transFatGrams = json.optDouble("transFatGrams", 0.0),
                cholesterolMg = json.optDouble("cholesterolMg", 0.0),
                sodiumMg = json.optDouble("sodiumMg", 0.0),
                potassiumMg = json.optDouble("potassiumMg", 0.0),
                calciumMg = json.optDouble("calciumMg", 0.0),
                ironMg = json.optDouble("ironMg", 0.0),
                magnesiumMg = json.optDouble("magnesiumMg", 0.0),
                phosphorusMg = json.optDouble("phosphorusMg", 0.0),
                zincMg = json.optDouble("zincMg", 0.0),
                copperMg = json.optDouble("copperMg", 0.0),
                manganeseMg = json.optDouble("manganeseMg", 0.0),
                chlorideMg = json.optDouble("chlorideMg", 0.0),
                seleniumMcg = json.optDouble("seleniumMcg", 0.0),
                iodineMcg = json.optDouble("iodineMcg", 0.0),
                chromiumMcg = json.optDouble("chromiumMcg", 0.0),
                molybdenumMcg = json.optDouble("molybdenumMcg", 0.0),
                vitaminAMcg = json.optDouble("vitaminAMcg", 0.0),
                vitaminCMg = json.optDouble("vitaminCMg", 0.0),
                vitaminDMcg = json.optDouble("vitaminDMcg", 0.0),
                vitaminEMg = json.optDouble("vitaminEMg", 0.0),
                vitaminKMcg = json.optDouble("vitaminKMcg", 0.0),
                thiaminMg = json.optDouble("thiaminMg", 0.0),
                riboflavinMg = json.optDouble("riboflavinMg", 0.0),
                niacinMg = json.optDouble("niacinMg", 0.0),
                pantothenicAcidMg = json.optDouble("pantothenicAcidMg", 0.0),
                vitaminB6Mg = json.optDouble("vitaminB6Mg", 0.0),
                biotinMcg = json.optDouble("biotinMcg", 0.0),
                folateMcg = json.optDouble("folateMcg", 0.0),
                folicAcidMcg = json.optDouble("folicAcidMcg", 0.0),
                vitaminB12Mcg = json.optDouble("vitaminB12Mcg", 0.0),
                caffeineMg = json.optDouble("caffeineMg", 0.0),
                mealDate = mealDate
            )
        }
    }
}

enum class GeminiModel(val label: String, val apiName: String) {
    HYDROGEN("Gemini 4 Hydrogen", "gemini-4-hydrogen"),
    FLASH_3_8("Gemini 3.8 Flash", "gemini-3.8-flash"),
    FLASH_3_6("Gemini 3.6 Flash", "gemini-3.6-flash"),
    FLASH_3_5_LITE("Gemini 3.5 Flash Lite", "gemini-3.5-flash-lite")
}
