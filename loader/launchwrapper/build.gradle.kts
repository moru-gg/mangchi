plugins {
    java
}

/** 컴파일용으로 직접 작성한 게임과 Forge의 빈 클래스. 사용하는 Maven 저장소에는 없음 */
val standIns = sourceSets.create("standIns")
val standInsJar = tasks.register<Jar>("standInsJar") {
    archiveClassifier = "stand-ins"
    from(standIns.output)
}

dependencies {
    implementation(project(":hook"))
    compileOnly(files(standInsJar))

    testImplementation(files(standInsJar))
    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
