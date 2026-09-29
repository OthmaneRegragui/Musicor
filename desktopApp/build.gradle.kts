import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":shared"))

    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutinesSwing)
    implementation(libs.dbus.java.core)
    implementation(libs.dbus.java.unixsocket)

    implementation(libs.compose.uiToolingPreview)
}

compose.desktop {
    application {
        mainClass = "com.regtho.musicor.MainKt"

        nativeDistributions {
            // Package only the formats supported by the build OS. Each CI job
            // builds on its native runner (Linux -> AppImage/deb, Windows -> exe).
            val osName = System.getProperty("os.name").lowercase()
            targetFormats(
                *when {
                    osName.contains("windows") -> listOf(TargetFormat.Exe)
                    osName.contains("mac") -> listOf(TargetFormat.Dmg)
                    // packageAppImage produces the portable app-image directory,
                    // which build-all.sh / CI archive into a tar.gz.
                    else -> listOf(TargetFormat.Deb, TargetFormat.AppImage)
                }.toTypedArray(),
            )
            packageName = "com.regtho.musicor"
            // Stamped from the release tag by the workflow; keep the default
            // and currentAppVersion() in Update.jvm.kt in step with it.
            packageVersion = (project.findProperty("appVersionName") as String?) ?: "1.0.2"

            // dbus-java references com.sun.security.auth.module.UnixSystem from
            // the jdk.security.auth module, which the default trimmed runtime
            // image omits; without it MPRIS crashes on startup.
            includeAllModules = true
        }
    }
}