import groovy.json.JsonSlurper
import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipFile

plugins {
    java
    id("com.gradleup.shadow") version "9.5.1"
}

group = "kr.tycoon"
version = "0.2.2"

// 컴파일 대상 Minecraft 버전. 서버가 26.1.x 패치를 올리면 `-PmcVersion=26.1.2` 로 덮어쓴다.
val mcVersion: String = (findProperty("mcVersion") as String?) ?: "26.1"

// 이 jar 하나가 지원해야 하는 버전들. 컴파일은 mcVersion 하나로 하지만, 주입 테스트는
// 여기 적힌 버전을 전부 실물 jar 로 검증한다 — 그래야 버전이 갈리는 훅(예: Gui→Hud)이
// 게임을 켜기 전에 잡힌다. 새 버전을 지원하려면 여기에 추가하는 것이 시작점이다.
val supportedVersions: List<String> =
    ((findProperty("mcVersions") as String?) ?: "26.1,26.2,26.3").split(",").map { it.trim() }

val minecraftDir = layout.projectDirectory.dir("minecraft")
val minecraftClientJar = minecraftDir.file("client-$mcVersion.jar").asFile
val minecraftVersionJson = minecraftDir.file("version-$mcVersion.json").asFile

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
    maven("https://libraries.minecraft.net") // Mojang 라이브러리(brigadier 등)
}

