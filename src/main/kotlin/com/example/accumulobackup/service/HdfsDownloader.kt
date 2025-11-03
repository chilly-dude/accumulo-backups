package com.backup.service

import com.backup.config.BackupProperties
import org.apache.hadoop.conf.Configuration
import org.apache.hadoop.fs.FileStatus
import org.apache.hadoop.fs.FileSystem
import org.apache.hadoop.fs.Path
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.io.File
import java.io.IOException
import javax.annotation.PostConstruct
import javax.annotation.PreDestroy

@Service
class HdfsDownloader(properties: BackupProperties) {
    private val properties: BackupProperties
    private var hdfs: FileSystem? = null

    init {
        this.properties = properties
    }

    @PostConstruct
    @kotlin.Throws(IOException::class)
    fun init() {
        // Configure Hadoop
        val hadoopConf: Configuration = Configuration()
        hadoopConf.addResource(Path(properties.getHadoopConfigDir(), "core-site.xml"))
        hadoopConf.addResource(Path(properties.getHadoopConfigDir(), "hdfs-site.xml"))

        this.hdfs = FileSystem.get(hadoopConf)
        com.backup.service.HdfsDownloader.Companion.logger.info("Connected to HDFS: {}", hdfs.getUri())
    }

    @kotlin.Throws(IOException::class)
    fun downloadFromHdfs(hdfsPath: String?, localDir: File) {
        val remotePath: Path = Path(hdfsPath)

        if (!hdfs.exists(remotePath)) {
            throw IOException("HDFS path does not exist: " + hdfsPath)
        }


        // Create local directory
        if (!localDir.exists() && !localDir.mkdirs()) {
            throw IOException("Failed to create local directory: " + localDir)
        }


        // Copy all files from HDFS to local
        val files: Array<FileStatus> = hdfs.listStatus(remotePath)
        com.backup.service.HdfsDownloader.Companion.logger.info("Downloading {} files from HDFS", files.size)

        for (file in files) {
            if (file.isFile()) {
                val localPath: Path = Path(File(localDir, file.getPath().getName()).getPath())
                com.backup.service.HdfsDownloader.Companion.logger.debug("Copying {} to {}", file.getPath(), localPath)
                hdfs.copyToLocalFile(file.getPath(), localPath)
            } else if (file.isDirectory()) {
                // Recursively copy directories
                val subDir: File = File(localDir, file.getPath().getName())
                downloadFromHdfs(file.getPath().toString(), subDir)
            }
        }


        // Verify download
        val localFiles: Array<String?> = localDir.list()
        if (localFiles == null || localFiles.size == 0) {
            throw IOException("No files downloaded from HDFS: " + hdfsPath)
        }

        com.backup.service.HdfsDownloader.Companion.logger.info(
            "Successfully downloaded {} items to {}",
            localFiles.size,
            localDir
        )
    }

    @kotlin.Throws(IOException::class)
    fun deleteFromHdfs(hdfsPath: String?) {
        val remotePath: Path = Path(hdfsPath)

        if (hdfs.exists(remotePath)) {
            com.backup.service.HdfsDownloader.Companion.logger.info("Deleting HDFS path: {}", hdfsPath)
            hdfs.delete(remotePath, true)
        } else {
            com.backup.service.HdfsDownloader.Companion.logger.warn(
                "HDFS path does not exist, skipping deletion: {}",
                hdfsPath
            )
        }
    }

    @PreDestroy
    @kotlin.Throws(IOException::class)
    fun cleanup() {
        if (hdfs != null) {
            hdfs.close()
            com.backup.service.HdfsDownloader.Companion.logger.info("Closed HDFS connection")
        }
    }

    companion object {
        private val logger: Logger = LoggerFactory.getLogger(com.backup.service.HdfsDownloader::class.java)
    }
}