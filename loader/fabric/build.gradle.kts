plugins {
    java
}

/** 컴파일용으로 직접 작성한 게임과 Mod Menu의 빈 클래스. 사용하는 Maven 저장소에는 없음 */
val standIns = sourceSets.create("standIns")
val standInsJar = tasks.register<Jar>("standInsJar") {
    archiveClassifier = "stand-ins"
    from(standIns.output)
}

dependencies {
    implementation(project(":hook"))
    compileOnly(files(standInsJar))
    compileOnly("net.fabricmc:fabric-loader:0.14.25")

    testImplementation("net.fabricmc:fabric-loader:0.14.25")
    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.processResources {
    val values = listOf("id", "name", "version", "package", "home", "sources").associateWith { providers.gradleProperty("mod.$it").get() }
    inputs.property("values", values)
    filesMatching(listOf("fabric.mod.json", "META-INF/services/*")) { expand(mapOf("mod" to values)) }
    from("../icon.png") { into("assets/${values["id"]}") }
}
