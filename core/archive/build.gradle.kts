plugins {
    id("mihon.library")
    kotlin("android")
    kotlin("plugin.serialization")
}

android {
    namespace = "mihon.core.archive"
}

dependencies {
    testImplementation(libs.bundles.test)
    implementation(libs.jsoup)
    implementation(libs.libarchive)
    implementation(libs.unifile)
}
