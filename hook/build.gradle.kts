import java.util.TreeSet

plugins {
    `java-library`
}

/** 버전별 실제 게임 클래스에 대한 변환 검사. jar에는 미포함 */
val places: SourceSet = sourceSets.create("places") {
    compileClasspath += sourceSets.main.get().output + sourceSets.main.get().runtimeClasspath
    runtimeClasspath += sourceSets.main.get().output + sourceSets.main.get().runtimeClasspath
}
tasks.named<JavaCompile>("compilePlacesJava") { options.release = 17 }

dependencies {
    api(project(":core"))
    implementation(project(":ui"))
    // 실행 시 로더에 포함된 라이브러리 사용
    compileOnlyApi("org.ow2.asm:asm-tree:9.5")
    compileOnly("org.ow2.asm:asm-analysis:9.5")
    compileOnlyApi("org.apache.logging.log4j:log4j-api:2.8.1")

    // 최신 버전의 게임 클래스를 읽기 위해 검사에는 최신 ASM 사용
    "placesImplementation"("org.ow2.asm:asm-commons:9.9")
    "placesRuntimeOnly"("org.ow2.asm:asm-analysis:9.9")
    "placesImplementation"("org.apache.logging.log4j:log4j-api:2.8.1")
    "placesRuntimeOnly"(project(path = ":ui", configuration = "screens"))
    testImplementation("org.ow2.asm:asm-tree:9.5")
    testRuntimeOnly("org.ow2.asm:asm-analysis:9.5")
    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

/** 언어, 로그, 백그라운드 스레드가 JVM 전체에서 공유되므로 테스트 클래스마다 JVM을 새로 실행 */
tasks.test {
    forkEvery = 1
}

/** jar 안의 파일 목록은 조회할 수 없으므로 버전 목록을 파일로 저장 */
tasks.processResources {
    val places = layout.projectDirectory.dir("places").asFile
    val home = providers.gradleProperty("mod.package").map { it.replace('.', '/') + "/names" }
    inputs.dir(places)
    val list = home.map { destinationDir.resolve("$it/versions") }
    doLast { list.get().writeText(places.list()!!.sorted().joinToString("") { it.removeSuffix(".txt") + "\n" }) }
}

/**
 * `./gradlew :hook:places`: `hook/places`에 목록이 있는 전체 버전 검사. `mod.games`에 있는 버전에 문제가 있으면 실패
 *
 * - `-Pgames=1.18.2,1.19.2-forge`: 지정한 버전만 검사
 * - `-Ploaders=<런처의 libraries 폴더>`: Forge, NeoForge가 수정한 클래스로 검사
 * - `-Pmods=<모드팩의 mods 폴더>`: 모드 클래스의 변환 위치도 검사
 * - `-Ptexts=yes`: 텍스트가 있는 모드 클래스 전체 검사
 */
val versionsOfGame: Provider<List<String>> = providers.gradleProperty("games").map { it.split(',') }
    .orElse(providers.provider { layout.projectDirectory.dir("places").asFile.list()!!.map { it.removeSuffix(".txt") }.sorted() })
val gameNames = layout.buildDirectory.dir("places")

val writeNames = tasks.register<Exec>("names") {
    description = "Generates the name tables. Downloads the game and its mappings on the first run."
    val versions = versionsOfGame
    val folder = gameNames.map { it.asFile.path }
    commandLine("python3", "places.py", "--names", folder.get())
    args(versions.get().map { it.substringBefore('-') }.distinct())
    isIgnoreExitValue = true
}

// jar나 check와 함께 실행할 때 이름 표를 먼저 생성
tasks.processResources { mustRunAfter(writeNames) }

abstract class PlacesCheck : DefaultTask() {
    @get:Inject abstract val exec: ExecOperations
    @get:Classpath abstract val classes: ConfigurableFileCollection
    @get:Input abstract val games: ListProperty<String>
    @get:Input abstract val promised: ListProperty<String>
    @get:Internal abstract val names: DirectoryProperty
    @get:Internal abstract val jars: DirectoryProperty
    @get:Internal abstract val tables: DirectoryProperty
    @get:Input abstract val more: ListProperty<String>

    @TaskAction
    fun check() {
        // "1.18.2 has no screen.draw: …"
        val wrong = names.file("missing").get().asFile.readLines().mapTo(TreeSet()) { it.substringBefore(' ') }
        for (list in names.get().asFile.listFiles { file -> '-' in file.name }!!.sorted()) {
            val (version, loader) = list.name.split('-')
            if (version !in games.get() && list.name !in games.get()) continue
            val done = exec.javaexec {
                classpath = classes
                mainClass = "gg.moru.mangchi.places.Places"
                maxHeapSize = "2g"
                args(version, loader.uppercase(), tables.file(version).get().asFile, list, jars.file("$version.jar").get().asFile)
                args(more.get())
                // 구버전 Forge는 실행 중에 게임을 수정하며 결과를 jar로 남기지 않음. 따로 저장한 클래스가 있으면 사용
                val kept = jars.dir(version).get().asFile
                if (kept.exists() && more.get().isNotEmpty()) args("kept=$kept")
                isIgnoreExitValue = true
            }
            if (done.exitValue != 0) wrong += list.name
        }
        wrong.retainAll { it.substringBefore('-') in promised.get() }
        check(wrong.isEmpty()) { "places are wrong in $wrong" }
    }
}

tasks.register<PlacesCheck>("places") {
    description = "Checks the class transformations against the real game classes."
    dependsOn(writeNames)
    classes.from(places.runtimeClasspath)
    games = versionsOfGame
    promised = providers.gradleProperty("mod.games").map { games -> games.split(';').map { it.trim().substringBefore(' ') } }
    names = gameNames
    jars = rootProject.layout.projectDirectory.dir("ui/build/names")
    tables = layout.projectDirectory.dir("src/main/resources/gg/moru/mangchi/names")
    more = listOf("loaders", "mods", "texts").mapNotNull { name -> providers.gradleProperty(name).orNull?.let { "$name=$it" } }
    outputs.upToDateWhen { false }
}
