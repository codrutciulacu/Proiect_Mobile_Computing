import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.room)
    alias(libs.plugins.kotlin.serialization)
    id("com.google.dagger.hilt.android")
}

// Supabase settings come from local.properties (not committed) or, in CI, from environment
// variables. Missing values become empty strings so the build still passes without them.
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

fun configValue(name: String): String =
    localProperties.getProperty(name) ?: System.getenv(name) ?: ""

room {
    // Room exports each schema version as JSON here; we commit it so migrations can be tested.
    schemaDirectory("$projectDir/schemas")
}

android {
    namespace = "com.university.proiect.mobile.computing"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.university.proiect.mobile.computing"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "SUPABASE_URL", "\"${configValue("SUPABASE_URL")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${configValue("SUPABASE_ANON_KEY")}\"")

        // Test user for the Supabase instrumented tests (#22, #23). Passed only to the test
        // runner, never compiled into the app. Without it the tests are skipped.
        configValue("SUPABASE_TEST_EMAIL").takeIf { it.isNotBlank() }
            ?.let { testInstrumentationRunnerArguments["supabaseTestEmail"] = it }
        configValue("SUPABASE_TEST_PASSWORD").takeIf { it.isNotBlank() }
            ?.let { testInstrumentationRunnerArguments["supabaseTestPassword"] = it }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    sourceSets {
        // MigrationTestHelper reads the exported schema JSON files from the test APK's assets.
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation("androidx.compose.material:material-icons-extended")
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    // Background sync worker (#27)
    implementation(libs.androidx.work.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.postgrest)
    implementation(libs.supabase.auth)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.androidx.compose.material.icons.extended)
    // Screen navigation and back stack
    implementation(libs.androidx.navigation.compose)

    implementation(libs.hilt.android)
    implementation("androidx.hilt:hilt-lifecycle-viewmodel-compose:1.4.0")
    ksp("com.google.dagger:hilt-android-compiler:2.60.1")

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

tasks.matching { it.name.contains("AarMetadata") }.configureEach {
    enabled = false
}