dependencies {
    // ASM: shade + relocate 대상 (아래 shadowJar 참조)
    implementation("org.ow2.asm:asm:9.10.1")
    implementation("org.ow2.asm:asm-tree:9.10.1")

    // 비난독화 client.jar 를 컴파일 의존성으로만 사용 (레포 커밋 금지, downloadMinecraft 산출물)
    compileOnly(files(minecraftClientJar))

    // gson: 런타임엔 Minecraft가 제공(26.1 라이브러리 2.13.2). 우리 jar엔 넣지 않는다.
    compileOnly("com.google.code.gson:gson:2.13.2")
    // Minecraft 클래스가 노출하는 라이브러리 타입(컴파일 전용, 런타임은 게임이 제공)
    compileOnly("com.mojang:brigadier:1.3.10") // Component implements brigadier.Message
    compileOnly("org.jspecify:jspecify:1.0.0") // @Nullable 등 게임 API 시그니처의 애너테이션
    compileOnly("it.unimi.dsi:fastutil:8.5.18") // LivingEntity 등 필드 타입
    compileOnly("org.joml:joml:1.10.8")
    compileOnly("com.mojang:authlib:7.0.63")
    compileOnly("com.mojang:datafixerupper:9.0.19")

    testImplementation(platform("org.junit:junit-bom:5.14.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    // ASM 삽입 바이트코드의 오프라인 정합성 검증 (CheckClassAdapter)
    testImplementation("org.ow2.asm:asm-util:9.10.1")
    testImplementation("org.ow2.asm:asm:9.10.1")
    testImplementation("org.ow2.asm:asm-tree:9.10.1")
    testImplementation("com.google.code.gson:gson:2.13.2") // Config 라운드트립 테스트용
}

tasks.test {
    useJUnitPlatform()
    // Config 는 tycoon.dir → ./run 순으로 파일을 찾는다. 지정하지 않으면 테스트가 개발용
    // run/mod_config.json(실제로 게임에 쓰는 설정)을 읽고, 마이그레이션이 걸리면 덮어쓴다.
    systemProperty("tycoon.dir", layout.buildDirectory.dir("test-config").get().asFile.absolutePath)
    filter { excludeTestsMatching("kr.tycoon.client.features.FeaturesTest") }
}

// Features.ALL 을 만들려면 기능 클래스가 검증을 통과해야 하고, 그때 화면 클래스 계층(CalcScreen →
// Screen …)을 읽는다. 그래서 컴파일 클래스패스(client jar 포함)를 붙여 따로 돌린다. 일반 test 에
// client jar 를 넣으면 '게임 클래스가 없는 환경'을 전제한 주입 테스트들이 깨진다.
val featuresTest by tasks.registering(Test::class) {
    group = "verification"
    description = "Runs FeaturesTest with the Minecraft client jar on the classpath."
    useJUnitPlatform()
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath + configurations.compileClasspath.get()
    systemProperty("tycoon.dir", layout.buildDirectory.dir("test-config").get().asFile.absolutePath)
    filter { includeTestsMatching("kr.tycoon.client.features.FeaturesTest") }
}

tasks.check {
    dependsOn(featuresTest)
}

tasks.jar {
    manifest {
        attributes("Premain-Class" to "kr.tycoon.client.agent.AgentMain")
    }
}

// -javaagent 로 붙일 최종 산출물. ASM 을 relocate 해 게임 라이브러리와의 클래스 충돌을 막는다.
tasks.shadowJar {
    archiveFileName.set("tycoon-client.jar")
    manifest {
        attributes("Premain-Class" to "kr.tycoon.client.agent.AgentMain",
                   "Implementation-Version" to project.version) // 런처 core_update 가 번들↔원격 비교에 쓴다
    }
    relocate("org.objectweb.asm", "kr.tycoon.client.shadow.asm")
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

// ---------------------------------------------------------------------------
// 런처 배포: 빌드한 코어 jar 를 런처 소스 폴더에 번들 사본으로 넣는다.
//
// 런처(launcher-rs, Tauri 리소스 `resources/tycoon-client.jar`)는 이 파일을 인스턴스로 복사한 뒤
// `-javaagent` 로 붙인다. 그래서 멀티플레이에서 확인하려면 "빌드 → 이 파일 교체"가 전부다.
// 런처의 갱신 판정은 크기와 수정시각을 함께 보므로(같은 크기 리빌드 대응) mtime 도 옮긴다.
// (Python 런처 ../launcher 는 2026-12-18 동결 — 더 이상 넣지 않는다)
// ---------------------------------------------------------------------------
val launcherBundle = layout.projectDirectory.file("../launcher-rs/resources/tycoon-client.jar")

tasks.register<Copy>("installToLauncher") {
    group = "distribution"
    description = "Copies the built agent jar into the launcher source folder (for multiplayer testing)."
    dependsOn(tasks.shadowJar)
    from(tasks.shadowJar.get().archiveFile)
    into(launcherBundle.asFile.parentFile)
    doLast {
        logger.lifecycle("installed -> ${launcherBundle.asFile.absolutePath}")
        logger.lifecycle("런처를 dev 로 실행하면 바로 반영된다. 배포본(exe)은 build.bat 재빌드 필요.")
    }
}

// ---------------------------------------------------------------------------
// downloadMinecraft: Mojang 버전 매니페스트에서 client.jar / version json 을 받는다.
// 파일이 이미 있고 sha1 이 맞으면 스킵 (증분).
// ---------------------------------------------------------------------------
val downloadMinecraft by tasks.registering {
    group = "minecraft"
    description = "Downloads the client jar + version json for every supported version (sha1 verified)."
    // 컴파일 대상은 mcVersion 하나지만, 테스트가 supportedVersions 전부를 실물로 검증하므로
    // 다 받아 둔다. sha1 이 맞으면 건너뛰므로 두 번째 실행부터는 공짜다.
    val wanted = (supportedVersions + mcVersion).distinct()
    inputs.property("mcVersions", wanted)
    outputs.files(wanted.flatMap {
        listOf(minecraftDir.file("client-$it.jar").asFile, minecraftDir.file("version-$it.json").asFile)
    })
    outputs.upToDateWhen {
        wanted.all {
            minecraftDir.file("client-$it.jar").asFile.exists()
                && minecraftDir.file("version-$it.json").asFile.exists()
        }
    }
    doLast {
        for (v in wanted) {
            downloadMinecraftArtifacts(v, minecraftDir.file("client-$v.jar").asFile,
                minecraftDir.file("version-$v.json").asFile)
        }
    }
}

// 게임 클래스를 참조하기 시작하면 client.jar 가 있어야 컴파일된다.
tasks.named("compileJava") {
    dependsOn(downloadMinecraft)
}

fun sha1Of(file: File): String {
    val md = MessageDigest.getInstance("SHA-1")
    file.inputStream().use { input ->
        val buf = ByteArray(1 shl 16)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

fun downloadTo(url: String, dest: File) {
    dest.parentFile.mkdirs()
    URI(url).toURL().openStream().use { input ->
        dest.outputStream().use { output -> input.copyTo(output) }
    }
}

@Suppress("UNCHECKED_CAST")
fun downloadMinecraftArtifacts(version: String, clientJar: File, versionJson: File) {
    val manifestUrl = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
    val slurper = JsonSlurper()

    val manifest = slurper.parseText(URI(manifestUrl).toURL().readText()) as Map<String, Any>
    val versions = manifest["versions"] as List<Map<String, Any>>
    val entry = versions.firstOrNull { it["id"] == version }
        ?: throw GradleException("Version '$version' not found in Mojang manifest.")
    val versionUrl = entry["url"] as String
    val versionSha1 = entry["sha1"] as String

    if (!versionJson.exists() || sha1Of(versionJson) != versionSha1) {
        logger.lifecycle("Downloading version-$version.json ...")
        downloadTo(versionUrl, versionJson)
        val actual = sha1Of(versionJson)
        if (actual != versionSha1) {
            throw GradleException("version json sha1 mismatch: expected $versionSha1 but got $actual")
        }
        logger.lifecycle("version-$version.json sha1 OK ($actual)")
    } else {
        logger.lifecycle("version-$version.json up to date (sha1 $versionSha1), skipping")
    }

    val versionData = slurper.parseText(versionJson.readText()) as Map<String, Any>
    val downloads = versionData["downloads"] as Map<String, Any>
    val client = downloads["client"] as Map<String, Any>
    val clientUrl = client["url"] as String
    val clientSha1 = client["sha1"] as String

    if (!clientJar.exists() || sha1Of(clientJar) != clientSha1) {
        logger.lifecycle("Downloading client-$version.jar ...")
        downloadTo(clientUrl, clientJar)
        val actual = sha1Of(clientJar)
        if (actual != clientSha1) {
            throw GradleException("client jar sha1 mismatch: expected $clientSha1 but got $actual")
        }
        logger.lifecycle("client-$version.jar sha1 OK ($actual)")
    } else {
        logger.lifecycle("client-$version.jar up to date (sha1 $clientSha1), skipping")
    }
}

// ---------------------------------------------------------------------------
// run_dev (SPEC §3 / Phase 2-5): 바닐라 클라이언트를 런처 없이 -javaagent 로 띄운다.
//   downloadRuntime : 라이브러리 + 네이티브 + 에셋 (os rules 필터, sha1, 증분)
//   runDev          : 위 자산으로 JavaExec 기동 (개발용 오프라인 더미 토큰)
// ---------------------------------------------------------------------------
val minecraftLibrariesDir = minecraftDir.dir("libraries").asFile
val minecraftNativesDir = minecraftDir.dir("natives-$mcVersion").asFile
val minecraftAssetsDir = minecraftDir.dir("assets").asFile

fun currentOsName(): String {
    val os = System.getProperty("os.name").lowercase()
    return when {
        os.contains("win") -> "windows"
        os.contains("mac") || os.contains("darwin") -> "osx"
        else -> "linux"
    }
}

@Suppress("UNCHECKED_CAST")
fun libraryAllowed(lib: Map<String, Any>): Boolean {
    val rules = lib["rules"] as? List<Map<String, Any>> ?: return true
    var allowed = false
    val os = currentOsName()
    for (rule in rules) {
        val osSpec = rule["os"] as? Map<String, Any>
        val applies = osSpec == null || osSpec["name"] == os
        if (applies) {
            allowed = (rule["action"] == "allow")
        }
    }
    return allowed
}

fun isNativesLib(name: String): Boolean = name.contains(":natives-")

/**
 * 네이티브 분류자가 현재 CPU 아키텍처와 맞는지. rules는 os.name만 담고 arch 구분은
 * 분류자 이름(`natives-windows` / `-x86` / `-arm64`)으로만 하므로 여기서 걸러야 한다.
 */
fun nativeArchMatches(name: String): Boolean {
    val classifier = name.substringAfterLast(':').lowercase()
    val arch = System.getProperty("os.arch").lowercase()
    val isArm = arch.contains("aarch64") || arch.contains("arm")
    val is64 = arch == "amd64" || arch == "x86_64"
    return when {
        classifier.endsWith("-arm64") -> isArm
        classifier.endsWith("-x86") -> arch == "x86" || arch == "i386" || arch == "i686"
        else -> is64 && !isArm // 분류자에 arch 접미사가 없으면 x64 기본
    }
}

/** 네이티브 jar에서 .dll/.so/.dylib 를 파일명만 남겨 nativesDir 로 평탄화 추출. */
fun extractNatives(nativeJar: File, nativesDir: File) {
    nativesDir.mkdirs()
    ZipFile(nativeJar).use { zip ->
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            if (entry.isDirectory) continue
            val lower = entry.name.lowercase()
            if (lower.endsWith(".dll") || lower.endsWith(".so") || lower.endsWith(".dylib")) {
                val out = File(nativesDir, File(entry.name).name)
                zip.getInputStream(entry).use { input ->
                    out.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }
    }
}

@Suppress("UNCHECKED_CAST")
fun readVersionData(): Map<String, Any> {
    if (!minecraftVersionJson.exists()) {
        throw GradleException("version json missing — run downloadMinecraft first.")
    }
    return JsonSlurper().parseText(minecraftVersionJson.readText()) as Map<String, Any>
}

@Suppress("UNCHECKED_CAST")
fun allowedLibraries(): List<Map<String, Any>> =
    (readVersionData()["libraries"] as List<Map<String, Any>>).filter { libraryAllowed(it) }

@Suppress("UNCHECKED_CAST")
fun libraryArtifact(lib: Map<String, Any>): Map<String, Any> =
    (lib["downloads"] as Map<String, Any>)["artifact"] as Map<String, Any>

@Suppress("UNCHECKED_CAST")
fun downloadAssets() {
    val ai = readVersionData()["assetIndex"] as Map<String, Any>
    val id = ai["id"] as String
    val indexFile = File(minecraftAssetsDir, "indexes/$id.json")
    if (!indexFile.exists() || sha1Of(indexFile) != ai["sha1"]) {
        logger.lifecycle("Downloading asset index $id ...")
        downloadTo(ai["url"] as String, indexFile)
    }
    val objects = (JsonSlurper().parseText(indexFile.readText()) as Map<String, Any>)["objects"]
        as Map<String, Map<String, Any>>
    val objectsDir = File(minecraftAssetsDir, "objects")
    val total = objects.size
    var done = 0
    for ((_, meta) in objects) {
        val hash = meta["hash"] as String
        val sub = hash.substring(0, 2)
        val dest = File(objectsDir, "$sub/$hash")
        if (!dest.exists() || sha1Of(dest) != hash) {
            downloadTo("https://resources.download.minecraft.net/$sub/$hash", dest)
        }
        done++
        if (done % 500 == 0) {
            logger.lifecycle("assets $done/$total ...")
        }
    }
    logger.lifecycle("assets ready ($total objects) -> $minecraftAssetsDir")
}

val downloadRuntime by tasks.registering {
    group = "minecraft"
    description = "Downloads libraries + natives + assets needed to launch $mcVersion."
    dependsOn(downloadMinecraft)
    doLast {
        logger.lifecycle("Resolving runtime for $mcVersion on ${currentOsName()}/${System.getProperty("os.arch")} ...")
        // 스테일(잘못된 arch) 네이티브 제거 후 매 실행 재추출.
        minecraftNativesDir.deleteRecursively()
        minecraftNativesDir.mkdirs()
        var count = 0
        for (lib in allowedLibraries()) {
            val name = lib["name"] as String
            val natives = isNativesLib(name)
            if (natives && !nativeArchMatches(name)) {
                continue // 현재 arch와 다른 네이티브 제외
            }
            val art = libraryArtifact(lib)
            val dest = File(minecraftLibrariesDir, art["path"] as String)
            val sha1 = art["sha1"] as String
            if (!dest.exists() || sha1Of(dest) != sha1) {
                downloadTo(art["url"] as String, dest)
                if (sha1Of(dest) != sha1) {
                    throw GradleException("library sha1 mismatch: $name")
                }
            }
            count++
            if (natives) {
                extractNatives(dest, minecraftNativesDir)
            }
        }
        logger.lifecycle("libraries ready ($count), natives -> $minecraftNativesDir")
        downloadAssets()
    }
}

tasks.register<JavaExec>("runDev") {
    group = "minecraft"
    description = "Launches vanilla $mcVersion with the Tycoon Client agent attached (dev)."
    dependsOn(tasks.shadowJar, downloadRuntime)
    workingDir = layout.projectDirectory.asFile
    javaLauncher.set(javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) })
    doFirst {
        val data = readVersionData()
        val assetIndexId = (data["assetIndex"] as Map<*, *>)["id"] as String

        val cp = allowedLibraries()
            .filter { !isNativesLib(it["name"] as String) }
            .map { File(minecraftLibrariesDir, libraryArtifact(it)["path"] as String) }
            .toMutableList()
        cp.add(minecraftClientJar)
        classpath = files(cp)
        mainClass.set(data["mainClass"] as String)

        val runDir = File(projectDir, "run").apply { mkdirs() }
        val agentJar = tasks.shadowJar.get().archiveFile.get().asFile
        // -Pnoagent 를 주면 에이전트를 붙이지 않는다 — "끊김이 코어 모드 때문인가"를
        // 가르는 A/B 테스트용. 자산·게임설정·JVM 이 모두 같고 변수는 에이전트 하나뿐이라
        // 두 번 돌려보면 원인이 코어인지 시스템(드라이버)인지 바로 갈린다.
        //   ./gradlew runDev            (에이전트 있음)
        //   ./gradlew runDev -Pnoagent  (에이전트 없음)
        if (!project.hasProperty("noagent")) {
            jvmArgs("-javaagent:${agentJar.absolutePath}")
        } else {
            logger.lifecycle("[runDev] -Pnoagent: 코어 에이전트 없이 순수 바닐라로 실행합니다.")
        }
        // -Pprofile 이면 훅별 소요시간을 5초마다 tycoon-client.log 에 남긴다.
        //   ./gradlew runDev -Pprofile
        if (project.hasProperty("profile")) {
            jvmArgs("-Dtycoon.profile=true")
            logger.lifecycle("[runDev] -Pprofile: 훅 프로파일러 켜짐 (run/tycoon-client.log 확인)")
        }
        jvmArgs(
            "-Dtycoon.social=true",   // 배포본은 런처가 나이 확인 결과로 넘긴다
            "-Djava.library.path=${minecraftNativesDir.absolutePath}",
            "-Dorg.lwjgl.librarypath=${minecraftNativesDir.absolutePath}"
        )
        args(
            "--username", "Dev",
            "--version", "dev",
            "--gameDir", runDir.absolutePath,
            "--assetsDir", minecraftAssetsDir.absolutePath,
            "--assetIndex", assetIndexId,
            "--uuid", "00000000000000000000000000000000",
            "--accessToken", "0",
            "--versionType", "release"
        )
    }
}
