import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
	alias(libs.plugins.android.kmp.library)
	alias(libs.plugins.mavenPublish)
	alias(libs.plugins.dokka)
}

kotlin {
    jvmToolchain(libs.versions.jvm.get().toInt())
    applyDefaultHierarchyTemplate()
    jvm("desktop")
	androidLibrary {
		namespace = "com.darkrockstudios.texteditor"
		compileSdk {
			version = release(libs.versions.android.compileSdk.get().toInt()) {
				minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
			}
		}
		minSdk = libs.versions.android.minSdk.get().toInt()

		compilerOptions {
			jvmTarget.set(JvmTarget.fromTarget(libs.versions.jvm.get()))
        }

		withHostTestBuilder {}
    }
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
	    outputModuleName = "ComposeTextEditor"
        browser {
            commonWebpackConfig {
	            outputFileName = "ComposeTextEditor.js"
            }
        }
        binaries.library()
    }

	iosArm64()
	iosSimulatorArm64()
	macosArm64()
	linuxX64()

    sourceSets {
        val commonMain = getByName("commonMain") {
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation(compose.ui)
                implementation(libs.ksoup)
            }
        }

        // Desktop, iOS, native macOS and Linux, and wasm share Compose's skiko text input API
        // (PlatformTextInputMethodRequest is the same interface on all of them).
        val skikoMain = create("skikoMain") {
            dependsOn(commonMain)
            dependencies {
                // Named for native Linux, as the root build's composeTransitives are.
                implementation(libs.skiko)
            }
        }

        named("androidMain") {
            dependencies {
                // AccessibilityDelegateCompat, which Compose already brings at runtime.
                implementation(libs.androidx.core)
            }
        }

        named("desktopMain") {
            dependsOn(skikoMain)
            dependencies {
                implementation(compose.desktop.common)
                implementation(libs.kotlinx.coroutines.swing)
            }
        }

        // iOS, native macOS and Linux: the no-ops they share.
        named("nativeMain") {
            dependsOn(skikoMain)
        }

        named("wasmJsMain") {
            dependsOn(skikoMain)
        }

        // Runs on the simulator, for what only the platform can answer (UIPasteboard).
        named("iosTest") {
            dependencies {
                implementation(libs.jetbrains.kotlin.test)
                implementation(libs.kotlinx.coroutines.test)
            }
        }

        // What only AppKit can answer: NSPasteboard, the input methods, a real window.
        named("macosTest") {
            dependencies {
                implementation(libs.jetbrains.kotlin.test)
            }
        }

        named("linuxTest") {
            dependencies {
                implementation(libs.jetbrains.kotlin.test)
                implementation(libs.kotlinx.coroutines.test)
            }
        }

        named("androidHostTest") {
            dependencies {
                implementation(libs.jetbrains.kotlin.test)
                implementation(libs.jetbrains.kotlin.test.junit)
                implementation(libs.mockk)
                implementation(libs.kotlinx.coroutines.test)
            }
        }

        named("desktopTest") {
            kotlin.srcDir(rootDir.resolve("testUtils/countingMeasurer"))
            kotlin.srcDir(rootDir.resolve("testUtils/blockLines"))
            kotlin.srcDir(rootDir.resolve("testUtils/stateFuzz"))
            kotlin.srcDir(rootDir.resolve("testUtils/uiTest"))
            kotlin.srcDir(rootDir.resolve("testUtils/uiFuzz"))
            kotlin.srcDir(rootDir.resolve("testUtils/testFont/kotlin"))
            resources.srcDir(rootDir.resolve("testUtils/testFont/resources"))
            dependencies {
                implementation(libs.jetbrains.kotlin.test)
                implementation(libs.jetbrains.kotlin.test.junit)
                implementation(libs.mockk)
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.kotlinx.coroutines.test.jvm)
                @OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)
                implementation(compose.uiTest)
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

// There are no wasmJs tests; this Compose check trips on the Skiko that main pulls in.
tasks.matching { it.name == "checkComposeUiTestConfigurationForWasmJs" }.configureEach { enabled = false }

// Golden screenshots (docs/TESTING.md); -PupdateGoldens rewrites them.
class GoldenScreenshotArguments(
	@get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) val goldens: File,
	@get:Internal val failures: File,
	@get:Input val update: Boolean,
) : CommandLineArgumentProvider {
	override fun asArguments() = listOf(
		"-Dgoldens.dir=${goldens.absolutePath}",
		"-Dgoldens.failures=${failures.absolutePath}",
		"-Dgoldens.update=$update",
	)
}

tasks.withType<Test>().matching { it.name == "desktopTest" }.configureEach {
	val failures = layout.buildDirectory.dir("golden-failures").get().asFile
	jvmArgumentProviders += GoldenScreenshotArguments(
		goldens = layout.projectDirectory.dir("src/desktopTest/goldens").asFile,
		failures = failures,
		update = providers.gradleProperty("updateGoldens").map { it != "false" }.getOrElse(false),
	)
	doFirst { failures.deleteRecursively() }
}

// The window the nightly real-input job types into (testUtils/osInput/drive.sh).
tasks.register<JavaExec>("runOsInputProbe") {
	description = "Opens a focused editor that writes its text to the directory given in --args."
	group = "verification"
	val test = kotlin.targets.getByName("desktop").compilations.getByName("test")
	classpath = files(test.output.allOutputs, test.runtimeDependencyFiles)
	mainClass.set("osinput.OsInputProbeKt")
}

dokka {
	moduleName.set("Editor")
	dokkaSourceSets.configureEach {
		includes.from("Module.md")
		sourceLink {
			localDirectory.set(rootDir)
			remoteUrl("https://github.com/Darkrock-Studios/ComposeTextEditor/blob/main")
			remoteLineSuffix.set("#L")
		}
	}
}

group = "com.darkrockstudios"
version = providers.gradleProperty("library.version").getOrElse("0.0.0-SNAPSHOT")

mavenPublishing {
	coordinates(artifactId = "composetexteditor")
	publishToMavenCentral(automaticRelease = true)
	signAllPublications()

	pom {
		name.set("Compose Text Editor")
		description.set("A Kotlin Multiplatform Text Editor.")
		url.set("https://github.com/Darkrock-Studios/ComposeTextEditor")

		licenses {
			license {
				name.set("MIT")
				url.set("https://opensource.org/licenses/MIT")
			}
		}
		issueManagement {
			system.set("Github")
			url.set("https://github.com/Darkrock-Studios/ComposeTextEditor/issues")
		}
		scm {
			connection.set("scm:git:git://github.com/Darkrock-Studios/ComposeTextEditor.git")
			developerConnection.set("scm:git:ssh://github.com/Darkrock-Studios/ComposeTextEditor.git")
			url.set("https://github.com/Darkrock-Studios/ComposeTextEditor")
		}
		developers {
			developer {
				name.set("Adam Brown")
				id.set("Wavesonics")
				email.set("adamwbrown@gmail.com")
			}
		}
	}
}