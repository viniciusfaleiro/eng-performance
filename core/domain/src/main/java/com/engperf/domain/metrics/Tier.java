package com.engperf.domain.metrics;

/**
 * Benchmark classification of a metric value. Only metrics carrying {@link TierBands} classify;
 * others have no tier. The bands are direction-aware.
 */
public enum Tier {
  ELITE,
  ALTO,
  MEDIO,
  BAIXO;

  /** The tier as a number, for averaging: Elite 4, Alto 3, Médio 2, Baixo 1. */
  public int score() {
    return values().length - ordinal();
  }

  /** The tier a {@link #score()} stands for; scores outside 1..4 are clamped to the nearest. */
  public static Tier ofScore(int score) {
    int clamped = Math.max(1, Math.min(values().length, score));
    return values()[values().length - clamped];
  }

  /**
   * Classifies {@code value} against {@code bands}, respecting {@code direction}. Higher-is-better
   * uses {@code >=} boundaries; lower-is-better uses {@code <=} boundaries.
   */
  public static Tier of(double value, TierBands bands, Direction direction) {
    if (direction == Direction.HIGHER_BETTER) {
      if (value >= bands.elite()) {
        return ELITE;
      }
      if (value >= bands.alto()) {
        return ALTO;
      }
      if (value >= bands.medio()) {
        return MEDIO;
      }
      return BAIXO;
    }
    if (value <= bands.elite()) {
      return ELITE;
    }
    if (value <= bands.alto()) {
      return ALTO;
    }
    if (value <= bands.medio()) {
      return MEDIO;
    }
    return BAIXO;
  }
}
