import com.github.jengelman.gradle.plugins.shadow.tasks.MinimizeTool
import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import groovy.json.JsonOutput
import java.net.URLClassLoader
import java.security.MessageDigest
import java.util.jar.JarInputStream
import java.util.zip.ZipFile
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    java
    id("org.jetbrains.kotlin.jvm") version "2.5.0" apply false
    id("com.gradleup.shadow") version "9.6.1"
}

val id = providers.gradleProperty("mod.id").get()
val ours = providers.gradleProperty("mod.package").get()

allprojects {
    group = "gg.moru"
    version = providers.gradleProperty("mod.version").get()
}

subprojects {
    // Java 8부터 지원. 로더 클래스는 더 높은 버전용이라 아래의 disableAutoTargetJvm 필요
    tasks.withType<JavaCompile>().configureEach {
        options.release = 8
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-Xlint:all,-options,-processing", "-Werror"))
    }
    plugins.withType<JavaPlugin> {
        extensions.configure<JavaPluginExtension> { disableAutoTargetJvm() }
    }
    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
        testLogging {
            // 네이티브 라이브러리가 없으면 일부 테스트가 생략되므로 skipped도 출력
            events("skipped", "failed")
            exceptionFormat = TestExceptionFormat.FULL
        }
    }
}

val members = listOf(":core", ":scan", ":ui", ":hook", ":loader:fabric", ":loader:launchwrapper", ":loader:modlauncher", ":loader:neoforge")
val screens = configurations.create("screens") { isCanBeConsumed = false }
dependencies {
    members.forEach { implementation(project(it)) }
    screens(project(path = ":ui", configuration = "screens"))
}

/** 실행 시 로더가 제공하는 라이브러리. jar에는 미포함 */
val loaders = objects.fileCollection()
members.forEach { member ->
    evaluationDependsOn(member)
    loaders.from(project(member).configurations.named("compileClasspath").map { compile ->
        compile.incoming.artifactView { componentFilter { it !is ProjectComponentIdentifier } }.files
    })
}

val folder = ours.replace('.', '/') + "/"
val parts = layout.buildDirectory.dir("parts")
val commit: Provider<String> by project(":core").extra

/**
 * Kotlin 표준 라이브러리를 모드 패키지 안으로 재배치. Kotlin for Forge, Fabric Language Kotlin에도 같은 라이브러리가 있고,
 * Forge는 패키지가 겹치는 jar를 허용하지 않음. 모드 클래스와 라이브러리는 따로 처리
 */
fun ShadowJar.gather(name: String, isLibrary: Boolean) {
    configurations = listOf(project.configurations.runtimeClasspath.get())
    dependencies {
        if (isLibrary) {
            include(dependency("org.jetbrains.kotlin:kotlin-stdlib:.*"))
        } else {
            exclude(dependency("org.jetbrains.*:.*:.*"))
        }
    }
    relocate("kotlin", "$ours.kotlin")
    exclude("**/*.kotlin_module", "**/*.kotlin_builtins", "**/module-info.class", "META-INF/maven/**", "META-INF/versions/**")
    destinationDirectory = parts
    archiveFileName = name
}
val own = tasks.register<ShadowJar>("ownJar") {
    gather("own.jar", isLibrary = false)
    // NeoForge 버전에 따라 같은 서비스의 구현 클래스가 다르므로 서비스 파일 병합
    mergeServiceFiles()
    filesMatching("META-INF/services/**") { duplicatesStrategy = DuplicatesStrategy.INCLUDE }
}
val library = tasks.register<ShadowJar>("libraryJar") { gather("library.jar", isLibrary = true) }

/** 모드 클래스가 호출하는 Kotlin 라이브러리 코드를 R8 keep 규칙으로 생성 */
val calls = tasks.register<JavaExec>("calls") {
    val rules = parts.map { it.file("calls.pro") }
    val source = own.flatMap { it.archiveFile }
    val target = library.flatMap { it.archiveFile }
    val beside: FileCollection = loaders
    inputs.files(source, target, beside)
    outputs.file(rules)
    classpath = configurations["shadowR8"]
    mainClass = "com.android.tools.r8.tracereferences.TraceReferences"
    argumentProviders.add {
        listOf("--keep-rules", "--output", rules.get().asFile.path) +
            listOf("--source", source.get().asFile.path, "--target", target.get().asFile.path) +
            listOf("--lib", System.getProperty("java.home")) + beside.flatMap { listOf("--lib", it.path) }
    }
}

