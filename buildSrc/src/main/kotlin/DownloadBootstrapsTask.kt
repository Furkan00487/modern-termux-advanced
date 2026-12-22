import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.OutputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.URI
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

abstract class DownloadBootstrapsTask : DefaultTask() {

    @get:Input
    abstract val bootstrapVersion: Property<String>

    @get:Input
    abstract val archChecksums: MapProperty<String, String>

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val overlayDir: DirectoryProperty

    @get:OutputFile
    abstract val xkbAssetZip: RegularFileProperty

    @get:OutputFiles
    abstract val bootstrapOutputs: ConfigurableFileCollection

    @TaskAction
    fun run() {
        val version = bootstrapVersion.get()
        val overlayRoot = overlayDir.get().asFile
        val assetsXkbZip = xkbAssetZip.get().asFile
        val cppDir = bootstrapOutputs.files.firstOrNull()?.parentFile
            ?: throw GradleException("bootstrapOutputs must contain at least one target archive path")

        for ((arch, expectedChecksum) in archChecksums.get()) {
            downloadAndPatch(cppDir, overlayRoot, assetsXkbZip, arch, expectedChecksum, version)
        }
    }

    private fun downloadAndPatch(
        cppDir: File,
        overlayRoot: File,
        assetsXkbZip: File,
        arch: String,
        expectedChecksum: String,
        version: String,
    ) {
        val file = File(cppDir, "bootstrap-$arch.zip")
        val patchedMarker = File(cppDir, "bootstrap-$arch.patched3")
        if (file.exists() && patchedMarker.exists()) {
            return
        }

        val digest = MessageDigest.getInstance("SHA-256")
        if (file.exists()) {
            val checksum = sha256Of(file, digest)
            if (checksum == expectedChecksum) {
                patchBootstrapZip(overlayRoot, assetsXkbZip, file)
                patchedMarker.writeText("patched")
                return
            } else {
                logger.quiet("Deleting old local file with wrong hash: ${file.name}: expected: $expectedChecksum, actual: $checksum")
                file.delete()
                patchedMarker.delete()
            }
        }

        val remoteUrl = "https://github.com/termux/termux-packages/releases/download/bootstrap-$version/bootstrap-$arch.zip"
        logger.quiet("Downloading $remoteUrl ...")

        file.parentFile.mkdirs()
        val connection = (URI(remoteUrl).toURL().openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
        }
        digest.reset()
        DigestInputStream(connection.getInputStream(), digest).use { digestStream ->
            BufferedOutputStream(FileOutputStream(file)).use { out ->
                digestStream.copyTo(out)
            }
        }

        val checksum = BigInteger(1, digest.digest()).toString(16).padStart(64, '0')
        if (checksum != expectedChecksum) {
            file.delete()
            throw GradleException("Wrong checksum for $remoteUrl: expected: $expectedChecksum, actual: $checksum")
        }

        patchBootstrapZip(overlayRoot, assetsXkbZip, file)
        patchedMarker.writeText("patched")
    }

    private fun sha256Of(file: File, digest: MessageDigest): String {
        digest.reset()
        val buffer = ByteArray(8192)
        FileInputStream(file).use { input ->
            while (true) {
                val readBytes = input.read(buffer)
                if (readBytes < 0) break
                digest.update(buffer, 0, readBytes)
            }
        }
        return BigInteger(1, digest.digest()).toString(16).padStart(64, '0')
    }

    private fun patchBootstrapZip(
        overlayRoot: File,
        assetsXkbZip: File,
        zipFile: File,
    ) {
        val overlays = mapOf(
            "etc/motd" to File(overlayRoot, "etc/motd").readBytes(),
            "bin/termux-setup-storage" to File(overlayRoot, "bin/termux-setup-storage").readBytes(),
            "bin/termux-setup-microphone" to File(overlayRoot, "bin/termux-setup-microphone").readBytes(),
            "bin/termux-x11" to File(overlayRoot, "bin/termux-x11").readBytes(),
            "bin/termux-x11-preference" to File(overlayRoot, "bin/termux-x11-preference").readBytes(),
        )
        val requiredAddedEntries = setOf(
            "bin/termux-setup-microphone",
            "bin/termux-x11",
            "bin/termux-x11-preference",
        )

        val tempFile = File(zipFile.parentFile, "${zipFile.name}.motd.tmp")
        ZipFile(zipFile).use { zf ->
            ZipOutputStream(BufferedOutputStream(FileOutputStream(tempFile))).use { zos ->
                val entries = zf.entries()
                val buf = ByteArray(8192)
                val replacedEntries = mutableSetOf<String>()

                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val baos = ByteArrayOutputStream()
                    zf.getInputStream(entry).use { input ->
                        var n: Int
                        while (input.read(buf).also { n = it } != -1) {
                            baos.write(buf, 0, n)
                        }
                    }
                    var data = baos.toByteArray()

                    if (!entry.isDirectory) {
                        val matchedOverlay = overlays.entries.firstOrNull { entry.name.endsWith(it.key) }
                        if (matchedOverlay != null) {
                            replacedEntries.add(matchedOverlay.key)
                            data = matchedOverlay.value
                        }
                    }

                    val newEntry = ZipEntry(entry.name)
                    newEntry.time = entry.time
                    zos.putNextEntry(newEntry)
                    zos.write(data)
                    zos.closeEntry()
                }

                for (entryPath in requiredAddedEntries) {
                    if (entryPath !in replacedEntries) {
                        zos.putNextEntry(ZipEntry(entryPath))
                        zos.write(overlays.getValue(entryPath))
                        zos.closeEntry()
                    }
                }

                // Bundle XKB keyboard layout data (share/X11/xkb) directly from build host so X11 works offline without external packages
                var hostXkbDir = File("/usr/share/X11/xkb")
                if (!hostXkbDir.exists()) {
                    hostXkbDir = File("/data/data/com.termux/files/usr/share/X11/xkb")
                }
                if (!hostXkbDir.exists() || !hostXkbDir.isDirectory) {
                    throw GradleException("Host XKB directory (/usr/share/X11/xkb) not found! Install xkb-data on the build host.")
                }

                assetsXkbZip.parentFile.mkdirs()
                ZipOutputStream(BufferedOutputStream(FileOutputStream(assetsXkbZip))).use { xkbAssetZos ->
                    val basePath = hostXkbDir.absolutePath
                    val seenXkbEntries = HashSet<String>()
                    hostXkbDir.walkTopDown().filter { it.isFile }.forEach { f ->
                        val relSubPath = f.absolutePath.substring(basePath.length + 1).replace('\\', '/')
                        val zipEntryPath = "share/X11/xkb/$relSubPath"
                        if (seenXkbEntries.add(zipEntryPath)) {
                            val bytes = f.readBytes()

                            zos.putNextEntry(ZipEntry(zipEntryPath))
                            zos.write(bytes)
                            zos.closeEntry()

                            xkbAssetZos.putNextEntry(ZipEntry(zipEntryPath))
                            xkbAssetZos.write(bytes)
                            xkbAssetZos.closeEntry()
                        }
                    }
                }
            }
        }

        zipFile.delete()
        if (!tempFile.renameTo(zipFile)) {
            throw GradleException("Failed to rename patched bootstrap zip file")
        }
        logger.quiet("Patched bootstrap zip (${zipFile.name}) with custom Turkish MOTD banner, termux-setup-storage, termux-setup-microphone, termux-x11 and xkeyboard-config")
    }
}
