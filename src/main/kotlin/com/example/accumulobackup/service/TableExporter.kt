package com.backup.service

import com.backup.config.BackupProperties
import org.apache.accumulo.core.client.Accumulo
import org.apache.accumulo.core.client.AccumuloClient
import org.apache.accumulo.core.client.AccumuloException
import org.apache.accumulo.core.client.AccumuloSecurityException
import org.apache.accumulo.core.client.TableNotFoundException
import org.apache.accumulo.core.client.admin.TableOperations
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.io.FileInputStream
import java.io.IOException
import java.util.HashMap
import java.util.Properties
import java.util.stream.Collectors
import javax.annotation.PostConstruct
import javax.annotation.PreDestroy

@Service
class TableExporter(properties: BackupProperties) {
    private val properties: BackupProperties
    private var client: AccumuloClient? = null
    private val originalTableStates: MutableMap<String?, Boolean?>

    init {
        this.properties = properties
        this.originalTableStates = HashMap<String?, Boolean?>()
    }

    @PostConstruct
    @kotlin.Throws(IOException::class)
    fun init() {
        // Load Accumulo client properties
        val props: Properties = Properties()
        FileInputStream(properties.getAccumuloClientPropsPath()).use { fis ->
            props.load(fis)
        }
        this.client = Accumulo.newClient().from(props).build()
        com.backup.service.TableExporter.Companion.logger.info(
            "Connected to Accumulo instance: {}",
            props.getProperty("instance.name")
        )
    }

    @kotlin.Throws(AccumuloException::class, AccumuloSecurityException::class)
    fun listTables(): MutableList<String?> {
        val allTables: MutableList<String?> = java.util.ArrayList(client.tableOperations().list())


        // Filter out system tables
        return allTables.stream()
            .filter { table: String? -> !table.startsWith("accumulo.") }
            .filter { table: String? -> table != "trace" }
            .collect(Collectors.toList())
    }

    @kotlin.Throws(AccumuloException::class, AccumuloSecurityException::class, TableNotFoundException::class)
    fun exportTable(tableName: String, backupName: String?): String? {
        val tableOps: TableOperations = client.tableOperations()


        // Check if table is currently online
        val wasOnline = isTableOnline(tableName)
        originalTableStates.put(tableName, wasOnline)

        if (wasOnline) {
            com.backup.service.TableExporter.Companion.logger.info(
                "Table {} is online, taking offline for export",
                tableName
            )
            tableOps.offline(tableName, true)
        } else {
            com.backup.service.TableExporter.Companion.logger.info("Table {} is already offline", tableName)
        }

        val sanitizedTableName = sanitizeTableName(tableName)
        val exportPath: String? = java.lang.String.format(
            "%s/%s/%s",
            properties.getHdfsExportDir(), backupName, sanitizedTableName
        )

        com.backup.service.TableExporter.Companion.logger.info("Exporting table {} to {}", tableName, exportPath)

        try {
            tableOps.exportTable(tableName, exportPath)


            // Wait a moment for export to complete
            java.lang.Thread.sleep(2000)
        } catch (e: java.lang.InterruptedException) {
            java.lang.Thread.currentThread().interrupt()
            throw java.lang.RuntimeException("Export interrupted", e)
        } finally {
            // Restore original state
            restoreTableState(tableName, wasOnline)
        }

        return exportPath
    }

    @kotlin.Throws(AccumuloException::class, TableNotFoundException::class)
    private fun isTableOnline(tableName: String?): Boolean {
        val state: TableOperations.TableState? = client.tableOperations().getTableState(tableName)
        return state === TableOperations.TableState.ONLINE
    }

    private fun restoreTableState(tableName: String?, shouldBeOnline: Boolean) {
        try {
            val isCurrentlyOnline = isTableOnline(tableName)

            if (shouldBeOnline && !isCurrentlyOnline) {
                com.backup.service.TableExporter.Companion.logger.info("Bringing table {} back online", tableName)
                client.tableOperations().online(tableName, true)
            } else if (!shouldBeOnline && isCurrentlyOnline) {
                com.backup.service.TableExporter.Companion.logger.info("Taking table {} back offline", tableName)
                client.tableOperations().offline(tableName, true)
            } else {
                com.backup.service.TableExporter.Companion.logger.debug(
                    "Table {} already in correct state (online={})",
                    tableName, isCurrentlyOnline
                )
            }
        } catch (e: java.lang.Exception) {
            com.backup.service.TableExporter.Companion.logger.error(
                "Failed to restore original state for table: {}",
                tableName,
                e
            )
            // Don't throw - we don't want to fail the backup if state restoration fails
        }
    }

    private fun sanitizeTableName(tableName: String): String? {
        return tableName.replace("[^a-zA-Z0-9_-]".toRegex(), "_")
    }

    @PreDestroy
    fun cleanup() {
        if (client != null) {
            client.close()
            com.backup.service.TableExporter.Companion.logger.info("Closed Accumulo client connection")
        }
    }

    companion object {
        private val logger: Logger = LoggerFactory.getLogger(com.backup.service.TableExporter::class.java)
    }
}