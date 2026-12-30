import java.net.URI
import java.security.MessageDigest

// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    id("com.android.application") version "8.13.2" apply false
    id("com.android.library") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.3.0" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.3.0" apply false
    id("com.vanniktech.maven.publish") version "0.32.0" apply false
}

val gitleaksVersion = "8.30.1"
val gitleaksChecksums = mapOf(
    "darwin_arm64.tar.gz" to "b40ab0ae55c505963e365f271a8d3846efbc170aa17f2607f13df610a9aeb6a5",
    "darwin_x64.tar.gz" to "dfe101a4db2255fc85120ac7f3d25e4342c3c20cf749f2c20a18081af1952709",
    "linux_arm64.tar.gz" to "e4a487ee7ccd7d3a7f7ec08657610aa3606637dab924210b3aee62570fb4b080",
    "linux_x64.tar.gz" to "551f6fc83ea457d62a0d98237cbad105af8d557003051f41f3e7ca7b3f2470eb",
    "windows_arm64.zip" to "b95f5e4f5c425cedca7ee203d9afd29597e692c4924a12ed42f970537c72cc0f",
    "windows_x64.zip" to "d29144deff3a68aa93ced33dddf84b7fdc26070add4aa0f4513094c8332afc4e"
)
val gitleaksPlatform = run {
    val os = System.getProperty("os.name").lowercase()
    val arch = if (System.getProperty("os.arch") in listOf("aarch64", "arm64")) "arm64" else "x64"
    when {
        os.startsWith("mac") -> "darwin_$arch.tar.gz"
        os.startsWith("windows") -> "windows_$arch.zip"
        else -> "linux_$arch.tar.gz"
    }
}
val gitleaksArchive = "gitleaks_${gitleaksVersion}_$gitleaksPlatform"
val gitleaksBin = layout.buildDirectory.dir("gitleaks/bin")
val gitleaksExecutable = if (gitleaksPlatform.startsWith("windows")) "gitleaks.exe" else "gitleaks"

val downloadGitleaks by tasks.registering {
    val archive = layout.buildDirectory.file("gitleaks/$gitleaksArchive")
    outputs.file(archive)
    doLast {
        val url = "https://github.com/gitleaks/gitleaks/releases/download/v$gitleaksVersion/$gitleaksArchive"
        val bytes = URI(url).toURL().readBytes()
        val checksum = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        check(checksum == gitleaksChecksums[gitleaksPlatform]) { "$gitleaksArchive doesn't match a pinned checksum" }
        archive.get().asFile.writeBytes(bytes)
    }
}

val installGitleaks by tasks.registering(Sync::class) {
    from(downloadGitleaks.map { task ->
        val archive = task.outputs.files.singleFile
        if (archive.name.endsWith(".zip")) zipTree(archive) else tarTree(archive)
    })
    include(gitleaksExecutable)
    into(gitleaksBin)
}

tasks.register<Exec>("scanSecrets") {
    group = "verification"
    description = "Scans the git history for secrets with gitleaks."
    dependsOn(installGitleaks)
    executable(gitleaksBin.get().file(gitleaksExecutable).asFile)
    args("git", "--no-banner", "--redact", "--verbose", "--log-opts=--diff-merges=first-parent HEAD")
}
