# Google Sign-In setup for Teddy

This feature uses Android Credential Manager to obtain a Google ID token, then exchanges that token with Supabase Auth. Supabase remains responsible for identity validation and issues the Teddy session; the app stores that session through the existing Android Keystore-backed session manager.

## Google Cloud setup

1. Open Google Auth Platform for the Google Cloud project used by Teddy.
2. Configure the consent screen (app name, support email, developer contact) and add the `openid`, `email`, and `profile` scopes.
3. Create a **Web application** OAuth client. Add `https://teddy-website.pages.dev` as an authorized JavaScript origin if required by the console.
4. In Supabase Dashboard → Authentication → Sign In / Providers → Google, copy the Supabase callback URL and add it to the Web OAuth client's authorized redirect URIs.
5. Save the Web OAuth Client ID and Client Secret. Keep the Client Secret in Supabase only; never add it to Android or GitHub source.
6. Create **Android** OAuth clients for package `com.teddy.bpositive` using the Cloud Debug and Production Release signing certificate SHA-1 fingerprints. Register both Android client IDs in the Supabase Google provider configuration.
7. In Supabase, list the Web Client ID first, followed by the Android client IDs, separated by commas, and enable Google provider with the Web Client Secret.

## Android app configuration

Replace the placeholder value in `app/src/main/res/values/strings.xml`:

```xml
<string name="google_web_client_id">YOUR_WEB_CLIENT_ID.apps.googleusercontent.com</string>
```

Use the **Web application Client ID** here, not an Android OAuth Client ID. The app uses this ID as Credential Manager's server client ID.

## Build and verification

1. Build and install the Cloud Debug APK signed with the persistent Cloud Debug keystore.
2. On a device with Google Play services and a Google account, tap **Continue with Google**.
3. Verify that a first-time Google user is created in Supabase Auth, a returning user is signed in, and the app opens its authenticated home screen.
4. Verify that email/password sign-in and sign-up still work.

No database schema, RLS policy, Edge Function, email-verification redirect, or release signing configuration is changed by this feature.
