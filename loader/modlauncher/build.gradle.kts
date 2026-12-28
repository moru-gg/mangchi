plugins {
    java
}

/** 컴파일용으로 직접 작성한 로더의 빈 클래스. 사용하는 Maven 저장소에는 없음 */
val standIns = sourceSets.create("standIns") {
    // loader/neoforge와 공유
    java.srcDir("../neoforge/src/standIns/java")
}
val standInsJar = tasks.register<Jar>("standInsJar") {
    archiveClassifier = "stand-ins"
    from(standIns.output)
}

dependencies {
    "standInsCompileOnly"("org.ow2.asm:asm-tree:9.5")
    implementation(project(":hook"))
    compileOnly(files(standInsJar))
    compileOnly("cpw.mods:modlauncher:10.0.9")
    compileOnly("cpw.mods:securejarhandler:2.1.10")
    testImplementation("cpw.mods:modlauncher:10.0.9")
    testImplementation("org.ow2.asm:asm-tree:9.5")
    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.processResources {
    val values = listOf("id", "name", "version", "package", "home", "sources").associateWith { providers.gradleProperty("mod.$it").get() }
    inputs.property("values", values)
    filesMatching(listOf("META-INF/services/*", "**/*.toml")) { expand(mapOf("mod" to values)) }
    for (loader in listOf("forge", "neoforge")) from("../icon.png") { into("META-INF/$loader/mangchi.jar") }
}
