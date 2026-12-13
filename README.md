# Strideform

Strideform is a local Android training journal for Android 8 and newer. Start a suggested workout from Today or use Train to pick a routine, build your own or browse exercise demonstrations. The date picker lets you plan future meals and workouts. Use the sliders button to set equipment, units, goals, rest time and optional cycle tracking.

## How recommendations work

The coach chooses between two full-body templates for your equipment, favoring less recently trained muscles. It compares your daily check-in with up to 60 past sessions and weights the five nearest by similarity in routine, sleep, energy, mood, soreness and work hours. Your difficulty rating adjusts the next suggested set or rep count. Low energy, short sleep or high soreness takes priority. Custom and scheduled routines stay under your control.

## Data and integrations

The app keeps the journal in private Android storage. Uninstalling or clearing storage deletes it. The app has no network permission. Cycle entries contain dates and notes and are excluded from coaching.

Use Life to import steps and sleep from Health Connect for the selected date. For Oura, first enable sharing from Oura to Health Connect. Sleep covers the previous noon to the selected noon. Entering sleep hours manually overrides the imported value. A saved workout retains the check-in values used to learn from its rating. [Oura setup](https://support.ouraring.com/hc/en-us/articles/10786105824531-Health-Connect-by-Android-Integration)

## Build

Use JDK 17, Android SDK 36 and build tools 35.0.0. Set ANDROID_HOME or configure the SDK in Android Studio.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug
./gradlew :app:connectedDebugAndroidTest  # with an emulator or device
./gradlew :app:assemblePreview
```

The preview APK at `app/build/outputs/apk/preview/app-preview.apk` uses the machine's development key. Android requires the same signing key for in-place updates. The release variant requires separate signing.

## Sources

- Food values per 100 g come from USDA FoodData Central, SR Legacy (April 2018). The bundled table includes records with calories and all three macros, excluding the baby food category. Portions scale with gram weight. The app displays the original FDC identifier for each food. [USDA data](https://fdc.nal.usda.gov/fdc-datasets/FoodData_Central_sr_legacy_food_csv_2018-04.zip)
- Barlow Condensed Bold is distributed under the SIL Open Font License. [Barlow](https://github.com/google/fonts/tree/main/ofl/barlowcondensed)
- Workout photography comes from Unsplash. [Barbell](https://images.unsplash.com/photo-1517836357463-d25dfeac3438) · [Dumbbells](https://images.unsplash.com/photo-1583454110551-21f2fa2afe61) · [License](https://unsplash.com/license)
