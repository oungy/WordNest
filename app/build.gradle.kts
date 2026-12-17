plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// Keep the texts shipped inside the APK identical to the repository notices.
val noticeAssets = layout.buildDirectory.dir("generated/wordnestNotices")
val prepareNotices by tasks.registering(Sync::class) {
    from(rootProject.files("LICENSE", "NOTICE.md")) { into("legal") }
    into(noticeAssets)
}
tasks.named("preBuild") { dependsOn(prepareNotices) }

android {
    namespace = "io.github.oungy.wordnest"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.oungy.wordnest"
        minSdk = 26
        targetSdk = 36
        versionCode = 11
        versionName = "1.0.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets.getByName("main").assets.srcDir(noticeAssets)

    bundle {
        language { enableSplit = false }
    }

    buildTypes {
        val production = getByName("release") {
            // Keep the public signing identity separate from the original local pilot.
            applicationIdSuffix = ".android"
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        // Only for upgrading the original, locally signed installation.
        create("personal") {
            initWith(production)
            applicationIdSuffix = null
            versionNameSuffix = "-personal"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
        getByName("debug") { versionNameSuffix = "-debug" }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.room.runtime)
    implementation(libs.gson)
    constraints {
        implementation(libs.errorprone.annotations)
    }
    ksp(libs.androidx.room.compiler)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
