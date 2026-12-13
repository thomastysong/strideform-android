# Strideform

Strideform is a local Android training journal for Android 8 and newer. Start a suggested workout from Today or use Train to pick a routine, build your own or browse exercise demonstrations. The date picker lets you plan future meals and workouts. Use the sliders button to set equipment, units, goals, rest time and optional cycle tracking.

## Training plans and form guides

In Train, open **Build a goal plan**. Pick muscle growth, strength or muscular endurance, then choose equipment, weekdays and a start date. Preview one, two or four weeks. The four-week template adds reps in weeks two and three and eases volume in week four. Choose mixed or vegetarian meals to populate Food, or skip the menu. An optional calorie target scales the sample portions. Mark meals eaten to count them. Replacing or ending a plan removes its remaining generated workouts and uneaten meals from today onward. Existing manual entries and completed sessions stay in the journal.

Under **Train → Exercises**, filter 45 movements by goal, equipment or muscle. Tap a movement for its offline 3D guide. Drag horizontally to orbit, use the magnifier for a closer view, or hold the start or end pose. Lime highlights the target muscles, orange shows supporting muscles and cyan rings indicate where to apply pressure or maintain contact. The highlights are coaching cues. The app does not measure individual force or muscle activity. The same controls are available when adding exercises to a routine or an active workout.

The bundled mesh adapts [BodyParts3D](https://dbarchive.biosciencedbc.jp/en/bodyparts3d/download.html), © The Database Center for Life Science licensed under [CC Attribution 4.0 International](https://creativecommons.org/licenses/by/4.0/). Strideform simplifies and mirrors selected version 4.0 meshes, adjusts proportions, adds modeled abdominal and latissimus dorsi shapes, and rigs the figure for illustrative movement.

## How recommendations work

The coach chooses between two full-body templates for your equipment, favoring less recently trained muscles. It compares your daily check-in with up to 60 past sessions and weights the five nearest by similarity in routine, sleep, energy, mood, soreness and work hours. Your difficulty rating adjusts the next suggested set or rep count. Low energy, short sleep or high soreness takes priority. Custom and scheduled routines stay under your control.

## Data and integrations

The profile icon opens **Profile & backup**. A local profile names the existing journal in private Android storage. Uninstalling or clearing storage deletes the local copy. Cycle entries contain dates and notes and are excluded from coaching.

- **Export** saves a readable JSON file. Choose Google Drive in Android’s document picker or another storage location. Use **Import** and confirm to replace the local journal. Importing a file disconnects automatic backup.
- **Sign in with Google** selects a device account and requests identity and Drive app-data access through Google Play services. Confirm to enable automatic backup. WorkManager queues a backup after edits when connected. Check the last successful backup time before uninstalling.
- After reinstalling, choose the same account and confirm **Restore**. The app checks for an existing backup before enabling uploads. **Check Drive & restore** retrieves the latest snapshot. Restore replaces the device journal. A remote version change pauses uploads so you can export local edits before restoring. Sign out to stop automatic backups and retain local data.

Both backup methods include the profile, schedule, active workout, meals, check-ins, imported Health Connect totals and hidden cycles. Automatic backup uses one file in the app’s private Drive folder. Google access tokens are kept in memory and excluded from backups. Backup files are limited to 16 MiB.

### Google Cloud setup for automatic backup

Enable the [Drive API](https://console.cloud.google.com/apis/library/drive.googleapis.com), configure the Google Auth Platform audience and add test users if needed. Register an [Android OAuth client](https://console.cloud.google.com/auth/clients) with package `app.strideform` and the signing certificate SHA-1 from `./gradlew :app:signingReport`. Register each signing key in the same project for access to the same app-data folder. The client requests OpenID, verified email and `drive.appdata`. Google matches the installed app by package and certificate. The file picker works independently of this setup. [Google authorization guide](https://developer.android.com/identity/authorization) · [Drive app data](https://developers.google.com/workspace/drive/api/guides/appdata)

### Health Connect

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
