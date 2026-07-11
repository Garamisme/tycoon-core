plugins {
    // 툴체인 자동 provisioning: JDK 25가 로컬에 없으면 Temurin 25를 내려받는다.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "dongleland-core"