/**
 * Kotlin 라이브러리에서 사용하지 않는 코드 제거. R8은 클래스를 새로 작성하므로 라이브러리에만 적용하고,
 * 모드 클래스는 테스트한 그대로 포함
 */
tasks.shadowJar {
    gather("cut.jar", isLibrary = true)
    minimize {
        tool = MinimizeTool.R8
        r8 {
            keepRuleFiles.from(calls)
            // org.jetbrains.annotations는 실행 시 불필요
            keepRules.addAll("-dontobfuscate", "-keepattributes *", "-dontwarn org.jetbrains.annotations.**")
        }
    }
}

tasks.jar {
    archiveBaseName = id
    from(zipTree(own.flatMap { it.archiveFile })) { exclude("META-INF/MANIFEST.MF") }
    from(zipTree(tasks.shadowJar.flatMap { it.archiveFile })) { include("${folder}kotlin/**") }
    // 게임 클래스를 참조하므로 R8 처리 이후에 추가
    from(zipTree(screens.elements.map { it.single() })) { exclude("META-INF/**") }
    from("LICENSE", "THIRD_PARTY_NOTICES")
    includeEmptyDirs = false
    manifest {
        attributes(
            "Implementation-Title" to id,
            "Implementation-Version" to project.version,
            // 릴리스에는 없음. 모루 앱에서 개발 빌드 구분에 사용
            "Mangchi-Commit" to commit,
            // 지정하지 않으면 ModLauncher가 파일 이름으로 모듈 이름 생성
            "Automatic-Module-Name" to ours,
            // Forge 1.12.2 진입점
            "FMLCorePlugin" to "$ours.launchwrapper.LaunchWrapperEntry",
        )
    }
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

/** jar의 매니페스트와 패키지를 확인하고 모든 클래스를 로드하여 검사 */
val loadJar = tasks.register("loadJar") {
    val jar = tasks.jar.flatMap { it.archiveFile }
    val beside: FileCollection = loaders
    val folder = folder
    val name = ours
    inputs.files(jar, beside)
    doLast {
        val file = jar.get().asFile
        // Forge는 jar의 첫 항목인 매니페스트만 인식. 없으면 파일 이름의 영문자로 모듈 이름을 만들며,
        // 망치.jar처럼 영문자가 없는 이름에서는 실행 실패
        val manifest = JarInputStream(file.inputStream()).use { it.manifest?.mainAttributes }
        check(manifest?.getValue("Automatic-Module-Name") == name) { "the manifest is not the first file" }
        // Multi-Release를 지정하면 META-INF/versions가 없을 때 Forge 실행 실패
        check(manifest?.getValue("Multi-Release") == null) { "Multi-Release is set, but META-INF/versions is missing" }
        val names = ZipFile(file).use { zip ->
            zip.entries().asSequence().map { it.name }.filter { it.endsWith(".class") }.toList()
        }
        // 다른 모드와 패키지가 겹치면 Forge 실행 실패
        val strangers = names.filterNot { it.startsWith(folder) }
        check(strangers.isEmpty()) { "not under $folder: $strangers" }
        // ui/game은 게임 클래스가 필요하므로 제외. ui/names.py로 검사
        val others = names.filterNot { it.startsWith("${folder}ui/game/") }
        val addresses = (listOf(file) + beside.files).map { it.toURI().toURL() }
        URLClassLoader(addresses.toTypedArray(), ClassLoader.getPlatformClassLoader()).use { loader ->
            for (type in others) Class.forName(type.removeSuffix(".class").replace('/', '.'), true, loader)
        }
        logger.lifecycle("${names.size} classes, ${file.length() / 1024} KB")
    }
}
tasks.check {
    dependsOn(loadJar)
}

/**
 * 릴리스에 jar와 함께 첨부하는 JSON 파일. 지원 버전, 로더, SHA-256 포함. moru.gg에는 이 파일이 있는 릴리스만 표시.
 * 네이티브 라이브러리가 없거나 오래된 jar, 테스트용 주소로 빌드한 jar에는 생성하지 않음
 */
val releaseFile = tasks.register("releaseFile") {
    val jar = tasks.jar.flatMap { it.archiveFile }
    val file = layout.buildDirectory.file("libs/$id-$version.json")
    val version = version.toString()
    val games = providers.gradleProperty("mod.games").get().split(';').map { it.trim().split(' ') }.associate { it.first() to it.drop(1) }
    val libraries = listOf("linux-aarch64.so", "linux-x86_64.so", "macos-aarch64.dylib", "macos-x86_64.dylib", "windows-aarch64.dll", "windows-x86_64.dll")
        .map { "${folder}scan/natives/$it" }
    val calls = layout.projectDirectory.file("scan/src/main/kotlin/${folder}scan/NativeScan.kt").asFile
    val called = "${folder.replace('/', '_')}scan_Native_"
    // 앞의 두 주소에만 접속. 나머지는 모드 정보와 Kotlin 오류 메시지에 표시되는 링크
    val ours = listOf("https://files.moru.gg/mod/1/", "https://moru.gg", "https://github.com/moru-gg/mangchi", "https://youtrack.jetbrains.com/issue/")
    // 도메인이 있는 주소만 검사. 네이티브 라이브러리에는 링크 판별용 문자열 `https://`가 있음
    val address = Regex("(https?|wss?|ftp)://[\\w.-]+\\.[a-z]{2,}[!-~]*|localhost|127\\.0\\.0\\.1")
    // 외부 링크가 포함된 라이선스 파일
    val licences = listOf("LICENSE", "THIRD_PARTY_NOTICES", "${folder}ui/font-license.txt")
    val screens = layout.projectDirectory.dir("ui/src/main/resources/${folder}ui/game").asFile
    inputs.files(jar, screens, calls)
    inputs.property("games", games)
    outputs.file(file)
    doLast {
        val known = screens.list()!!.toSet()
        // mod.games에는 게임에서 확인한 버전만 기재
        check(known.containsAll(games.keys)) { "mod.games has ${games.keys}, but the screen has names only for $known" }
        val built = jar.get().asFile
        val wrong = ZipFile(built).use { zip ->
            // JNI 함수가 없어도 로드에는 성공하고 첫 호출에서 오류가 발생하므로 미리 확인
            val functions = Regex("external fun (\\w+)").findAll(calls.readText()).map { called + it.groupValues[1] }.toList()
            val missing = libraries.flatMap { name ->
                val library = zip.getEntry(name)?.let { zip.getInputStream(it).use { file -> String(file.readBytes(), Charsets.ISO_8859_1) } }
                if (library == null) listOf("there is no $name") else functions.filter { it !in library }.map { "$name has no $it" }
            }
            missing + zip.stream().toList().filterNot { it.isDirectory || it.name in licences }.flatMap { entry ->
                val text = zip.getInputStream(entry).use { String(it.readBytes(), Charsets.ISO_8859_1) }
                val other = address.findAll(text).map { it.value }.firstOrNull { said -> ours.none(said::startsWith) }
                // 확장자가 .class가 아닌 클래스 파일 검사
                val isHidden = text.startsWith("\u00CA\u00FE\u00BA\u00BE") && !entry.name.endsWith(".class")
                listOfNotNull(other?.let { "${entry.name} has $it" }, if (isHidden) "${entry.name} is a class file without the .class extension" else null)
            }
        }
        val beside = file.get().asFile
        if (wrong.isEmpty()) {
            val sha256 = MessageDigest.getInstance("SHA-256").digest(built.readBytes()).joinToString("") { "%02x".format(it) }
            beside.writeText(JsonOutput.toJson(mapOf("version" to version, "jar" to built.name, "sha256" to sha256, "games" to games)) + "\n")
        } else {
            beside.delete()
            logger.lifecycle(wrong.joinToString("\n  ", "${built.name} is not for a release:\n  ") { it.take(200) })
        }
    }
}
tasks.assemble {
    dependsOn(releaseFile)
}
