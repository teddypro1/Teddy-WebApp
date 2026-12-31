# Google Sign-In setup for Teddy

Teddy uses Android Credential Manager to obtain a Google ID token, then exchanges it with Supabase Auth. Supabase validates the identity and issues the Teddy session. The app persists that session through the existing Android Keystore-backed session manager.

## Google Cloud configuration

The Teddy Google Auth Platform project has:
- A Web OAuth client used as the Credential Manager server client ID.
- An Android Debug OAuth client for package `com.teddy.bpositive` and the Cloud Debug signing certificate.
- An Android Release OAuth client for package `com.teddy.bpositive` and the Production Release signing certificate.

The Supabase Google provider is enabled with the Web OAuth Client ID and its Client Secret. Keep the Client Secret in Supabase only; never add it to Android source or GitHub.

The Web OAuth client's authorized redirect URI must include the Supabase callback URL:

```
https://axklmzuepqcbxsbxvtdn.supabase.co/auth/v1/callback
```

The Android OAuth clients must match the app package and signing certificate SHA-1 values reported by the corresponding GitHub Actions workflows. If either signing key is rotated, create/update the matching Android OAuth client.

## Android app configuration

The app resource `app/src/main/res/values/strings.xml` contains the **Web application Client ID**:

```xml
<string name="google_web_client_id">387238137312-bmsr9dh0nnoj3h5i27nks9u8r7jt3p21.apps.googleusercontent.com</string>
```

Do not replace this with either Android OAuth Client ID. Credential Manager uses the Web Client ID as its server client ID; the Android OAuth clients register the package/signing-certificate combinations.

## Build and verification

1. Build and install the Cloud Debug APK signed with the persistent Cloud Debug keystore.
2. On a device with Google Play services and a Google account, tap **Continue with Google**.
3. Verify first-time Google account creation, returning-user sign-in, authenticated home-screen navigation, session persistence after restarting the app, and logout.
4. Verify email/password sign-in and sign-up remain functional.
5. For a Production Release build, use the Android Release OAuth registration corresponding to the production signing certificate.

The Google Sign-In implementation does not require a Supabase schema, RLS policy, Edge Function, or email-verification redirect change. The release workflow change only reports the production signing certificate SHA-1; it does not change the release signing key.
