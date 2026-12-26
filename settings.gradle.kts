plugins {
	// Lets Gradle download the exact JDK the toolchain asks for (Java 25 LTS)
	id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "vigil"
