package com.engperf.adapter.outbound.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * V13 limpa o que a ingestão antiga deixou na base: os merges de teste de PR gravados como commit e
 * as regras de stage de produção coladas com quebra de linha. O reprocessamento faz upsert e não
 * apaga nada — sem a migração esses dados ficariam para sempre.
 */
@Testcontainers
class V13MigrationTest {

  @Container
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

  @Test
  void dropsPullRequestTestMergesAndNormalisesStageSpacesOnly() throws SQLException {
    flyway("12").migrate();
    try (Connection c = connect();
        Statement st = c.createStatement()) {
      st.execute(
          "INSERT INTO raw_event (id, type, occurred_at, detail) VALUES"
              + " ('commit:test-merge', 'COMMIT', now(),"
              + "   '{\"summary\":\"Merge pull request 123 from feat/x into main\"}'),"
              + " ('commit:completion', 'COMMIT', now(),"
              + "   '{\"summary\":\"Merged PR 123: nova régua\"}'),"
              + " ('commit:local-merge', 'COMMIT', now(),"
              + "   '{\"summary\":\"Merge branch ''main'' into feat/x\"}'),"
              + " ('commit:normal', 'COMMIT', now(), '{\"summary\":\"fix: ajuste\"}'),"
              + " ('pr:1', 'PR', now(),"
              + "   '{\"summary\":\"Merge pull request 9 from a into b\"}')");
      st.execute(
          "INSERT INTO repository (repo_key, project, organization, production_stage) VALUES"
              + " ('dirty', 'P', 'org', E'Deploy to   \\n  PRD'),"
              + " ('clean', 'P', 'org', 'Deploy to PRD'),"
              + " ('none', 'P', 'org', NULL)");
      st.execute(
          "INSERT INTO team (id, name, vertical_id, production_stage_override) VALUES"
              + " ('t:a', 'A', 'v:x', E'\\tProd  Stage ')");
    }

    flyway(null).migrate();

    try (Connection c = connect();
        Statement st = c.createStatement()) {
      assertThat(column(st, "SELECT id FROM raw_event ORDER BY id"))
          .as("só o merge de teste de PR sai; PR com o mesmo título não é commit e fica")
          .containsExactly("commit:completion", "commit:local-merge", "commit:normal", "pr:1");
      assertThat(
              column(
                  st, "SELECT coalesce(production_stage, '-') FROM repository ORDER BY repo_key"))
          .containsExactly("Deploy to PRD", "Deploy to PRD", "-");
      assertThat(column(st, "SELECT production_stage_override FROM team"))
          .containsExactly("Prod Stage");
    }
  }

  private static Flyway flyway(String target) {
    var config =
        Flyway.configure()
            .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
            .locations("classpath:db/migration");
    if (target != null) {
      config.target(target);
    }
    return config.load();
  }

  private static Connection connect() throws SQLException {
    return DriverManager.getConnection(
        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
  }

  private static List<String> column(Statement st, String sql) throws SQLException {
    List<String> out = new ArrayList<>();
    try (ResultSet rs = st.executeQuery(sql)) {
      while (rs.next()) {
        out.add(rs.getString(1));
      }
    }
    return out;
  }
}
