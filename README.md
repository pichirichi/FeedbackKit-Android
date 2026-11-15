# FeedbackKit (Android)

A drop-in in-app "Contact Support" / feedback screen for Android apps. Reports POST to a Firebase
Cloud Function backend **that you supply**, each tagged with the sending app's identity so multiple
apps can share one inbox. Android counterpart of the iOS [`FeedbackKit`](https://github.com/pichirichi/FeedbackKit)
Swift Package.

> The library ships **no default backend** — you must pass your own `cloudFunctionUrl`. Keeping the
> endpoint out of this package means consumers don't inadvertently report into someone else's inbox.

- **Jetpack Compose**, Material 3
- **No Hilt, no Timber** — DI-free; logs via `android.util.Log`
- Bundles its own localized strings (en, he/`iw`, es, fr, pt)
- Collects app/device/accessibility context automatically; the host supplies app-specific
  key/values via `additionalContext`

## Install (JitPack)

`settings.gradle.kts`:
```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
```

App `build.gradle.kts`:
```kotlin
implementation("com.github.pichirichi:FeedbackKit-Android:1.2.0")
```

## Usage

```kotlin
FeedbackScreen(
    onBack = { /* pop the screen */ },
    cloudFunctionUrl = "https://your-feedback-endpoint.example.com",  // required
    // Optional:
    tintColor = MaterialTheme.colorScheme.primary,
    additionalContext = mapOf(
        "theme" to "modern",
        "halachicMethod" to "GRA",
        // …any app-specific settings; the library adds "platform" = "Android" itself
    ),
    // Where "Update App" goes if the backend rejects this FeedbackKit version (HTTP 426).
    // Defaults to this app's Google Play page.
    updateUrl = null,
    // Firebase App Check token, sent as X-Firebase-AppCheck. The library has no Firebase dependency.
    appCheckTokenProvider = { Firebase.appCheck.getAppCheckToken(false).await().token },
)
```

The report payload includes `appId` (package name), `appName` (English launcher label), app/build
version, device model, OS version, locale, accessibility flags, `feedbackKitVersion`, and the merged
`additionalContext`.

## Versioning

FeedbackKit Android, iOS and Web share one version number, sent with every report as
`feedbackKitVersion`. The single source is `feedbackKitVersion` in `gradle.properties`, which also
sets the published artifact version. See `VERSIONING.md` in the FeedbackKit workspace for the rules
and the wire contract.

## Requirements

- `minSdk` 26, `compileSdk` 36, JVM 17
- Kotlin 2.3.x with the Compose compiler plugin

## Publishing a release

```bash
# after bumping feedbackKitVersion in gradle.properties
git tag 1.2.0 && git push origin 1.2.0
```
Then trigger the JitPack build at <https://jitpack.io/#pichirichi/FeedbackKit-Android/1.2.0>.

## License

Proprietary — © pichirichi.
