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

### Agents

For local build and device-debug work, use the following workflow:

- Compile and assemble the debug APK from the repository root:
  ```bash
  ./gradlew assembleDebug --no-daemon
  ```
- The APK is written to
  `app/build/outputs/apk/debug/app-debug.apk`.
- Connect the app to a phone through Android Wireless Debugging:
  ```bash
  ~/android-sdk/platform-tools/adb connect <PHONE_IP>:<CONNECTION_PORT>
  ~/android-sdk/platform-tools/adb devices -l
  ```
  Pairing is a separate first step when needed:
  ```bash
  ~/android-sdk/platform-tools/adb pair <PAIRING_IP>:<PAIRING_PORT>
  ```
- Install or replace the debug build on the connected device:
  ```bash
  ~/android-sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk
  ```
- Force-stop and launch the app for a clean test:
  ```bash
  ~/android-sdk/platform-tools/adb shell am force-stop com.example.quickcalorielogger
  ~/android-sdk/platform-tools/adb shell am start -n com.example.quickcalorielogger/.MainActivity
  ```
- Capture the current Compose/Android UI hierarchy and inspect visible labels,
  controls, and bounds:
  ```bash
  ~/android-sdk/platform-tools/adb shell uiautomator dump /sdcard/window.xml
  ~/android-sdk/platform-tools/adb pull /sdcard/window.xml /tmp/window.xml
  ```
- Capture crash and app errors while testing:
  ```bash
  ~/android-sdk/platform-tools/adb logcat -c
  ~/android-sdk/platform-tools/adb logcat -d -v brief '*:E'
  ```
- Agents should rebuild after source changes, reinstall the APK, launch it,
  inspect the UI hierarchy, and check logcat for `AndroidRuntime`, `FATAL`,
  or `quickcalorielogger` errors. When an issue involves a specific screen
  control, dump the hierarchy after scrolling or opening the relevant menu,
  then use coordinates only for local device smoke tests.

### Meal dates and multiple meals

The model menu includes free-tier Gemini 4 Hydrogen, plus Gemini 3.8 Flash,
Gemini 3.6 Flash, and Gemini 3.5 Flash-Lite as backups. Gemini 4 Hydrogen is
the default. Models do not fall back automatically: if a request fails, the app
shows an error and the user can retry with another model.
The **Recently logged** section can refresh records from Health Connect for the
last day, week, month, or a custom date range. Use **Minimize** to collapse the
recent-meal list and **Expand** to restore it. Reading and writing nutrition
permissions are requested separately as needed.
Each recently logged nutrition row includes a Delete action that removes the
specific Health Connect record by its metadata ID.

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

### Export body composition data

Use **Export body composition** to download Health Connect weight and body fat
percentage records for the same preset or custom date ranges. Separate
`timestamp`, `weightKg`, and `bodyFatPercent` columns are included; each source
record is exported on its own row so the CSV contains only body composition data.

### Daily supplements

Use **Log Daily Supplements** to insert the fixed creatine, fish-oil, magnesium,
B6, vitamin C, vitamin D, and vitamin K supplement stack directly into Health
Connect for the selected meal date. This action bypasses Gemini.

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