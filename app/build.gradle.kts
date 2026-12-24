plugins { id("com.android.application") }

// Production credentials are supplied only by the project owner at release-build time.
val releaseStoreFile = providers.gradleProperty("EXTENZA_RELEASE_STORE_FILE")
    .orElse(providers.environmentVariable("EXTENZA_RELEASE_STORE_FILE"))
val releaseStorePassword = providers.gradleProperty("EXTENZA_RELEASE_STORE_PASSWORD")
    .orElse(providers.environmentVariable("EXTENZA_RELEASE_STORE_PASSWORD"))
val releaseKeyAlias = providers.gradleProperty("EXTENZA_RELEASE_KEY_ALIAS")
    .orElse(providers.environmentVariable("EXTENZA_RELEASE_KEY_ALIAS"))
val releaseKeyPassword = providers.gradleProperty("EXTENZA_RELEASE_KEY_PASSWORD")
    .orElse(providers.environmentVariable("EXTENZA_RELEASE_KEY_PASSWORD"))

val hasReleaseSigning = listOf(
    releaseStoreFile,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword
).all { it.isPresent && !it.orNull.isNullOrBlank() }

android {
    namespace = "com.extenza.browser"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.extenza.browser"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0-prototype"
        testInstrumentationRunner = "android.test.InstrumentationTestRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = file(releaseStoreFile.get())
                storePassword = releaseStorePassword.get()
                keyAlias = releaseKeyAlias.get()
                keyPassword = releaseKeyPassword.get()
            }
        }
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        create("personalUnsigned") {
            initWith(getByName("release"))
            isDebuggable = false
            signingConfig = null
            matchingFallbacks += listOf("release")
        }
    }
}

tasks.register("verifyReleaseSigningConfiguration") {
    doLast {
        val required = mapOf(
            "EXTENZA_RELEASE_STORE_FILE" to releaseStoreFile.orNull,
            "EXTENZA_RELEASE_STORE_PASSWORD" to releaseStorePassword.orNull,
            "EXTENZA_RELEASE_KEY_ALIAS" to releaseKeyAlias.orNull,
            "EXTENZA_RELEASE_KEY_PASSWORD" to releaseKeyPassword.orNull
        )
        val missing = required.filterValues { it.isNullOrBlank() }.keys
        check(missing.isEmpty()) {
            "Personal-use APK signing is not configured. Supply the missing values through local Gradle properties or environment variables: ${missing.joinToString()}. Never commit signing secrets."
        }
        val keystore = file(releaseStoreFile.get())
        check(keystore.isFile) {
            "Personal-use signing keystore does not exist at the configured EXTENZA_RELEASE_STORE_FILE path."
        }
    }
}

tasks.configureEach {
    if (name == "packageRelease") {
        dependsOn("verifyReleaseSigningConfiguration")
    }
}

dependencies {
    implementation("androidx.javascriptengine:javascriptengine:1.1.1")
}
