import org.gradle.api.GradleException

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// --- Helpers de firma ---
// Se leen de variables de entorno, con dos esquemas posibles de nombres
// para que funcione tanto con los nombres del workflow (KEYSTORE_*)
// como con los antiguos nombres de este archivo (ZEUS_*).
fun env(vararg names: String): String? {
    for (name in names) {
        val v = System.getenv(name)
        if (!v.isNullOrBlank()) return v
    }
    return null
}

val releaseKeystorePath = env("KEYSTORE_FILE", "ZEUS_KEYSTORE_FILE")
val releaseKeystoreFile = rootProject.file(releaseKeystorePath ?: "zeus-tv-release.jks")
val releaseKeystoreExists = releaseKeystoreFile.exists()

android {
    namespace = "com.zeus.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.zeus.tv"
        minSdk = 24
        targetSdk = 34
        versionCode = 6
        versionName = "1.3"

        vectorDrawables {
            useSupportLibrary = true
        }

        // Room schema export location
        javaCompileOptions {
            annotationProcessorOptions {
                arguments["room.schemaLocation"] = "$projectDir/schemas"
            }
        }
    }

    signingConfigs {
        create("release") {
            if (releaseKeystoreExists) {
                storeFile = releaseKeystoreFile
                storePassword = env("KEYSTORE_PASSWORD", "ZEUS_STORE_PASSWORD")
                keyAlias = env("KEY_ALIAS", "ZEUS_KEY_ALIAS")
                keyPassword = env("KEY_PASSWORD", "ZEUS_KEY_PASSWORD")
            }
        }
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,TTL}"
        }
    }

    buildTypes {
        release {
            // Aplicar siempre el signingConfig de release. Si el keystore no existe
            // (p.ej. build local sin credenciales), el APK saldrá sin firmar; pero si
            // estamos en CI, fallamos con un error explícito en lugar de publicar
            // silenciosamente un APK inválido.
            if (releaseKeystoreExists) {
                signingConfig = signingConfigs.getByName("release")
            } else if (System.getenv("CI") == "true") {
                throw GradleException(
                    "Release signing is not configured in CI. " +
                        "Keystore not found at: ${releaseKeystoreFile.absolutePath}. " +
                        "Verifica que el secret KEYSTORE_BASE64 esté bien configurado " +
                        "y que el step 'Decode keystore' del workflow haya creado el archivo."
                )
            }

            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

dependencies {
    // Compose BOM manages all Compose library versions
    implementation(platform(libs.androidx.compose.bom))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    // TV Material
    implementation(libs.androidx.tv.foundation)
    implementation(libs.androidx.tv.material)

    // Media3 ExoPlayer for IPTV streaming
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.hls)
    implementation(libs.androidx.media3.dash)

    // Room Database
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // DataStore for Preferences
    implementation(libs.androidx.datastore.preferences)

    // Coil for Image loading
    implementation(libs.coil.compose)

    // Kotlinx
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    // OkHttp
    implementation(libs.squareup.okhttp)

    // Testing
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
