// Módulo compartido: simulador, tipos y recetas.
// Se compila para el servidor (JVM) y para la web (JavaScript con tipos TypeScript).
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)

    jvm()

    js {
        // La web usa la versión de navegador.
        browser {
            // Los tests de JS se pasan en Node (abajo), así no hace falta un Chrome sin ventana.
            testTask { enabled = false }
        }
        // Solo para pasar los tests de JS.
        nodejs()
        binaries.library()
        generateTypeScriptDefinitions()
    }

    sourceSets {
        commonMain.dependencies {
            // api: el servidor también serializa los tipos del simulador.
            api(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
