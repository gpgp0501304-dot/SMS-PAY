# SMS PAY

A new Android application (single APK) with User and Admin roles.

## Project constraints
- Firebase project: `sms-pay-f18d0`
- Android application ID: `com.smspay.app`
- Firebase Spark (free) plan only.
- No Firebase Storage, Cloud Functions, paid hosting, paid SMS, or paid external APIs.
- Features #62 (shared Phonyva notifications) and #65 (shared webhook) are intentionally excluded.
- Android status and navigation bars remain visible.

## Build
Open this repository in Android Studio or run the GitHub Actions workflow **Android APK Build**. The debug APK is uploaded as a workflow artifact.

## Firebase setup
1. Register Android app `com.smspay.app` in Firebase project `sms-pay-f18d0`.
2. Place the downloaded `google-services.json` at the repository root.
3. Enable Email/Password in Firebase Authentication.
4. Create Cloud Firestore in production mode.
5. Deploy `firestore.rules` and `firestore.indexes.json` using Firebase CLI:
   ```sh
   firebase use sms-pay-f18d0
   firebase deploy --only firestore:rules,firestore:indexes
   ```
6. In Firestore Console, create `admins/{your-auth-uid}` with `active: true` to bootstrap the first administrator. Only an existing active admin can manage other admin records through the app.

The app deliberately does not use Firebase Storage. Do not enable billing to build or run the app. Firestore/Auth quotas and provider limits still apply.

## Security
Never let the Android client directly change wallet balances, roles, or approval status. Those writes are restricted to an active admin by Firestore rules. Review rules before deploying them.
