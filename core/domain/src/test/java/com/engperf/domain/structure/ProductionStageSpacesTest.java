package com.engperf.domain.structure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** A regra de stage colada com quebra de linha precisa significar o mesmo que a digitada. */
class ProductionStageSpacesTest {

  @Test
  void repositoryCollapsesWhitespaceInTheProductionStage() {
    assertThat(new Repository("r", "org", "P", null, "Deploy to   \n  PRD").productionStage())
        .isEqualTo("Deploy to PRD");
    assertThat(new Repository("r", "org", "P", null, " \n\t ").productionStage()).isNull();
    assertThat(new Repository("r", "org", "P", null, null).productionStage()).isNull();
  }

  @Test
  void teamCollapsesWhitespaceInTheStageOverride() {
    assertThat(new Team("t:a", "A", "v:x", null, "\tProd   Stage ").productionStageOverride())
        .isEqualTo("Prod Stage");
  }
}
