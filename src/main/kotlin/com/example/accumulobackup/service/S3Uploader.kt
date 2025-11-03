package com.backup.service

import com.amazonaws.auth.DefaultAWSCredentialsProviderChain
import com.amazonaws.services.s3.AmazonS3
import com.amazonaws.services.s3.AmazonS3ClientBuilder
import com.amazonaws.services.s3.model.PutObjectRequest
import com.backup.config.BackupProperties
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import javax.annotation.PostConstruct

@Service
class S3Uploader(properties: BackupProperties) {
    private val properties: BackupProperties
    private var s3Client: AmazonS3? = null

    init {
        this.properties = properties
    }

    @PostConstruct
    fun init() {
        // Initialize S3 client with default credentials provider
        // This will use AWS_ACCESS_KEY_ID and AWS_SECRET_ACCESS_KEY env vars
        this.s3Client = AmazonS3ClientBuilder.standard()
            .withCredentials(DefaultAWSCredentialsProviderChain())
            .build()

        com.backup.service.S3Uploader.Companion.logger.info(
            "Initialized S3 client for bucket: {}",
            properties.getS3Bucket()
        )
    }

    @kotlin.Throws(IOException::class)
    fun createZipArchive(sourceDir: File, zipName: String?): File {
        val zipFile: File = File(properties.getArchiveDir(), zipName + ".zip")
        zipFile.getParentFile().mkdirs()

        com.backup.service.S3Uploader.Companion.logger.info("Creating ZIP archive: {}", zipFile.getAbsolutePath())

        FileOutputStream(zipFile).use { fos ->
            BufferedOutputStream(fos).use { bos ->
                ZipArchiveOutputStream(bos).use { zos ->
                    addDirectoryToZip(sourceDir, sourceDir, zos)
                }
            }
        }
        if (!zipFile.exists() || zipFile.length() == 0L) {
            throw IOException("Failed to create ZIP file")
        }

        return zipFile
    }

    @kotlin.Throws(IOException::class)
    private fun addDirectoryToZip(rootDir: File, sourceDir: File, zos: ZipArchiveOutputStream) {
        val files: Array<File>? = sourceDir.listFiles()
        if (files == null) {
            return
        }

        for (file in files) {
            if (file.isDirectory()) {
                addDirectoryToZip(rootDir, file, zos)
            } else {
                // Get relative path from root
                val relativePath: String? = rootDir.toPath().relativize(file.toPath()).toString()

                val entry: ZipArchiveEntry = ZipArchiveEntry(file, relativePath)
                zos.putArchiveEntry(entry)

                FileInputStream(file).use { fis ->
                    val buffer = ByteArray(8192)
                    var length: Int
                    while ((fis.read(buffer).also { length = it }) > 0) {
                        zos.write(buffer, 0, length)
                    }
                }
                zos.closeArchiveEntry()
            }
        }
    }

    @kotlin.Throws(IOException::class)
    fun uploadToS3(file: File, s3Key: String?): String? {
        com.backup.service.S3Uploader.Companion.logger.info(
            "Uploading {} to s3://{}/{}", file.getName(),
            properties.getS3Bucket(), s3Key
        )

        val request: PutObjectRequest = PutObjectRequest(
            properties.getS3Bucket(),
            s3Key,
            file
        )

        s3Client.putObject(request)


        // Verify upload
        if (!s3Client.doesObjectExist(properties.getS3Bucket(), s3Key)) {
            throw IOException("Failed to upload to S3: " + s3Key)
        }

        return s3Key
    }

    companion object {
        private val logger: Logger = LoggerFactory.getLogger(com.backup.service.S3Uploader::class.java)
    }
}