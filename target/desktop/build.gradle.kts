import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
    alias(libs.plugins.jetbrainsCompose)
    alias(libs.plugins.compose.compiler)
}

dependencies {
    implementation(libs.jnativehook)
    implementation(libs.kotlinx.serialization)

    implementation(compose.desktop.currentOs)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.material)
    implementation(libs.viewModel)

    implementation(projects.core.common)
    implementation(projects.core.native)
    implementation(projects.core.updater)
    implementation(projects.core.designSystem)

    testImplementation(kotlin("test"))
}

sourceSets {
    main {
        java {
            srcDir("src/main/kotlin")
        }
    }
    test {
        java {
            srcDir("src/test/kotlin")
        }
    }
}

// ---------------------------------------------------------------------------
// Hardware monitor bundling
//
// The monitor is published self-contained (no machine-wide .NET runtime is
// required) and copied into app/resources/monitor, which is where AppPaths
// looks for it in a packaged build. The original build copied it after the
// app image had already been created, so the shipped app never contained the
// monitor at all.
// ---------------------------------------------------------------------------
val monitorPublishDir = layout.buildDirectory.dir("monitor-publish")
val appResourcesDir = layout.buildDirectory.dir("app-resources")

val publishMonitor = tasks.register<Exec>("publishMonitor") {
    group = "distribution"
    description = "Publishes the self-contained hardware monitor for win-x64."

    workingDir(rootProject.file("HardwareMonitor"))
    commandLine(
        "dotnet", "publish", "HardwareMonitor/HardwareMonitor.csproj",
        "-c", "Release",
        "-r", "win-x64",
        "--self-contained", "true",
        "-o", monitorPublishDir.get().asFile.absolutePath,
        "--nologo"
    )

    environment("DOTNET_CLI_TELEMETRY_OPTOUT", "1")
    environment("DOTNET_NOLOGO", "1")
    environment("DOTNET_SKIP_FIRST_TIME_EXPERIENCE", "1")

    outputs.dir(monitorPublishDir)

    // Gradle cannot see inside the dotnet project by default, so a C# edit
    // used to leave publishMonitor "UP-TO-DATE" and ship the old monitor.
    inputs.files(
        fileTree(rootProject.file("HardwareMonitor")) {
            include("**/*.cs", "**/*.csproj", "**/*.json")
            exclude("**/bin/**", "**/obj/**")
        },
        rootProject.file("presentmon/ignored-processes.txt"),
    )
}

val prepareMonitorResources = tasks.register<Sync>("prepareMonitorResources") {
    group = "distribution"
    description = "Places the published monitor under app/resources/monitor."

    dependsOn(publishMonitor)
    from(monitorPublishDir) {
        into("monitor")
    }
    // Compose's prepareAppResources merges appResourcesRootDir/common,
    // appResourcesRootDir/<os> and appResourcesRootDir/<target>.
    into(appResourcesDir.map { it.dir("common") })
}

compose.desktop {
    application {
        mainClass = "app.cleanmeter.target.desktop.DesktopMainKt"

        buildTypes.release.proguard {
            version.set("7.5.0")
        }

        nativeDistributions {
            val projectVersion: String by project

            targetFormats(TargetFormat.Exe)

            packageName = "cleanmeterfork"
            packageVersion = projectVersion
            description = "Offline hardware monitor (CleanMeter fork)"
            vendor = "CleanMeter Fork"
            copyright = "GPL-3.0 - based on CleanMeter by Danil0v3s"
            licenseFile.set(rootProject.file("LICENSE"))

            appResourcesRootDir.set(appResourcesDir)

            includeAllModules = true

            windows {
                iconFile.set(project.file("src/main/resources/imgs/favicon.ico"))
                // A per-user install does not need administrator rights. The UI
                // asks for elevation only when it launches the monitor.
                perUserInstall = true
                menuGroup = "CleanMeter Fork"
                dirChooser = true
                shortcut = true
            }
        }
    }
}

afterEvaluate {
    // Compose registers its own prepareAppResources task that snapshots
    // appResourcesRootDir. Make sure the monitor is already in that directory
    // before it runs, otherwise the app image ships an empty resources folder.
    tasks.matching { it.name == "prepareAppResources" }.configureEach {
        dependsOn(prepareMonitorResources)
    }

    tasks.matching { it.name in setOf("createDistributable", "runDistributable", "packageExe", "packageDistributionForCurrentOS") }
        .configureEach {
            dependsOn(prepareMonitorResources)
        }
}
