plugins {
    `maven-publish`
    signing
    alias(libs.plugins.android.library)
    alias(libs.plugins.jetbrains.kotlin.android)
    id("org.jetbrains.dokka") version "1.9.20"
    id("pl.allegro.tech.build.axion-release") version "1.18.2"
    jacoco
    id("tech.yanand.maven-central-publish").version("1.3.0")
    id("maven-publish")
}

val tagVersion = System.getenv("GITHUB_REF")?.split('/')?.last()
project.version = scmVersion.version

jacoco {
    toolVersion = "0.8.12"
}

android {
    namespace = "io.swff.android"
    compileSdk = 34

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        minSdk = 21

        aarMetadata {
            minCompileSdk = 29
        }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("proguard-rules.pro")

        buildConfigField("String", "VERSION", "\"${project.version}\"")
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }

    afterEvaluate {
        publishing {
            publications {
                create<MavenPublication>("release") {
                    from(components["release"])
                    groupId = "com.github.SnapworkTech"
                    artifactId = "swff"
                    version = "1.0.0"
                }
            }
        }
    }

}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.moshi.kotlin)
    implementation(libs.moshi.adapters)
    api(libs.okhttp)

    testImplementation(libs.junit)
    testImplementation(libs.assertj)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockito)
    testImplementation(libs.robolectric.test)
    testImplementation(libs.okhttp.mockserver)
    testImplementation(libs.awaitility)
    testImplementation(libs.jsonunit)
}

publishing {
    repositories {
        repositories {
            maven {
                url = uri(layout.buildDirectory.dir("repo"))
                name = "test"
            }
        }
        mavenLocal()
    }

}

if (System.getenv("CI") == "true") {
    val signingKey: String? by project
    val signingPassphrase: String? by project
    signing {
        if (signingKey != null && signingPassphrase != null) {
            useInMemoryPgpKeys(signingKey, signingPassphrase)
            sign(publishing.publications)
        }
    }
}

val jacocoTestReport by tasks.register<JacocoReport>("jacocoTestReport") {
    dependsOn("testDebugUnitTest")

    reports {
        xml.required.set(true)
        html.required.set(true)
    }

    val fileTreeConfig: (ConfigurableFileTree) -> Unit = {
        it.exclude(
            "**/R.class", "**/R$*.class", "**/BuildConfig.*", "**/Manifest*.*", "android/**/*.*",
            "**/data/**", "**/errors/**", "**/events/**"
        )
    }

    sourceDirectories.setFrom(files("${projectDir}/src/main/java"))
    classDirectories.setFrom(
        listOf(
            fileTree("${buildDir}/tmp/kotlin-classes/debug", fileTreeConfig)
        )
    )
    executionData.setFrom(fileTree(buildDir) {
        include("jacoco/*.exec")
    })
}

tasks.withType<Test> {
    testLogging {
        showExceptions = true
        showStackTraces = true
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        events("passed", "skipped", "failed")
    }
    configure<JacocoTaskExtension> {
        isIncludeNoLocationClasses = true
        excludes = listOf("jdk.internal.*")
    }
    finalizedBy(jacocoTestReport)
}

val mavenCentralToken: String? by project

mavenCentral {
    authToken = mavenCentralToken
    publishingType = "AUTOMATIC"
    maxWait = 120
}