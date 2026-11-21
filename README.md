# Large-Language-Meals

## Large Language Meals

This repository contains a single-screen Jetpack Compose Android app called
Large Language Meals. It sends plaintext meal descriptions to a selectable
Gemini model and writes the parsed nutrition values to Android Health Connect.
A single request can contain multiple meals, such as lunch and dinner, and each
is logged as a separate record.

### Setup

1. Open the project in Android Studio with an Android SDK that includes API 35.
2. Open the gitignored `secrets.properties` file at the project root and paste
   your key:
   ```properties
   GEMINI_API_KEY=your-key-here
   ```
   Do not commit a real key. If the file is absent, the app builds with a
   placeholder and reports a configuration error when a meal is submitted.
3. Run the app on an Android 14+ device or emulator with Health Connect
   available, then grant the nutrition write permission when prompted.

### Meal dates and multiple meals

The model menu includes free-tier Gemini 4 Hydrogen, plus Gemini 3.8 Flash,
Gemini 3.6 Flash, and Gemini 3.5 Flash-Lite as backups. Gemini 4 Hydrogen is
the default. Models do not fall back automatically: if a request fails, the app
shows an error and the user can retry with another model.
The **Recently logged** section can refresh records from Health Connect for the
last 24 hours; reading and writing nutrition permissions are requested separately
as needed.

Choose a model from the model dropdown, then optionally provide a natural-language
date with the date picker. Describe the meal type in the text, such as
`Lunch: chicken salad. Dinner: salmon with rice.` The selected date is applied
to every meal returned by Gemini, and the app writes each meal separately using
that date. Health Connect receives a short midday interval because it requires
both a start and end instant while the app intentionally does not collect a time.

Gemini responses use pre-number nutrition reasoning and structured JSON output.
The parser estimates macro and micronutrient values consistently, preserving
user-specified constraints and writing all supported Android Health Connect
nutrition fields. The app does not replace omitted values with arbitrary zeros;
genuinely absent nutrients are reported as `0.0`, while realistic composition
values are imputed for omitted nutrients.

### Export nutrition data

Use **Download CSV** to export Health Connect nutrition records for the last
week, month, six months, year, all time, or a custom date range. Android's
download/save dialog chooses the destination, and the CSV includes meal details,
the 42 supported nutrient fields, units in their field names, and Gemini
reasoning text.

### Saved foods

Use the **Saved foods** table below the meal description and its `+` button to
save reusable foods with calories, protein, fat, and carbohydrate values. The
table scrolls independently when it contains many rows. While typing a meal,
enter `@` followed by a food name to see matching inline suggestions; the
keyboard stays open and the suggestions narrow as you type. Selecting
`@proteinwraps`, for example, inserts the token into the description; before
Gemini receives the request, it expands to
`protein wraps (100kcal, 10g protein, 2g fat, 20g carbs)`.
Each saved food is assigned a persistent color, and matching `@food` tokens in
the description receive a subtle background highlight in that color.

The implementation is split between:

- `HealthConnectManager.kt`: permission checks and `NutritionRecord` insertion.
- `GeminiRepository.kt`: Gemini REST request and response parsing.
- `MainActivity.kt`: Compose UI and permission/request state flow.