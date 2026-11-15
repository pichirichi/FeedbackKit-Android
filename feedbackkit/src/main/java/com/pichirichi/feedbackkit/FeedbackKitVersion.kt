package com.pichirichi.feedbackkit

/**
 * The FeedbackKit release version, sent with every report as `feedbackKitVersion`.
 *
 * iOS, Android and Web share one version number: a given version means the same wire contract on
 * every platform. Set in `gradle.properties` (`feedbackKitVersion`), which also drives the
 * published artifact version. See VERSIONING.md in the FeedbackKit workspace.
 */
object FeedbackKitVersion {
    const val CURRENT: String = BuildConfig.FEEDBACKKIT_VERSION
}
