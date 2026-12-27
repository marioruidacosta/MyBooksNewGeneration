import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Secrets live in the untracked local.properties, e.g. GOOGLE_BOOKS_API_KEY=AIza...
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "com.mcosta.mybooks"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.mcosta.mybooks.ng"
        minSdk = 26
        targetSdk = 37
        versionCode = 6
        versionName = "2.3"

        // From local.properties, or the environment in CI.
        fun secret(name: String) = (localProperties.getProperty(name) ?: System.getenv(name) ?: "").trim()
        val googleBooksKey = secret("GOOGLE_BOOKS_API_KEY")
        buildConfigField("String", "GOOGLE_BOOKS_API_KEY", "\"$googleBooksKey\"")
        for (name in listOf("SUPABASE_URL", "SUPABASE_ANON_KEY")) {
            buildConfigField("String", name, "\"${secret(name)}\"")
        }
    }

    // The upload key for Google Play: from local.properties, or the environment in CI. Without it the release
    // build is unsigned (it still builds, it just can't be uploaded).
    val signing = listOf("RELEASE_STORE_FILE", "RELEASE_STORE_PASSWORD", "RELEASE_KEY_ALIAS", "RELEASE_KEY_PASSWORD")
        .associateWith { (localProperties.getProperty(it) ?: System.getenv(it))?.trim()?.takeIf { v -> v.isNotEmpty() } }
    val release = if (signing.values.all { it != null }) {
        signingConfigs.create("release") {
            storeFile = file(signing.getValue("RELEASE_STORE_FILE")!!)
            storePassword = signing.getValue("RELEASE_STORE_PASSWORD")
            keyAlias = signing.getValue("RELEASE_KEY_ALIAS")
            keyPassword = signing.getValue("RELEASE_KEY_PASSWORD")
        }
    } else {
        null
    }
    // An uploadable build without the server settings would be an app nobody can sign in to (sign-in is required).
    // Unsigned release builds (pull requests without the secrets) still build.
    val serverSettings = listOf("SUPABASE_URL", "SUPABASE_ANON_KEY")
        .all { !(localProperties.getProperty(it) ?: System.getenv(it)).isNullOrBlank() }
    if (release != null && !serverSettings) {
        tasks.matching { it.name == "preReleaseBuild" }.configureEach {
            doFirst { throw GradleException("SUPABASE_URL and SUPABASE_ANON_KEY must be set for a release build") }
        }
    }

    // Published as "Libravio". Debug builds are "Libravio NG", so a phone with both (a Play install and one from this
    // computer) can tell them apart.
    buildTypes {
        debug {
            resValue("string", "app_name", "Libravio NG")
        }
        release {
            // Leaves out the code and resources nothing uses, and optimises the rest (R8).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = release
            resValue("string", "app_name", "Libravio")
        }
        // The release build as a second app, "Libravio Test", to try on a phone beside the real one: what R8 breaks shows
        // only there. Signed with this computer's debug key; never published.
        create("trial") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            applicationIdSuffix = ".trial"
            signingConfig = signingConfigs.getByName("debug")
            resValue("string", "app_name", "Libravio Test")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // The reader (Readium) needs Java 8+ APIs desugared on older Androids.
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.isReturnDefaultValues = true
        unitTests.all { test ->
            // Robolectric downloads its Android runtime jars itself; on Windows trust the OS
            // certificate store so TLS-inspecting networks work.
            if (System.getProperty("os.name").startsWith("Windows")) {
                test.systemProperty("javax.net.ssl.trustStoreType", "Windows-ROOT")
            }
        }
    }
}

// Brainshelf's Bridge word lists come straight from tools/brainshelf/data, never copied into the source tree.
abstract class CopyBrainshelfWords : DefaultTask() {
    @get:InputFiles
    abstract val sources: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val out = outputDir.get().asFile
        out.deleteRecursively()
        val dir = out.resolve("brainshelf").apply { mkdirs() }
        sources.files.forEach {
            if (!it.isFile) throw GradleException("Missing word list: ${it.absolutePath}")
            it.copyTo(dir.resolve(it.name))
        }
    }
}

val copyBrainshelfWords = tasks.register<CopyBrainshelfWords>("copyBrainshelfWords") {
    sources.from(rootProject.file("tools/brainshelf/data/bridge/words.txt"), rootProject.file("tools/brainshelf/data/common-words.txt"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(copyBrainshelfWords, CopyBrainshelfWords::outputDir)
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":androidReader"))
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(libs.androidx.core.ktx)
    implementation(libs.work.runtime)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    // Screen tests: the main screens drawn by Robolectric and saved as images (build/screenshots).
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.okio)
    testImplementation(libs.coil.compose)
    testImplementation(libs.kotlinx.datetime)
    testImplementation(libs.room.runtime)
    // Whole-app and screen tests answer their requests offline (library switch, news, sign-in, screenshots).
    testImplementation(libs.ktor.client.mock)
    // Whole-app tests that start on the library active at the last launch (the app's settings).
    testImplementation(libs.multiplatform.settings)
    // Tests that build a small NavHost (the shared cover transition), with the navigation the app already uses.
    testImplementation(libs.jb.navigation.compose)
    // Brainshelf's view-model tests run their timers on a test dispatcher.
    testImplementation(libs.kotlinx.coroutines.test)
    debugImplementation(libs.compose.ui.test.manifest)
}
