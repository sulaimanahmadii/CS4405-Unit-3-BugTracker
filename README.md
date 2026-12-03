# CS4405 - Unit 3 - BugTracker

This project was developed for the Unit 3 assignment in **CS4405 - Mobile Applications** at the **University of the People**. It demonstrates offline issue tracking with Room, Retrofit synchronization, lifecycle state preservation, WorkManager retries, and a branch-based Git workflow.

Android Studio project: Kotlin + Jetpack Compose, package `com.example.bugtracker`, minimum API 26.

## Run the demo

1. Open this folder in Android Studio and allow Gradle sync to finish.
2. Start the installed Medium Phone emulator.
3. In a terminal in this folder, start the local API:

   ```sh
   python3 backend/server.py --db backend/bugs.sqlite3
   ```

4. Connect the device to the API (repeat after restarting the emulator):

   ```sh
   "$HOME/Library/Android/sdk/platform-tools/adb" reverse tcp:8765 tcp:8765
   ```

5. Run the `app` configuration in Android Studio. Use the **debug** build for this local HTTP demo.

No Google login is needed. The backend uses Python's standard library and saves records in SQLite. It binds only to 127.0.0.1. Keep its terminal running during the demo. `GET /health`, `GET /bugs`, and `PUT /bugs/{id}` are real HTTP endpoints.

## Features and design

- Room stores bugs locally. The Kotlin repository performs database writes off the UI thread; Java Room declarations use the standard annotation processor.
- Compose supports create, read, update, and delete with title, description, status, priority, and creation date. Blank titles cannot be saved. Deletions are confirmed and retained as tombstones for sync.
- Drafts use `rememberSaveable` for recreation and device preferences for relaunch/process loss. Successful saves and Clear draft remove the draft.
- Retrofit uploads pending changes and downloads server records, including deletions. UUID identifiers and mutation revisions make retried uploads idempotent.
- A worker acknowledges only the exact revision uploaded, so a newer local edit remains pending. Downloads do not overwrite dirty local records. Server-assigned versions prevent older downloads replacing newer clean records.
- Conflict policy: pending local changes win when uploaded; otherwise the latest server version wins. The server orders distinct writes by arrival. This is a simple explicit policy, not collaborative field merging.
- WorkManager requires a connected network and retries transport errors, HTTP 408/429, and server errors with exponential backoff starting at 10 seconds. Permanent HTTP errors fail visibly. One-time jobs form a unique chain; periodic work checks every 15 minutes, subject to Android scheduling. App launch and Sync now also request a sync.
- The pending count includes deleted records waiting to upload.

## Test commands

```sh
python3 -m unittest discover -s backend -v
./gradlew assembleDebug testDebugUnitTest
./gradlew connectedDebugAndroidTest lintDebug
```

The emulator/device must be online, the backend must be running, and `adb reverse` must be configured for the real API integration test. Instrumentation tests use generated identifiers, exercise Room CRUD, stale acknowledgements, real bidirectional Retrofit sync, the concurrent edit case, and draft activity recreation. Test bugs are tombstoned after use.

For a manual retry demo, stop the backend, create a bug, and observe Pending sync and a retry message. Restart the backend without tapping Sync now; the scheduled worker should upload it. Backoff timing and connectivity constraints may delay execution.

## Limits

This is a local coursework demo backend, without accounts, authentication, HTTPS hosting, pagination, or production deployment. Debug permits HTTP only for loopback; release builds do not permit this HTTP endpoint. A production server requires an HTTPS base URL and an authentication/security design. The source and feature/hotfix branches are published at https://github.com/sulaimanahmadii/CS4405-Unit-3-BugTracker. It has not been published to an app store. Minimum API 26 is configured; testing on one newer emulator does not prove compatibility on every device or API level. See the accompanying evidence report for what actually ran and passed.

The v2 Room schema adds immutable `createdAt` timestamps. Migration 1→2 preserves existing records and marks their unknown original creation time as zero; the UI explicitly labels these legacy dates unavailable rather than inventing dates.
