import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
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
    api(project(":core"))
    // 실행 시 로더에 포함된 라이브러리 사용
    compileOnly("org.ow2.asm:asm-commons:9.5")

    testImplementation(kotlin("test"))
    testImplementation("org.ow2.asm:asm:9.5")
    testRuntimeOnly("org.ow2.asm:asm-commons:9.5")
}

/**
 * 버전별 화면 코드. 폴더 이름은 해당 렌더링 방식이 처음 적용된 버전이며, 공통 코드는 since26, before26, from16 등에 위치.
 * 같은 폴더의 게임 클래스는 컴파일용으로 직접 작성한 빈 클래스이며 jar에는 미포함
 */
val versions = layout.projectDirectory.dir("src").asFile.list()!!.filter { it[0].isDigit() }.sorted()
val screens = tasks.register<Jar>("screens") { archiveClassifier = "screens" }
for (version in versions) {
    val game = sourceSets.create("game$version") {
        java.srcDir("src/$version/java")
        java.srcDir(if (version.startsWith("26.")) "src/since26/java" else "src/before26/java")
        if (version != "1.12.2") java.srcDir("src/from16/java")
        if (version != "1.12.2" && !version.startsWith("26.")) java.srcDir("src/from16to21/java")
        // GLFW 입력을 사용하는 버전: 1.13 이상, 26.3 미만
        if (version != "1.12.2" && version != "26.3") java.srcDir("src/glfw/java")
        compileClasspath += sourceSets.main.get().output.classesDirs
    }
    // 버전마다 클래스 이름이 같으므로 jar에서는 버전별 패키지로 재배치
    val name = providers.gradleProperty("mod.package").map { "$it.ui.game" }.get()
    val own = tasks.register<ShadowJar>("screens$version") {
        from(game.output.classesDirs) { include("${name.replace('.', '/')}/*.class") }
        relocate(name, "$name.v${version.replace('.', '_')}")
        archiveClassifier = "screens-$version"
    }
    screens { from(zipTree(own.flatMap { it.archiveFile })) { exclude("META-INF/**") } }
}
dependencies { testRuntimeOnly(files(screens)) }
tasks.test {
    for (version in versions) {
        val game = sourceSets["game$version"].output.classesDirs
        inputs.files(game)
        systemProperty("game$version", game.asPath)
    }
}
configurations.create(screens.name) { isCanBeResolved = false }
artifacts.add(screens.name, screens)

/** jar 안의 폴더 목록은 조회할 수 없으므로 버전 목록을 파일로 저장 */
tasks.processResources {
    val list = providers.gradleProperty("mod.package").map { destinationDir.resolve("${it.replace('.', '/')}/ui/game/versions") }
    val all = versions.joinToString("") { "$it\n" }
    inputs.property("versions", all)
    doLast { list.get().writeText(all) }
}
