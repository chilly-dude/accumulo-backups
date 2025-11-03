plugins {
    id 'java'
    id 'org.springframework.boot' version '2.7.14'
    id 'io.spring.dependency-management' version '1.0.15.RELEASE'
}

group = 'com.backup'
version = '1.0.0'
sourceCompatibility = '11'

repositories {
    mavenCentral()
}

dependencies {
    // Spring Boot
    implementation 'org.springframework.boot:spring-boot-starter'
    implementation 'org.springframework.boot:spring-boot-starter-logging'

    // Accumulo
    implementation 'org.apache.accumulo:accumulo-core:2.1.2'

    // Hadoop HDFS
    implementation 'org.apache.hadoop:hadoop-client:3.3.6'
    implementation 'org.apache.hadoop:hadoop-hdfs-client:3.3.6'

    // AWS SDK for S3
    implementation 'com.amazonaws:aws-java-sdk-s3:1.12.529'

    // Apache Commons Compress for ZIP
    implementation 'org.apache.commons:commons-compress:1.23.0'

    // Lombok (optional but recommended)
    compileOnly 'org.projectlombok:lombok:1.18.28'
    annotationProcessor 'org.projectlombok:lombok:1.18.28'

    // Testing
    testImplementation 'org.springframework.boot:spring-boot-starter-test'
}

tasks.named('test') {
    useJUnitPlatform()
}

// Create fat JAR
tasks.named('bootJar') {
    archiveFileName = 'accumulo-backup.jar'
}