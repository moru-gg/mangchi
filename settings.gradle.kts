rootProject.name = "mangchi"

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google {
            content { includeGroup("com.android.tools") }
        }
        maven("https://maven.fabricmc.net/") {
            content { includeGroup("net.fabricmc") }
        }
        maven("https://maven.minecraftforge.net/") {
            content { includeGroup("cpw.mods") }
        }
    }
}

// 게임 버전이 아닌 로더의 모드 로드 방식에 따라 모듈 구분. 빌드 결과는 jar 하나
include("core", "scan", "ui", "hook", "loader:fabric", "loader:launchwrapper", "loader:modlauncher", "loader:neoforge")
