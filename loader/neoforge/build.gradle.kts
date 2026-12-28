plugins {
    java
}

/** 컴파일용으로 직접 작성한 로더의 빈 클래스. 해당 NeoForge는 빌드에 사용하는 Java보다 높은 버전용 */
val standIns = sourceSets.create("standIns")
val standInsJar = tasks.register<Jar>("standInsJar") {
    archiveClassifier = "stand-ins"
    from(standIns.output)
}

dependencies {
    "standInsCompileOnly"("org.ow2.asm:asm-tree:9.5")
    implementation(project(":hook"))
    compileOnly(files(standInsJar))
}

tasks.processResources {
    val values = listOf("id", "name", "version", "package", "home", "sources").associateWith { providers.gradleProperty("mod.$it").get() }
    inputs.property("values", values)
    filesMatching(listOf("META-INF/services/*", "**/*.toml")) { expand(mapOf("mod" to values)) }
    // 이전 버전과 같은 모드 정보 사용. 경고가 발생하는 modLoader, loaderVersion은 제외
    from("../modlauncher/src/main/resources/META-INF/neoforge") {
        into("META-INF/neoforge26")
        filesMatching("**/*.toml") { filter { if (Regex("(modLoader|loaderVersion) =.*").matches(it)) null else it } }
    }
    from("../icon.png") { into("META-INF/neoforge26/mangchi.jar") }
}
