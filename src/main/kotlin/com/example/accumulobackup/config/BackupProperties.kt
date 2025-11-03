package com.backup.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.stereotype.Component

@Component
@ConfigurationProperties(prefix = "backup")
class BackupProperties {
    var s3Bucket: String? = null
    var hdfsExportDir: String? = "/accumulo/exports"
    var accumuloClientPropsPath: String? = "/opt/accumulo/conf/accumulo-client.properties"
    var hadoopConfigDir: String? = "/opt/hadoop/etc/hadoop"
    var localExportDir: String? = "/backup/local_exports"
    var archiveDir: String? = "/backup/archives"
}