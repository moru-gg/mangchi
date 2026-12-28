import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_1_8
        // 바이트코드와 함께 표준 라이브러리도 Java 8 기준으로 제한
        freeCompilerArgs.add("-Xjdk-release=1.8")
        allWarningsAsErrors = true
    }
}

dependencies {
    implementation(project(":core"))

    testImplementation(kotlin("test"))
}

tasks.test {
    inputs.dir(rootDir.resolve("data/count"))
}

/** natives.sh로 빌드하는 네이티브 라이브러리. 없으면 하드코딩된 텍스트와 이미지는 번역되지 않음 */
val natives = listOf(
    "windows-x86_64.dll", "windows-aarch64.dll",
    "macos-x86_64.dylib", "macos-aarch64.dylib",
    "linux-x86_64.so", "linux-aarch64.so",
)

tasks.processResources {
    // 다른 모드의 파일과 겹치지 않도록 모드 패키지 안에 저장
    val home = providers.gradleProperty("mod.package").map { it.replace('.', '/') + "/scan/" }.get()
    eachFile { if (path.startsWith("natives/")) path = home + path }
    includeEmptyDirs = false

    val missing = natives.filterNot { file("src/main/resources/natives/$it").exists() }
    doLast {
        if (missing.isNotEmpty()) logger.warn("The jar has no library for $missing. scan/natives.sh builds them.")
    }
}
