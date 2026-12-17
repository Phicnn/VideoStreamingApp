import java.util.Properties
import org.gradle.api.tasks.testing.Test

val pinnedRealTlsTestClassName = "com.beswatch.app.data.web.PinnedRealTlsTest"

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}

val localSecrets = Properties().apply {
    val propertiesFile = rootProject.file("local.properties")
    if (propertiesFile.isFile) propertiesFile.inputStream().use { load(it) }
}
// Escape Java source literals without logging or interpolating credential contents into build scripts.
fun javaStringLiteral(value: String): String = buildString {
    append('"')
    value.forEach { character ->
        when (character) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (character.code < 32 || character.code > 126) {
                append("\\u").append(character.code.toString(16).padStart(4, '0'))
            } else append(character)
        }
    }
    append('"')
}

android {
    namespace = "com.beswatch.app"
    compileSdk = 34

    defaultConfig {
        // Keep the installed identity and its data directory stable across the BESWatch rename.
        applicationId = "com.yourname.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "com.beswatch.app.c7.C7MyListErrorInstrumentation"
        buildConfigField("String", "TMDB_READ_ACCESS_TOKEN", javaStringLiteral(localSecrets.getProperty("TMDB_READ_ACCESS_TOKEN", "").trim()))
        buildConfigField("String", "TMDB_API_KEY", javaStringLiteral(localSecrets.getProperty("TMDB_API_KEY", "").trim()))
    }

    buildTypes {
        debug {
            buildConfigField("boolean", "WYZIE_LOCAL_SUBTITLES", (localSecrets.getProperty("WYZIE_LOCAL_SUBTITLES") == "true").toString())
            // DEBUG-only controlled generic analysis host; release must not contain/enable it.
            buildConfigField("String", "GENERIC_ANALYSIS_DEBUG_HOST", javaStringLiteral("example.com"))
        }
        release {
            buildConfigField("boolean", "WYZIE_LOCAL_SUBTITLES", "false")
            buildConfigField("String", "GENERIC_ANALYSIS_DEBUG_HOST", "null")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            // Local real-TLS fixture: JSSE in a mixed Robolectric test JVM needs java.net internals
            // opened to unnamed modules; test-only JVM flag, no app/runtime impact.
            test.jvmArgs("--add-opens=java.base/java.net=ALL-UNNAMED")
            // The real-TLS class is isolated in its own JVM (:app:pinnedRealTlsTest); mixed
            // Robolectric runs fail with SSLSessionImpl class-initialization errors.
            test.filter.excludeTestsMatching(pinnedRealTlsTestClassName)
            // Scoped socket/TLS tests use real JSSE; keep them out of Robolectric's mutated JVM.
            test.forkEvery = 1
        }
    }
}

// androidTest may exercise the production transport, whose seams are intentionally `internal`.
// A friend path grants the Kotlin `internal` modifier visibility to the androidTest compilation
// unit only, without changing production visibility, publishing a symbol or shipping a seam in
// the application APK. This toolchain (AGP 8.2.2 / Kotlin 1.9.22) also supplies an automatic
// friend path for the androidTest compilation; the explicit grant is kept so the test-only
// access never depends on that plugin default. Debug-only: the executed device gate builds
// debug androidTest.
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    if (name == "compileDebugAndroidTestKotlin") {
        val mainKotlinClasses = layout.buildDirectory.dir("tmp/kotlin-classes/debug").get().asFile
        kotlinOptions.freeCompilerArgs += listOf(
            "-Xfriend-paths=${mainKotlinClasses.absolutePath.replace('\\', '/')}",
        )
    }
}

// The real-TLS fixture is a mandatory separate gate: the normal unit-test entry point runs it
// too, but in its own JVM and with separate XML output (no mixed Robolectric JVM).
tasks.configureEach {
    if (name == "testDebugUnitTest") {
        dependsOn("pinnedRealTlsTest")
    }
}

tasks.register<Test>("pinnedRealTlsTest") {
    group = "verification"
    description = "Local real-TLS fixture test in an isolated JVM (one class, no Robolectric)."
    useJUnit()
    forkEvery = 1
    jvmArgs("--add-opens=java.base/java.net=ALL-UNNAMED")
    outputs.upToDateWhen { false }
    filter {
        includeTestsMatching(pinnedRealTlsTestClassName)
    }
    testClassesDirs = files(
        layout.buildDirectory.dir("tmp/kotlin-classes/debugUnitTest"),
        layout.buildDirectory.dir("intermediates/javac/debugUnitTest/classes"),
    )
    classpath = files(
        configurations.named("debugUnitTestRuntimeClasspath"),
        layout.buildDirectory.dir("tmp/kotlin-classes/debugUnitTest"),
        layout.buildDirectory.dir("intermediates/javac/debugUnitTest/classes"),
        layout.buildDirectory.dir("intermediates/java_res/debugUnitTest/out"),
    )
    dependsOn(
        "compileDebugUnitTestKotlin",
        "compileDebugUnitTestJavaWithJavac",
        "processDebugUnitTestJavaRes",
        "packageDebugUnitTestForUnitTest",
    )
    reports.junitXml.required.set(true)
    reports.junitXml.outputLocation.set(layout.buildDirectory.dir("test-results/pinnedRealTlsTest"))
    reports.html.required.set(false)
    doLast {
        val resultDir = layout.buildDirectory.dir("test-results/pinnedRealTlsTest").get().asFile
        val xmlFiles = resultDir.listFiles { file -> file.isFile && file.name.endsWith(".xml") }
            ?.toList()
            .orEmpty()
        val xml = xmlFiles.joinToString("\n") { it.readText() }
        fun attr(name: String): Int {
            val match = Regex("$name=\"(\\d+)\"").find(xml) ?: return -1
            return match.groupValues[1].toInt()
        }
        val tests = attr("tests")
        val skipped = attr("skipped")
        val failures = attr("failures")
        val errors = attr("errors")
        if (tests != 1 || skipped != 0 || failures != 0 || errors != 0) {
            throw GradleException(
                "pinnedRealTlsTest guard failed: tests=$tests skipped=$skipped " +
                    "failures=$failures errors=$errors",
            )
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.2")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.recyclerview:recyclerview:1.3.0")

    // Media3 / ExoPlayer
    val media3Version = "1.2.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")

    // Jsoup
    implementation("org.jsoup:jsoup:1.17.2")
    // Isolated scoped playback only; legacy HttpURLConnection paths remain unchanged.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Room
    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.12.2")

    // On-device instrumentation: JUnit4 + the AndroidJUnitRunner base class for the existing C7
    // entry point. Test-only; neither artifact is packaged into the application APK.
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test:runner:1.5.2")
}
