pluginManagement {
	repositories {
		maven {
			name = "Fabric"
			url = uri("https://maven.fabricmc.net/")
		}
		mavenCentral()
		gradlePluginPortal()
	}

	plugins {
		id("fabric-loom") version providers.gradleProperty("loom_version")
	}
}

rootProject.name = "universal-config"

if (gradle.parent == null) {
	listOf("universal-window", "ModernUI-MC")
		.filter { file("../$it/gradle.properties").exists() }
		.forEach { includeBuild("../$it") }
}
