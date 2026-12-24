plugins { id("com.android.application") }
android {
    namespace = "com.extenza.browser"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.extenza.browser"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "0.2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release { isMinifyEnabled = false }
    }
}


dependencies {
    implementation("androidx.javascriptengine:javascriptengine:1.1.1")
    // Lightweight Ed25519 implementation keeps plugin signature verification
    // available on the app's full minSdk range without global JCA provider changes.
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")

    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
