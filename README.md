# VSM-App

VSM-App is an Android voter-list client backed by Firebase Authentication and the existing Supabase `public.voters` table. Admins can upload text-based voter-list PDFs, review/edit extracted rows, import them in batches, and create private cloud snapshots. Admins and users can search Bengali or English voter names, view details, create individual slips, and print through Android Print or a paired Bluetooth printer.

The app only uses the existing voter columns: `id`, `serial_no`, `voter_name`, `father_name`, `mother_name`, `address`, `uploaded_by`, and `created_at`. It does not create, alter, or delete voter rows as part of setup. Imported rows send the five editable voter fields and leave database-managed fields to Supabase. Scanned/image-only PDFs need OCR and are not parsed by this version; the PDF is not imported unless extracted rows are reviewed and explicitly submitted. The original starter `VoterDatabase.java` and on-device SQLite database are retained untouched; this cloud client does not automatically migrate or erase any older local-only records.

## Cloud configuration

Never put Firebase service-account credentials or a Supabase `service_role` key in this app. Use only Firebase client configuration and the Supabase publishable key.

For local builds, set these Gradle properties in `~/.gradle/gradle.properties`:

```properties
vsm.firebase.apiKey=YOUR_FIREBASE_WEB_API_KEY
vsm.firebase.appId=YOUR_FIREBASE_ANDROID_APP_ID
vsm.firebase.projectId=YOUR_FIREBASE_PROJECT_ID
vsm.supabase.url=https://YOUR_PROJECT.supabase.co
vsm.supabase.publishableKey=YOUR_SUPABASE_PUBLISHABLE_KEY
```

For GitHub Actions, configure repository secrets `VSM_FIREBASE_API_KEY`, `VSM_FIREBASE_APP_ID`, `VSM_FIREBASE_PROJECT_ID`, `VSM_SUPABASE_PUBLISHABLE_KEY` and repository variable `VSM_SUPABASE_URL`. The workflow can compile without them, but Firebase sign-in and Supabase access require valid values.

1. Configure Firebase Email/Password Authentication and create accounts. Set the trusted Firebase custom claim `vsm_role` to exactly `admin` or `user` using a trusted Firebase Admin SDK environment; never let the Android client assign roles.
2. In Supabase, configure Firebase as a Third-Party Auth provider for the same Firebase project before applying `supabase/secure_voters_storage.sql`. The publishable key alone cannot grant access; requests include the signed Firebase ID token.
3. Run `supabase/inspect_existing_schema.sql` read-only first. Confirm the documented `voters` columns and review current policies. Then review/apply `supabase/secure_voters_storage.sql` in the Supabase SQL Editor. It adds uniquely named restrictive guards and app policies without dropping existing policies or voter data, creates new private `vsm-app-pdf-imports` and `vsm-app-voter-backups` buckets, and limits app document access to each admin's own Firebase UID folder. It stops if either app-named bucket already exists as public, so its contents/settings can be reviewed first. Users can read voters; only admins can insert/update/delete or use the app buckets. Existing policies remain in place but cannot bypass these restrictive guards for the voter table and app buckets.

Admin-only upload/import is enforced in the app and by RLS. Cloud Backup creates a timestamped JSON snapshot of all existing voter rows in the private `vsm-app-voter-backups` bucket; it keeps earlier snapshots. Original PDFs are uploaded to the private `vsm-app-pdf-imports` bucket. Bluetooth printer pairing is performed in Android Settings, then the paired device is selected in the app. Direct Bluetooth printing sends UTF-8 text; Bengali output depends on the printer's character support. Standard Android printing is also available.

## Build and checks

Install JDK 17 and Android SDK platform 35, then run:

```sh
./gradlew testVoterImport assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions runs the PDF parser checks, builds the APK on pushes to `main`, pull requests, or manual dispatch, and uploads it as `vsm-app-debug-apk`.
