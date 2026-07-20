plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.gms.google-services")
}

fun requireIntProp(name: String): Int {
    val value = project.findProperty(name)?.toString()
        ?: System.getenv(name)
        ?: throw GradleException("$name is not set")

    return value.toIntOrNull()
        ?: throw GradleException("$name must be an integer, got '$value'")
}

fun optionalStringProp(name: String): String? {
    return project.findProperty(name)
        ?.toString()
        ?.takeIf { it.isNotBlank() }
        ?: System.getenv(name)?.takeIf { it.isNotBlank() }
}

fun buildConfigString(value: String): String {
    val escaped = value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")

    return "\"$escaped\""
}

// Required version numbers. The release allocator will eventually provide these centrally.
val releaseVersionCode = requireIntProp("RELEASE_VERSION_CODE")
val releaseVersionMajor = requireIntProp("RELEASE_VERSION_MAJOR")
val releaseVersionMinor = requireIntProp("RELEASE_VERSION_MINOR")
val releaseVersionPatch = requireIntProp("RELEASE_VERSION_PATCH")
val releaseVersionName = "$releaseVersionMajor.$releaseVersionMinor.$releaseVersionPatch"

// Legacy API authentication is optional for compilation and local validation.
// A local developer may provide it through ~/.gradle/gradle.properties or the environment.
// Agent build workers must be able to compile without receiving this value.
val remihubApiKey = optionalStringProp("REMIHUB_API_KEY").orEmpty()

// Release signing is configured only when every protected input is available.
// Without these values, assembleRelease produces an unsigned release candidate.
val releaseKeystorePath = optionalStringProp("REMIHUB_KEYSTORE_PATH")
val releaseKeystorePassword = optionalStringProp("REMIHUB_KEYSTORE_PASSWORD")
val releaseKeyAlias = optionalStringProp("REMIHUB_KEY_ALIAS") ?: "remihub"
val releaseKeyPassword = optionalStringProp("REMIHUB_KEY_PASSWORD")
val releaseSigningConfigured =
    !releaseKeystorePath.isNullOrBlank() &&
        !releaseKeystorePassword.isNullOrBlank() &&
        !releaseKeyPassword.isNullOrBlank()

android {
    namespace = "com.alex.remihub"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.alex.remihub"
        minSdk = 26
        targetSdk = 34

        versionCode = releaseVersionCode
        versionName = releaseVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        buildConfigField("String", "BASE_URL", "\"https://remillard.duckdns.org/\"")
        buildConfigField("String", "REMIHUB_API_KEY", buildConfigString(remihubApiKey))
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.8"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    signingConfigs {
        if (releaseSigningConfigured) {
            create("release") {
                storeFile = file(requireNotNull(releaseKeystorePath))
                storePassword = requireNotNull(releaseKeystorePassword)
                keyAlias = releaseKeyAlias
                keyPassword = requireNotNull(releaseKeyPassword)
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )

            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.02.00")

    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.activity:activity-compose:1.8.2")

    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.navigation:navigation-compose:2.7.7")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")

    implementation("com.squareup.retrofit2:retrofit:2.9.0")
    implementation("com.squareup.retrofit2:converter-gson:2.9.0")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")

    implementation("com.google.firebase:firebase-messaging-ktx:23.4.1")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    implementation("androidx.compose.material:material")
    implementation("com.google.android.material:material:1.11.0")
    implementation("com.google.accompanist:accompanist-swiperefresh:0.32.0")
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.datastore:datastore-preferences:1.1.1")
}
