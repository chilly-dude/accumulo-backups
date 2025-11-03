package com.backup.service

import com.backup.config.BackupProperties
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Service
class BackupService(
    properties: BackupProperties,
    exporter: TableExporter,
    downloader: HdfsDownloader,
    uploader: S3Uploader
) {
    private val properties: BackupProperties
    private val exporter: TableExporter
    private val downloader: HdfsDownloader
    private val uploader: S3Uploader

    init {
        this.properties = properties
        this.exporter = exporter
        this.downloader = downloader
        this.uploader = uploader
    }

    @kotlin.Throws(java.lang.Exception::class)
    fun executeBackup() {
        val timestamp: String = LocalDateTime.now().format(com.backup.service.BackupService.Companion.TIMESTAMP_FORMAT)
        val backupName = "accumulo_backup_" + timestamp

        com.backup.service.BackupService.Companion.logger.info("Backup name: {}", backupName)
        com.backup.service.BackupService.Companion.logger.info("S3 Bucket: {}", properties.getS3Bucket())


        // Get list of tables to backup
        com.backup.service.BackupService.Companion.logger.info("Fetching list of tables...")
        val tables: MutableList<String> = exporter.listTables()
        com.backup.service.BackupService.Companion.logger.info("Found {} tables to backup", tables.size)

        if (tables.isEmpty()) {
            com.backup.service.BackupService.Companion.logger.warn("No tables found to backup")
            return
        }


        // Create local export directory
        val localBackupDir: File = File(properties.getLocalExportDir(), backupName)
        if (!localBackupDir.mkdirs()) {
            throw java.lang.RuntimeException(
                "Failed to create local backup directory: "
                        + localBackupDir.getAbsolutePath()
            )
        }


        // Process each table
        for (table in tables) {
            com.backup.service.BackupService.Companion.logger.info("========================================")
            com.backup.service.BackupService.Companion.logger.info("Processing table: {}", table)

            try {
                // Export to HDFS
                val hdfsPath: String? = exporter.exportTable(table, backupName)
                com.backup.service.BackupService.Companion.logger.info("Exported {} to HDFS: {}", table, hdfsPath)


                // Download from HDFS to local
                val localTableDir: File = File(localBackupDir, sanitizeTableName(table))
                downloader.downloadFromHdfs(hdfsPath, localTableDir)
                com.backup.service.BackupService.Companion.logger.info(
                    "Downloaded {} to local: {}",
                    table,
                    localTableDir
                )


                // Clean up HDFS export
                downloader.deleteFromHdfs(hdfsPath)
                com.backup.service.BackupService.Companion.logger.info("Cleaned up HDFS export for {}", table)
            } catch (e: java.lang.Exception) {
                com.backup.service.BackupService.Companion.logger.error("Failed to backup table: {}", table, e)
                throw java.lang.RuntimeException("Backup failed for table: " + table, e)
            }
        }

        com.backup.service.BackupService.Companion.logger.info("========================================")
        com.backup.service.BackupService.Companion.logger.info("All tables exported successfully")


        // Create and upload ZIP
        com.backup.service.BackupService.Companion.logger.info("Creating ZIP archive...")
        val zipFile: File = uploader.createZipArchive(localBackupDir, backupName)
        com.backup.service.BackupService.Companion.logger.info(
            "Created ZIP: {} ({})", zipFile.getName(),
            formatFileSize(zipFile.length())
        )

        com.backup.service.BackupService.Companion.logger.info("Uploading to S3...")
        val s3Key: String? = uploader.uploadToS3(zipFile, backupName + ".zip")
        com.backup.service.BackupService.Companion.logger.info(
            "Successfully uploaded to S3: s3://{}/{}",
            properties.getS3Bucket(), s3Key
        )


        // Cleanup
        com.backup.service.BackupService.Companion.logger.info("Cleaning up local files...")
        deleteDirectory(localBackupDir)
        zipFile.delete()

        com.backup.service.BackupService.Companion.logger.info("=========================================")
        com.backup.service.BackupService.Companion.logger.info("Backup completed successfully!")
        com.backup.service.BackupService.Companion.logger.info("Backup name: {}", backupName)
        com.backup.service.BackupService.Companion.logger.info(
            "S3 location: s3://{}/{}",
            properties.getS3Bucket(),
            s3Key
        )
        com.backup.service.BackupService.Companion.logger.info("=========================================")
    }

    private fun sanitizeTableName(tableName: String): String? {
        return tableName.replace("[^a-zA-Z0-9_-]".toRegex(), "_")
    }

    private fun formatFileSize(bytes: Long): String? {
        if (bytes < 1024) return bytes.toString() + " B"
        val exp: Int = (ln(bytes) / ln(1024)).toInt()
        val pre = "KMGTPE".get(exp - 1).toString() + ""
        return String.format("%.1f %sB", bytes / 1024.0.pow(exp.toDouble()), pre)
    }

    private fun deleteDirectory(directory: File) {
        val files: Array<File>? = directory.listFiles()
        if (files != null) {
            for (file in files) {
                if (file.isDirectory()) {
                    deleteDirectory(file)
                } else {
                    file.delete()
                }
            }
        }
        directory.delete()
    }

    companion object {
        private val logger: Logger = LoggerFactory.getLogger(com.backup.service.BackupService::class.java)
        private val TIMESTAMP_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
    }
}