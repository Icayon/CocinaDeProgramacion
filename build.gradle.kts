// Los plugins se declaran aquí una sola vez y cada módulo aplica los que necesita.
plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

allprojects {
    group = "cocina"
    version = "0.1.0"
}
