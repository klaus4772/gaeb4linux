package com.example.gaebviewer.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.HexFormat;
import java.util.Set;

@Configuration
@Profile("sqlite")
public class SqliteSchemaMigrationConfiguration {

    private static final String MIGRATION_BEAN = "sqliteSchemaMigration";

    @Bean
    static BeanFactoryPostProcessor sqliteMigrationBeforeJpa() {
        return beanFactory -> {
            if (beanFactory.containsBeanDefinition("entityManagerFactory")) {
                BeanDefinition entityManagerFactory = beanFactory.getBeanDefinition("entityManagerFactory");
                String[] existingDependencies = entityManagerFactory.getDependsOn();
                if (existingDependencies == null) {
                    entityManagerFactory.setDependsOn(MIGRATION_BEAN);
                } else if (Set.of(existingDependencies).stream().noneMatch(MIGRATION_BEAN::equals)) {
                    String[] dependencies = new String[existingDependencies.length + 1];
                    System.arraycopy(existingDependencies, 0, dependencies, 0, existingDependencies.length);
                    dependencies[existingDependencies.length] = MIGRATION_BEAN;
                    entityManagerFactory.setDependsOn(dependencies);
                }
            }
        };
    }

    @Bean(name = MIGRATION_BEAN)
    InitializingBean migrateSqliteSchema(DataSource dataSource) {
        return () -> migrate(dataSource);
    }

