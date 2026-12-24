plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

// Some tests read files Gradle isn't told about (the website's fixtures, the server's code, the iPhone project): a
// result from the build cache could then hide a failure. So tests always run where nothing was built before.
allprojects {
    tasks.withType<AbstractTestTask>().configureEach {
        outputs.doNotCacheIf("tests read files that aren't declared as inputs") { true }
    }
}
