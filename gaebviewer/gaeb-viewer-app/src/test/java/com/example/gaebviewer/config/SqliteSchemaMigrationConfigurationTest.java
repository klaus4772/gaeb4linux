package com.example.gaebviewer.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

class SqliteSchemaMigrationConfigurationTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void upgradesLegacyDatabaseAndKeepsExistingDocumentData() throws Exception {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + temporaryDirectory.resolve("legacy.db"));
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE gaeb_document (
                        id BLOB PRIMARY KEY,
                        original_filename VARCHAR(255),
                        gaeb_version VARCHAR(20),
                        currency_code VARCHAR(3),
                        project_name VARCHAR(255),
                        original_content BLOB NOT NULL,
                        original_checksum_sha256 VARCHAR(64) NOT NULL,
                        working_content BLOB,
                        working_checksum_sha256 VARCHAR(64),
                        working_updated_at TIMESTAMP,
                        imported_at TIMESTAMP NOT NULL
                    )
                    """);
            statement.execute("""
                    INSERT INTO gaeb_document (
                        id, original_filename, gaeb_version, currency_code, project_name,
                        original_content, original_checksum_sha256, imported_at
                    ) VALUES (
                        X'0102', 'legacy.x81', 'DA81', 'EUR', 'Altprojekt',
                        X'47414542', 'checksum', '2026-01-02 03:04:05'
                    )
                    """);
            statement.execute("""
                    CREATE TABLE gaeb_editor_position (
                        id BLOB PRIMARY KEY,
                        unit VARCHAR(20)
                    )
                    """);
        }

        new SqliteSchemaMigrationConfiguration()
                .migrateSqliteSchema(dataSource)
                .afterPropertiesSet();

        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("""
                     SELECT project_number, source, is_editable, working_filename,
                            original_content, original_checksum_sha256, imported_at
                     FROM gaeb_document
                     """)) {
            assertThat(result.next()).isTrue();
            assertThat(result.getString("project_number")).isEqualTo("LEGACY-0102");
            assertThat(result.getString("source")).isEqualTo("upload");
            assertThat(result.getBoolean("is_editable")).isTrue();
            assertThat(result.getString("working_filename")).isEqualTo("legacy.x81.working");
            assertThat(result.next()).isFalse();
        }

        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet columns = statement.executeQuery("PRAGMA table_info(gaeb_document)")) {
            while (columns.next()) {
                assertThat(columns.getString("name"))
                        .isNotIn("working_content", "working_checksum_sha256", "working_updated_at");
            }
        }
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet columns = statement.executeQuery("PRAGMA table_info(gaeb_editor_position)")) {
            boolean hasInternalUnit = false;
            boolean hasInternalServiceNumber = false;
            boolean hasHierarchyStage = false;
            while (columns.next()) {
                hasInternalUnit |= "internal_unit".equals(columns.getString("name"));
                hasInternalServiceNumber |= "internal_service_number".equals(columns.getString("name"));
                hasHierarchyStage |= "hierarchy_stage".equals(columns.getString("name"));
            }
            assertThat(hasInternalUnit).isTrue();
            assertThat(hasInternalServiceNumber).isTrue();
            assertThat(hasHierarchyStage).isTrue();
        }
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet tables = statement.executeQuery("""
                     SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'gaeb_allowed_unit'
                     """)) {
            assertThat(tables.next()).isTrue();
        }
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet tables = statement.executeQuery("""
                     SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'gaeb_internal_service'
                     """)) {
            assertThat(tables.next()).isTrue();
        }

        new SqliteSchemaMigrationConfiguration()
                .migrateSqliteSchema(dataSource)
                .afterPropertiesSet();
    }
}