    private void migrate(DataSource dataSource) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS gaeb_document (
                        id BLOB PRIMARY KEY,
                        project_number VARCHAR(50),
                        source VARCHAR(20),
                        is_editable BOOLEAN,
                        working_filename VARCHAR(255),
                        original_filename VARCHAR(255),
                        gaeb_version VARCHAR(100),
                        currency_code VARCHAR(3),
                        project_name VARCHAR(255),
                        prj_id VARCHAR(255),
                        name_prj VARCHAR(255),
                        lbl_prj VARCHAR(255),
                        boq_id VARCHAR(255),
                        name_value VARCHAR(255),
                        lbl_boq VARCHAR(255),
                        owner_id BLOB,
                        cnst_site_id BLOB,
                        cur VARCHAR(255),
                        cur_lbl VARCHAR(255),
                        cpv_code VARCHAR(255),
                        bid_date DATE,
                        open_date DATE,
                        open_time TIME,
                        cnst_start DATE,
                        cnst_end DATE,
                        eval_end DATE,
                        subm_loc VARCHAR(255),
                        warr_dur VARCHAR(255),
                        warr_unit VARCHAR(255),
                        contr_no VARCHAR(255),
                        contr_date DATE,
                        requester_id BLOB,
                        cat VARCHAR(255),
                        hierarchy_level_count INTEGER NOT NULL DEFAULT 0,
                        original_content BLOB NOT NULL,
                        original_checksum_sha256 VARCHAR(64) NOT NULL,
                        imported_at TIMESTAMP NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS gaeb_allowed_unit (
                        id BLOB PRIMARY KEY,
                        unit VARCHAR(20) NOT NULL COLLATE NOCASE UNIQUE,
                        dimension INTEGER NOT NULL CHECK (dimension BETWEEN 0 AND 3)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS gaeb_internal_service (
                        id BLOB PRIMARY KEY,
                        service_number VARCHAR(50) NOT NULL UNIQUE,
                        short_text VARCHAR(255) NOT NULL,
                        long_text VARCHAR(4000) NOT NULL
                    )
                    """);

            addColumnIfMissing(connection, "project_number", "VARCHAR(50)");
            addColumnIfMissing(connection, "source", "VARCHAR(20)");
            addColumnIfMissing(connection, "is_editable", "BOOLEAN");
            addColumnIfMissing(connection, "working_filename", "VARCHAR(255)");
            addColumnIfMissing(connection, "gaeb_version", "VARCHAR(100)");
            addColumnIfMissing(connection, "currency_code", "VARCHAR(3)");
            addColumnIfMissing(connection, "project_name", "VARCHAR(255)");
            addColumnIfMissing(connection, "prj_id", "VARCHAR(255)");
            addColumnIfMissing(connection, "name_prj", "VARCHAR(255)");
            addColumnIfMissing(connection, "lbl_prj", "VARCHAR(255)");
            addColumnIfMissing(connection, "boq_id", "VARCHAR(255)");
            addColumnIfMissing(connection, "name_value", "VARCHAR(255)");
            addColumnIfMissing(connection, "lbl_boq", "VARCHAR(255)");
            addColumnIfMissing(connection, "owner_id", "BLOB");
            addColumnIfMissing(connection, "cnst_site_id", "BLOB");
            addColumnIfMissing(connection, "cur", "VARCHAR(255)");
            addColumnIfMissing(connection, "cur_lbl", "VARCHAR(255)");
            addColumnIfMissing(connection, "cpv_code", "VARCHAR(255)");
            addColumnIfMissing(connection, "bid_date", "DATE");
            addColumnIfMissing(connection, "open_date", "DATE");
            addColumnIfMissing(connection, "open_time", "TIME");
            addColumnIfMissing(connection, "cnst_start", "DATE");
            addColumnIfMissing(connection, "cnst_end", "DATE");
            addColumnIfMissing(connection, "eval_end", "DATE");
            addColumnIfMissing(connection, "subm_loc", "VARCHAR(255)");
            addColumnIfMissing(connection, "warr_dur", "VARCHAR(255)");
            addColumnIfMissing(connection, "warr_unit", "VARCHAR(255)");
            addColumnIfMissing(connection, "contr_no", "VARCHAR(255)");
            addColumnIfMissing(connection, "contr_date", "DATE");
            addColumnIfMissing(connection, "requester_id", "BLOB");
            addColumnIfMissing(connection, "cat", "VARCHAR(255)");
            addColumnIfMissing(connection, "hierarchy_level_count", "INTEGER NOT NULL DEFAULT 0");
            if (tableExists(connection, "gaeb_editor_position")) {
                addColumnIfMissing(connection, "gaeb_editor_position", "internal_unit", "VARCHAR(20)");
                addColumnIfMissing(connection, "gaeb_editor_position", "internal_service_number", "VARCHAR(50)");
                addColumnIfMissing(connection, "gaeb_editor_position", "hierarchy_stage", "BOOLEAN");
            }

            backfillLegacyRows(connection);
            removeColumnIfExists(connection, "working_content");
            removeColumnIfExists(connection, "working_checksum_sha256");
            removeColumnIfExists(connection, "working_updated_at");
            statement.execute("""
                    CREATE UNIQUE INDEX IF NOT EXISTS uq_gaeb_document_project_number
                    ON gaeb_document(project_number)
                    """);
        }
    }

    private boolean tableExists(Connection connection, String table) throws SQLException {
        try (var statement = connection.prepareStatement(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?")) {
            statement.setString(1, table);
            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private void addColumnIfMissing(Connection connection, String column, String definition) throws SQLException {
        addColumnIfMissing(connection, "gaeb_document", column, definition);
    }

    private void addColumnIfMissing(Connection connection, String table, String column, String definition) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet columns = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (columns.next()) {
                if (column.equalsIgnoreCase(columns.getString("name"))) {
                    return;
                }
            }
        }
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        }
    }

    private void removeColumnIfExists(Connection connection, String column) throws SQLException {
        boolean exists = false;
        try (Statement statement = connection.createStatement();
             ResultSet columns = statement.executeQuery("PRAGMA table_info(gaeb_document)")) {
            while (columns.next()) {
                if (column.equalsIgnoreCase(columns.getString("name"))) {
                    exists = true;
                    break;
                }
            }
        }
        if (exists) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("ALTER TABLE gaeb_document DROP COLUMN " + column);
            }
        }
    }

    private void backfillLegacyRows(Connection connection) throws SQLException {
        List<LegacyDocument> legacyDocuments = new ArrayList<>();
        try (Statement query = connection.createStatement();
             ResultSet rows = query.executeQuery("""
                     SELECT id, original_filename, original_checksum_sha256
                     FROM gaeb_document
                     WHERE project_number IS NULL OR project_number = ''
                     """);
             Statement update = connection.createStatement()) {
            while (rows.next()) {
                byte[] id = rows.getBytes("id");
                String rowId = id == null
                        ? rows.getString("id")
                        : HexFormat.of().formatHex(id);
                String projectNumber = "LEGACY-" + HexFormat.of().formatHex(
                        id == null ? rowId.getBytes(StandardCharsets.UTF_8) : id);
                String originalFilename = rows.getString("original_filename");
                String workingFilename = originalFilename == null || originalFilename.isBlank()
                        ? "legacy-working.xml"
                        : originalFilename + ".working";
                legacyDocuments.add(new LegacyDocument(
                        rowId, id != null, projectNumber, workingFilename));
            }
        }
        try (Statement update = connection.createStatement()) {
            for (LegacyDocument document : legacyDocuments) {
                String whereId = document.binaryId()
                        ? "X'" + document.id() + "'"
                        : "'" + document.id().replace("'", "''") + "'";
                update.execute("""
                        UPDATE gaeb_document
                        SET project_number = '%s',
                            source = COALESCE(source, 'upload'),
                            is_editable = COALESCE(is_editable, TRUE),
                            working_filename = COALESCE(working_filename, '%s')
                        WHERE id = %s
                        """.formatted(
                        document.projectNumber().replace("'", "''"),
                        document.workingFilename().replace("'", "''"),
                        whereId));
            }
        }
        try (Statement update = connection.createStatement()) {
            update.execute("""
                    UPDATE gaeb_document
                    SET source = COALESCE(source, 'upload'),
                        is_editable = COALESCE(is_editable, TRUE),
                        working_filename = COALESCE(working_filename, 'legacy-working.xml')
                    """);
        }
    }

    private record LegacyDocument(String id,
                                  boolean binaryId,
                                  String projectNumber,
                                  String workingFilename) {
    }
}
