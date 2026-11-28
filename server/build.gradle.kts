plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass.set("cocina.server.ApplicationKt")
}

dependencies {
    implementation(project(":shared"))

    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.ktor.server.cors)
    implementation(libs.ktor.server.call.logging)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.auth.jwt)
    implementation(libs.bcrypt)
    implementation(libs.google.genai) // tutor: pistas con Gemini
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.exposed.core)
    implementation(libs.exposed.jdbc)
    implementation(libs.exposed.json) // columnas jsonb (programa y traza de los intentos)
    implementation(libs.exposed.java.time) // columnas creado_en (último intento fallido)
    implementation(libs.hikari)
    implementation(libs.postgresql)
    implementation(libs.flyway.core)
    implementation(libs.flyway.postgresql)

    implementation(libs.dotenv.kotlin)
    implementation(libs.logback.classic)

    testImplementation(kotlin("test"))
    testImplementation(libs.ktor.server.test.host)
}

tasks.test {
    useJUnitPlatform()
    // Los tests comprueban las recetas reales de levels/.
    systemProperty("cocina.nivelesDir", rootDir.resolve("levels").absolutePath)
    inputs.dir(rootDir.resolve("levels"))
}

// El .env vive en la raíz del repositorio: el servidor se ejecuta desde ahí.
tasks.named<JavaExec>("run") {
    workingDir = rootDir
}

// Antes de presentar: borra la actividad (nunca los usuarios) y vuelve a cargar los datos de demo.
// Necesita LOGIN_PRUEBA_ACTIVO=true y DATOS_DEMO=true. Ver docs/DEMO.md.
tasks.register<JavaExec>("recargarDemo") {
    group = "demo"
    description = "Borra intentos, fallos, pistas, estudios e instrucciones y vuelve a cargar los datos de demo."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("cocina.server.demo.RecargarDemoKt")
    workingDir = rootDir
}
