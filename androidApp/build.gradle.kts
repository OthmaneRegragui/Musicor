import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
}

android {
    namespace = "com.regtho.musicor"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.regtho.musicor"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        // Overridden by the release workflow so the published APK always
        // matches its tag: the in-app updater compares the installed version
        // against the release tag, and Android refuses to install a package
        // with a lower versionCode than the one it replaces.
        versionCode = (project.findProperty("appVersionCode") as String?)?.toIntOrNull() ?: 10101
        versionName = (project.findProperty("appVersionName") as String?) ?: "1.1.1"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Sign the release APK so it is installable and updates can
            // replace previous releases. Prefer a private keystore from
            // keystore.properties (or CI secrets); otherwise use the bundled
            // release key so builds stay updatable out of the box. The bundled
            // key is public in this repository - use your own for stores.
            val props = Properties()
            val propsFile = rootProject.file("keystore.properties")
            if (propsFile.exists()) {
                propsFile.inputStream().use(props::load)
            }
            val store = props.getProperty("storeFile")
                ?.let { rootProject.file(it) }
                ?.takeIf { it.exists() }
                ?: rootProject.file("androidApp/musicor-release.jks").takeIf { it.exists() }
            if (store != null) {
                signingConfig = signingConfigs.create("release") {
                    storeFile = store
                    storePassword = props.getProperty("storePassword") ?: "musicor-release"
                    keyAlias = props.getProperty("keyAlias") ?: "musicor"
                    keyPassword = props.getProperty("keyPassword") ?: "musicor-release"
                }
            } else {
                signingConfig = signingConfigs.getByName("debug")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}