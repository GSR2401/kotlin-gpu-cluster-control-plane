plugins {
    kotlin("jvm") version "2.4.0"
    application
}

group = "com.shreyas"
version = "1.0.0"

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass.set("com.shreyas.gpucontrol.MainKt")
}

tasks.test {
    useJUnitPlatform()
}
