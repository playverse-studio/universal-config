import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
	id("fabric-loom")
	`maven-publish`
	id("org.jetbrains.kotlin.jvm") version "2.2.20"
}

version = providers.gradleProperty("mod_version").get()
group = providers.gradleProperty("maven_group").get()

base {
	archivesName = providers.gradleProperty("archives_base_name")
}

loom {
	splitEnvironmentSourceSets()

	mods {
		register("universal_config") {
			sourceSet(sourceSets.main.get())
			sourceSet(sourceSets.getByName("client"))
		}
	}
}

// Without the sibling checkout, as on JitPack, use the published mods.
val isLocal = gradle.parent != null || gradle.includedBuilds.any { it.name == "universal-window" }

repositories {
	mavenCentral()
	maven("https://jitpack.io") {
		content { includeGroup("com.github.playverse-studio") }
	}
	maven("https://maven.izzel.io/releases/") {
		content { includeGroup("icyllis.modernui") }
	}
}

dependencies {
	minecraft("com.mojang:minecraft:${providers.gradleProperty("minecraft_version").get()}")
	mappings(loom.officialMojangMappings())

	modImplementation("net.fabricmc:fabric-loader:${providers.gradleProperty("loader_version").get()}")
	modImplementation("net.fabricmc.fabric-api:fabric-api:${providers.gradleProperty("fabric_api_version").get()}")
	modImplementation("net.fabricmc:fabric-language-kotlin:${providers.gradleProperty("fabric_kotlin_version").get()}")

	if (isLocal) {
		"clientCompileOnly"("io.github.playverse:universal-window") {
			targetConfiguration = "namedElements"
			isTransitive = false
		}
		"clientCompileOnly"("icyllis.modernui:ModernUI-Fabric") {
			targetConfiguration = "namedElements"
			isTransitive = false
		}
	} else {
		"modClientCompileOnly"("com.github.playverse-studio:universal-window:${providers.gradleProperty("universal_window_version").get()}") { isTransitive = false }
		"modClientCompileOnly"("icyllis.modernui:ModernUI-Fabric:${providers.gradleProperty("modernui_version").get()}") { isTransitive = false }
	}
	"clientCompileOnly"("dev.icyllis:modernui-core:${providers.gradleProperty("modernui_core_version").get()}") {
		exclude("org.slf4j")
		exclude("com.ibm.icu")
		exclude("it.unimi.dsi")
	}
}

tasks.processResources {
	val modVersion = project.version

	inputs.property("version", modVersion)

	filesMatching("fabric.mod.json") {
		expand("version" to modVersion)
	}
}

tasks.withType<JavaCompile>().configureEach {
	options.release = 21
}

kotlin {
	compilerOptions {
		jvmTarget = JvmTarget.JVM_21
	}
}

// Lets the client use what is internal in main.
tasks.named<KotlinCompile>("compileClientKotlin") {
	friendPaths.from(sourceSets.main.get().output.classesDirs)
}

java {
	withSourcesJar()

	sourceCompatibility = JavaVersion.VERSION_21
	targetCompatibility = JavaVersion.VERSION_21
}

tasks.jar {
	val projectName = project.name
	inputs.property("projectName", projectName)

	from("LICENSE") {
		rename { "${it}_$projectName" }
	}
}

publishing {
	publications {
		register<MavenPublication>("mavenJava") {
			from(components["java"])
		}
	}
}
