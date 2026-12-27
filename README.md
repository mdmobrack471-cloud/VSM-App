# VSM-App

Android project foundation for online voter-list management. This first buildable baseline still has the local SQLite CRUD screen; Firebase sign-in, Supabase data sync, PDF import/upload, and Bluetooth printing are not wired into the app yet. The Firebase client dependency/configuration hooks are present.

The GitHub repository was empty when work began, so there was no prior Firebase implementation to retain. The Firebase Auth dependency and configuration hooks are included in this new project.

## Configuration

Never put Firebase service-account credentials or a Supabase `service_role` key in this app. The Android app must use only a Firebase client configuration and the Supabase publishable key.

For local builds, provide Gradle properties in `~/.gradle/gradle.properties`:

```properties
vsm.firebase.apiKey=YOUR_FIREBASE_WEB_API_KEY
vsm.firebase.appId=YOUR_FIREBASE_ANDROID_APP_ID
vsm.firebase.projectId=YOUR_FIREBASE_PROJECT_ID
vsm.supabase.url=https://YOUR_PROJECT.supabase.co
vsm.supabase.publishableKey=YOUR_SUPABASE_PUBLISHABLE_KEY
```

For GitHub Actions, configure repository secret values `VSM_FIREBASE_API_KEY`, `VSM_FIREBASE_APP_ID`, `VSM_FIREBASE_PROJECT_ID`, `VSM_SUPABASE_PUBLISHABLE_KEY`, plus repository variable `VSM_SUPABASE_URL`. The workflow still builds if these values are absent, but cloud sign-in and data access require them.

The existing `voters` columns are `id`, `serial_no`, `voter_name`, `father_name`, `mother_name`, `address`, `uploaded_by`, and `created_at`; do not add assumed voter identity columns. The `profiles` columns and existing RLS policies still need inspection. Run the read-only `supabase/inspect_existing_schema.sql` in the Supabase SQL Editor and use its results before creating migrations. No schema-changing migration is included until the profile UID/role columns and current policies are known. Configure Firebase as a Supabase Third-Party Auth provider only after verifying the project's JWT issuer/audience settings.

## Build

Install JDK 17 and Android SDK platform 35, then run:

```sh
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The **Android APK** GitHub Actions workflow builds on pushes to `main`, pull requests, or manual dispatch and uploads the APK as `vsm-app-debug-apk`.
