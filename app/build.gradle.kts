import org.gradle.api.tasks.testing.logging.TestLogEvent

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.aboutLibraries)
    alias(libs.plugins.kotlin.serialization)
    id("dagger.hilt.android.plugin")
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.apollo)
    alias(libs.plugins.ktlint)
}

val appPackageName = "me.echeung.moemoekyun"

android {
    compileSdk = libsVersionFor("compileSdk").toInt()
    compileSdkMinor = libsVersionFor("compileSdkMinor").toInt()
    namespace = appPackageName

    defaultConfig {
        applicationId = appPackageName
        minSdk = libsVersionFor("minSdk").toInt()
        targetSdk = libsVersionFor("targetSdk").toInt()
        versionCode = 222
        versionName = "7.0.0"
    }

    buildFeatures {
        compose = true
        buildConfig = true

        // Disable unused AGP features
        aidl = false
        renderScript = false
        resValues = false
        shaders = false
    }

    buildTypes {
        named("debug") {
            applicationIdSuffix = ".debug"
            versionNameSuffix = " DEBUG"
        }
        named("release") {
            isShrinkResources = true
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    flavorDimensions.add("variant")
    productFlavors {
        create("full") {
            dimension = "variant"
        }
        create("fdroid") {
            dimension = "variant"

            applicationIdSuffix = ".fdroid"
        }
    }

    androidResources {
        generateLocaleConfig = true
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }

    lint {
        disable.addAll(listOf("MissingTranslation", "ExtraTranslation"))
        enable.addAll(listOf("ObsoleteSdkInt"))

        abortOnError = true
    }

    packaging {
        resources.excludes.addAll(
            listOf(
                "META-INF/DEPENDENCIES",
                "LICENSE.txt",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/README.md",
                "META-INF/NOTICE",
                "META-INF/*.kotlin_module",
                "META-INF/*.version",
            ),
        )
    }
    dependenciesInfo {
        includeInApk = false
    }
}

val jvmVersion: JavaLanguageVersion = JavaLanguageVersion.of(21)
java {
    toolchain {
        languageVersion.set(jvmVersion)
    }
}
kotlin {
    jvmToolchain(jvmVersion.asInt())

    compilerOptions {
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.material.ExperimentalMaterialApi",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
        )
    }
}

apollo {
    service("service") {
        packageName.set(appPackageName)
        introspection {
            endpointUrl.set("https://listen.moe/graphql")
            schemaFile.set(file("src/main/graphql/me/echeung/moemoekyun/schema.graphqls"))
        }
    }
}

ktlint {
    filter {
        exclude { element ->
            element.file.path.contains("generated/")
        }
    }
}

tasks {
    withType<Test> {
        useJUnitPlatform()
        testLogging {
            events = setOf(TestLogEvent.PASSED, TestLogEvent.FAILED, TestLogEvent.SKIPPED)
        }
    }

    named("preBuild") {
        dependsOn("ktlintFormat")
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar)
    implementation(libs.bundles.coroutines)
    implementation(libs.serialization)
    implementation(libs.immutables)

    implementation(platform(libs.okhttp.bom))
    implementation(libs.bundles.okhttp)
    implementation(libs.bundles.retrofit)
    implementation(libs.bundles.coil)
    implementation(libs.bundles.apollo)
    implementation(libs.logcat)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    ksp(libs.kotlin.metadata)

    implementation(platform(libs.compose.bom))
    implementation(libs.bundles.compose)
    implementation(libs.aboutLibraries.compose)
    lintChecks(libs.compose.lintchecks)

    implementation(libs.bundles.navigation)

    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.palette)
    implementation(libs.androidx.splashscreen)

    implementation(libs.bundles.glance)
    // Media dependencies (common)
    implementation(libs.bundles.media)
    // Cast support (full variant only)
    "fullImplementation"(libs.androidx.media3.cast)

    implementation(libs.bundles.preferences)

    testImplementation(libs.junit.jupiter.api)
    testImplementation(libs.kotest.assertions)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.turbine)
    testRuntimeOnly(libs.bundles.junit.runtime)

    // For detecting memory leaks; see https://square.github.io/leakcanary/
    // "debugImplementation"("com.squareup.leakcanary:leakcanary-android:2.2")
}

private fun Project.libs(): VersionCatalog = extensions
    .getByType<VersionCatalogsExtension>()
    .named("libs")

private fun Project.libsVersionFor(alias: String): String = libs().findVersion(alias).get().requiredVersion
