import java.time.LocalDate
import java.time.format.DateTimeFormatter

val termuxX11VersionName: String by lazy {
    val commit = providers.exec {
        commandLine("git", "rev-parse", "--verify", "--short", "HEAD")
        isIgnoreExitValue = true
    }.standardOutput.asText.get().trim()
    val version = "1.03.01"
    val dateStr = LocalDate.now().format(DateTimeFormatter.ofPattern("dd.MM.yy"))
    "$version-${if (commit.length == 1) "nongit" else commit}-$dateStr"
}

// Single source of truth for the NDK version. Anything building :lorie (this repo's own
// lorie-app, or a host app integrating it) should read this instead of letting AGP pick its
// own default, otherwise :lorie's CMake config differs between them and its native code gets
// compiled twice.
extra["termuxX11VersionName"] = termuxX11VersionName
extra["termuxX11NdkVersion"] = "29.0.14206865"
