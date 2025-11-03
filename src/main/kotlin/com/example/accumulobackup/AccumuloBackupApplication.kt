package com.backup

import com.backup.config.BackupProperties
import com.backup.service.BackupService
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.boot.CommandLineRunner
import org.springframework.boot.SpringApplication
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean

@SpringBootApplication
@EnableConfigurationProperties(BackupProperties::class)
class AccumuloBackupApplication {
    @Bean
    fun runner(backupService: BackupService): CommandLineRunner? {
        return CommandLineRunner { args ->
            try {
                com.backup.AccumuloBackupApplication.Companion.logger.info("Starting Accumulo backup process")
                backupService.executeBackup()
                com.backup.AccumuloBackupApplication.Companion.logger.info("Backup completed successfully")
            } catch (e: java.lang.Exception) {
                com.backup.AccumuloBackupApplication.Companion.logger.error("Backup process failed", e)
                throw e
            }
        }
    }

    companion object {
        private val logger: Logger = LoggerFactory.getLogger(com.backup.AccumuloBackupApplication::class.java)

        @kotlin.jvm.JvmStatic
        fun main(args: Array<String>) {
            java.lang.System.exit(
                SpringApplication.exit(
                    SpringApplication.run(
                        com.backup.AccumuloBackupApplication::class.java,
                        args
                    )
                )
            )
        }
    }
}