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
		namespace = "com.darkrockstudios.texteditor.spellcheck"
		compileSdk {
			version = release(libs.versions.android.compileSdk.get().toInt()) {
				minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
			}
		}
		minSdk = libs.versions.android.minSdk.get().toInt()

		compilerOptions {
			jvmTarget.set(JvmTarget.fromTarget(libs.versions.jvm.get()))
		}
	}
	@OptIn(ExperimentalWasmDsl::class)
	wasmJs {
		outputModuleName = "ComposeTextEditorSpellCheck"
		browser {
			commonWebpackConfig {
				outputFileName = "composeTextEditorSpellCheckLibrary.js"
			}
		}
		binaries.library()
	}

	iosArm64()
	iosSimulatorArm64()

	sourceSets {
		val commonMain = getByName("commonMain") {
			dependencies {
				api(projects.composeTextEditor)

				implementation(compose.runtime)
				implementation(compose.foundation)
				implementation(compose.material3)
				implementation(compose.materialIconsExtended)
				implementation(compose.ui)
				implementation(compose.components.resources)
				implementation(compose.components.uiToolingPreview)
				implementation(libs.androidx.lifecycle.viewmodel)
				implementation(libs.androidx.lifecycle.runtime.compose)
			}
		}

		// SymSpell implementation (used by wasmJs, desktop, and android)
		val symSpellMain = create("symSpellMain") {
			dependsOn(commonMain)
			dependencies {
				implementation(libs.symspellkt)
			}
		}
		// Native/Platform spell checker implementation (desktop + android)
		val platformSpellMain = create("platformSpellMain") {
			dependsOn(commonMain)
			dependencies {
				implementation(libs.platform.spellchecker)
			}
		}

		named("desktopMain") {
			dependsOn(symSpellMain)
			dependsOn(platformSpellMain)
			dependencies {
				implementation(compose.desktop.common)
				implementation(libs.kotlinx.coroutines.swing)
			}
		}
		named("androidMain") {
			dependsOn(symSpellMain)
			dependsOn(platformSpellMain)
		}
		named("desktopTest") {
			kotlin.srcDir(rootDir.resolve("testUtils/countingMeasurer"))
			kotlin.srcDir(rootDir.resolve("testUtils/uiTest"))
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

				implementation(libs.symspellkt)
				implementation(libs.platform.spellchecker)
				// The decoration coexistence test runs find beside spell check.
				implementation(projects.composeTextEditorFind)
			}
		}
		named("wasmJsMain") {
			dependsOn(symSpellMain)
		}
		// iOS uses both SymSpell and platform spell checker (like Desktop and Android)
		named("iosMain") {
			dependsOn(symSpellMain)
			dependsOn(platformSpellMain)
		}
	}
}

// There are no wasmJs tests; this Compose check trips on the Skiko that main pulls in.
tasks.matching { it.name == "checkComposeUiTestConfigurationForWasmJs" }.configureEach { enabled = false }

dokka {
	moduleName.set("Spell Check")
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
	coordinates(artifactId = "composetexteditor-spellcheck")
	publishToMavenCentral(automaticRelease = true)
	signAllPublications()

	pom {
		name.set("Compose Text Editor Spell Check")
		description.set("Spell checking addon for Compose Text Editor.")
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