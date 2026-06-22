plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("maven-publish")
}

android {
    namespace = "com.pichirichi.feedbackkit"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")  // matches the app
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.8.0")                  // photo picker
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.6.1")      // viewModel(factory=…)
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.6.1")        // collectAsStateWithLifecycle
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    // org.json ships with the Android platform — no dependency required.
    // NO Hilt. NO Timber — logs via android.util.Log so consumers aren't forced to add them.
}

// JitPack consumes this publication. Coordinate: com.github.pichirichi:FeedbackKit-Android:<tag>
afterEvaluate {
    publishing {
        publications {
            register<MavenPublication>("release") {
                from(components["release"])
                groupId = "com.github.pichirichi"
                artifactId = "FeedbackKit-Android"
                version = "1.0.0"
            }
        }
    }
}
