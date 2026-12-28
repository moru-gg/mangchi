import java.io.IOException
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
    testImplementation(kotlin("test"))
}

tasks.test {
    inputs.dir(rootDir.resolve("data/text"))
}

/**
 * 개발 빌드에 표시하는 커밋 해시 7자리. 커밋하지 않은 변경 사항이 있으면 `+` 추가.
 * 태그에서 빌드한 릴리스에는 없음
 */
abstract class Commit : ValueSource<String, Commit.Place> {
    interface Place : ValueSourceParameters {
        val folder: DirectoryProperty
        val tag: Property<String>
    }

    override fun obtain(): String? {
        val tag = parameters.tag.get()
        // 상위 폴더의 다른 저장소를 참조하지 않도록 --git-dir 지정
        val git = ProcessBuilder("git", "--git-dir=.git", "describe", "--tags", "--match", tag, "--long", "--always", "--abbrev=7", "--dirty=+")
        // 태그: `v0.1.0-0-g1a2b3c4`, 태그 이후 커밋: `v0.1.0-3-g1a2b3c4`, 태그 이전 커밋: `1a2b3c4`
        val said = try {
            git.directory(parameters.folder.get().asFile).redirectError(ProcessBuilder.Redirect.DISCARD).start()
                .inputStream.bufferedReader().use { it.readText().trim() }
        } catch (missing: IOException) {
            return null
        }
        return if (said.startsWith("$tag-0-") && !said.endsWith("+")) null else said.substringAfterLast("-g").ifEmpty { null }
    }
}

val commit = providers.of(Commit::class) {
    parameters.folder = rootDir
    parameters.tag = "v$version"
}
// jar 매니페스트에 사용
extra["commit"] = commit

val about = tasks.register("about") {
    val values = listOf("id", "name", "package", "version", "games", "home", "address", "checks").associateWith { providers.gradleProperty("mod.$it").get() }
    val folder = layout.buildDirectory.dir("generated/about")
    val from = commit
    inputs.property("values", values)
    inputs.property("commit", from).optional(true)
    outputs.dir(folder)
    doLast {
        folder.get().file("About.kt").asFile.writeText(
            buildString {
                appendLine("package ${values.getValue("package")}.core")
                appendLine()
                appendLine("/** What gradle.properties says about the mod. */")
                appendLine("object About {")
                for ((name, value) in values) {
                    appendLine("    const val ${name.uppercase()} = \"$value\"")
                }
                appendLine()
                appendLine("    /** Which commit a build before the release is of. Empty in a release. */")
                // const로 선언하면 커밋마다 이 값을 사용하는 코드를 다시 컴파일
                appendLine("    @JvmField")
                appendLine("    val COMMIT: String = \"${from.getOrElse("")}\"")
                appendLine("}")
            },
        )
    }
}
kotlin.sourceSets.main {
    kotlin.srcDir(about)
}
