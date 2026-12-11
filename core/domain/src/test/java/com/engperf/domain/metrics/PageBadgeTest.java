package com.engperf.domain.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class PageBadgeTest {

  @Test
  void scoresRunFromBaixoOneToEliteFour() {
    assertThat(Tier.ELITE.score()).isEqualTo(4);
    assertThat(Tier.BAIXO.score()).isEqualTo(1);
    assertThat(Tier.ofScore(3)).isEqualTo(Tier.ALTO);
    assertThat(Tier.ofScore(0)).isEqualTo(Tier.BAIXO);
    assertThat(Tier.ofScore(9)).isEqualTo(Tier.ELITE);
  }

  @Test
  void averageIsRoundedDown() {
    // (4 + 4 + 4 + 3) / 4 = 3,75 → Alto, não Elite.
    assertThat(PageBadge.of(List.of(Tier.ELITE, Tier.ELITE, Tier.ELITE, Tier.ALTO)))
        .contains(Tier.ALTO);
    // (3 + 2) / 2 = 2,5 → Médio.
    assertThat(PageBadge.of(List.of(Tier.ALTO, Tier.MEDIO))).contains(Tier.MEDIO);
  }

  @Test
  void neverMoreThanOneTierAboveTheWorstMetric() {
    // (4 + 4 + 4 + 1) / 4 = 3,25 → Alto pela média, mas o pior é Baixo: teto em Médio.
    assertThat(PageBadge.of(List.of(Tier.ELITE, Tier.ELITE, Tier.ELITE, Tier.BAIXO)))
        .contains(Tier.MEDIO);
  }

  @Test
  void allEqualTiersKeepThatTier() {
    assertThat(PageBadge.of(List.of(Tier.ELITE, Tier.ELITE))).contains(Tier.ELITE);
    assertThat(PageBadge.of(List.of(Tier.BAIXO, Tier.BAIXO, Tier.BAIXO))).contains(Tier.BAIXO);
  }

  @Test
  void fewerThanTwoGradedMetricsGiveNoBadge() {
    assertThat(PageBadge.of(List.of())).isEmpty();
    assertThat(PageBadge.of(List.of(Tier.ELITE))).isEmpty();
  }
}
