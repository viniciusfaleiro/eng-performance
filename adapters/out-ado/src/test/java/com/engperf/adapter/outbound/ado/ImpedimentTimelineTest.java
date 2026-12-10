package com.engperf.adapter.outbound.ado;

import static org.assertj.core.api.Assertions.assertThat;

import com.engperf.domain.config.ImpedimentConvention;
import com.engperf.domain.metrics.Interval;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * O board do time não tem coluna de bloqueio: o sinal é o campo Picklist de impedimento, e o valor
 * escolhido nele é o motivo. Estes testes fixam o que conta como impedido, de quando a quando, e de
 * quem é o motivo — tudo lido do mesmo histórico de {@code updates} que as transições de estado já
 * usam, sem nenhuma chamada a mais.
 */
class ImpedimentTimelineTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Instant T0 = Instant.parse("2026-09-01T00:00:00Z");
  private static final Instant NOW = Instant.parse("2026-09-10T00:00:00Z");
  private static final ImpedimentConvention CONVENTION =
      new ImpedimentConvention("Custom.impediment, Custom.Impedimento");
  private static final List<Interval> EVERYTHING =
      List.of(new Interval(T0.toEpochMilli(), NOW.toEpochMilli()));

  @Test
  void theFieldValueMarksTimeAndNamesTheReason() {
    ImpedimentTimeline t =
        timeline(field(h(0), "", "Infra"), field(h(10), "Infra", "None"), CONVENTION);

    assertThat(t.isEmpty()).isFalse();
    assertThat(t.overlapMs(T0, NOW)).isEqualTo(10 * 3_600_000L);
    assertThat(t.hoursByReason(EVERYTHING)).containsExactly(Map.entry("infra", 10.0));
    assertThat(t.label("infra")).isEqualTo("Infra");
  }

  @Test
  void clearingTheFieldToBlankAlsoEndsTheImpediment() {
    ImpedimentTimeline t =
        timeline(field(h(2), "", "Cliente"), field(h(6), "Cliente", ""), CONVENTION);

    assertThat(t.overlapMs(T0, NOW)).isEqualTo(4 * 3_600_000L);
    assertThat(t.hoursByReason(EVERYTHING)).containsExactly(Map.entry("cliente", 4.0));
  }

  /**
   * Troca direta de valor: o item segue impedido sem interrupção, e cada trecho fica com o motivo
   * que valia nele.
   */
  @Test
  void aChangedValueSplitsTheStretchByValue() {
    ImpedimentTimeline t =
        timeline(
            field(h(0), "", "Infra"),
            field(h(6), "Infra", "Cliente"),
            field(h(10), "Cliente", "None"),
            CONVENTION);

    assertThat(t.hoursByReason(EVERYTHING))
        .containsOnly(Map.entry("infra", 6.0), Map.entry("cliente", 4.0));
    assertThat(t.blocked()).hasSize(1);
    assertThat(t.overlapMs(T0, NOW)).isEqualTo(10 * 3_600_000L);
  }

  @Test
  void severalBlocksOfTheSameReasonAddUp() {
    ImpedimentTimeline t =
        timeline(
            field(h(0), "", "Infra"),
            field(h(2), "Infra", ""),
            field(h(20), "", "Infra"),
            field(h(23), "Infra", ""),
            CONVENTION);

    assertThat(t.hoursByReason(EVERYTHING)).containsExactly(Map.entry("infra", 5.0));
    assertThat(t.blocked()).hasSize(2);
  }

  @Test
  void theSameReasonWrittenDifferentlyIsOneReason() {
    ImpedimentTimeline t =
        timeline(
            field(h(0), "", "Infra"),
            field(h(1), "Infra", " infra "),
            field(h(3), " infra ", ""),
            CONVENTION);

    assertThat(t.hoursByReason(EVERYTHING)).containsExactly(Map.entry("infra", 3.0));
    assertThat(t.label("infra")).isEqualTo("Infra"); // a primeira grafia vista
  }

  /** O campo nunca produz o balde reservado da leitura: um valor com "?" vira outra chave. */
  @Test
  void aValueNeverCollidesWithTheReservedBucket() {
    ImpedimentTimeline t = timeline(field(h(0), "", "?"), field(h(2), "?", ""), CONVENTION);

    assertThat(t.hoursByReason(EVERYTHING)).containsExactly(Map.entry("-", 2.0));
    assertThat(t.label("-")).isEqualTo("?");
  }

  /** Tag não é mais sinal: um item só com a tag antiga não está impedido. */
  @Test
  void tagsAreNotASignal() {
    ImpedimentTimeline t =
        timeline(
            tags(h(0), "", "Impedimento:infra"), tags(h(3), "Impedimento:infra", ""), CONVENTION);

    assertThat(t.isEmpty()).isTrue();
  }

  @Test
  void aFieldSetToNoneOrBlankIsNotImpeded() {
    assertThat(timeline(field(h(0), "", "None"), field(h(3), "None", ""), CONVENTION).isEmpty())
        .isTrue();
    assertThat(ImpedimentTimeline.set("none")).isFalse();
    assertThat(ImpedimentTimeline.set("NONE")).isFalse();
    assertThat(ImpedimentTimeline.set("  ")).isFalse();
    assertThat(ImpedimentTimeline.set("Dependência externa")).isTrue();
  }

  /**
   * O valor já em vigor quando o histórico começa foi escolhido antes de alguém editar: ler só o
   * {@code newValue} dataria o impedimento no instante em que ele foi <em>retirado</em>.
   */
  @Test
  void aValueAlreadyInForceCountsFromTheStartOfTheHistory() {
    ImpedimentTimeline t =
        timeline(field(h(0), "Infra", "Infra"), field(h(8), "Infra", ""), CONVENTION);

    assertThat(t.hoursByReason(EVERYTHING)).containsExactly(Map.entry("infra", 8.0));
  }

  /** Valor ainda em vigor na última revisão corre até agora — a mesma ponta aberta do estado. */
  @Test
  void aValueStillInForceRunsToNow() {
    ImpedimentTimeline t = timeline(field(h(0), "", "Infra"), CONVENTION);

    assertThat(t.overlapMs(T0, NOW)).isEqualTo(9 * 24 * 3_600_000L);
  }

  /** A revisão vigente vem com o sentinela {@code 9999-01-01} e é datada pelo ChangedDate. */
  @Test
  void theOpenRevisionIsDatedByChangedDate() {
    JsonNode updates =
        updates(
            field(h(0), "", "Infra"),
            raw(
                "9999-01-01T00:00:00Z",
                "\"Custom.impediment\":{\"oldValue\":\"Infra\",\"newValue\":\"\"}"));

    ImpedimentTimeline t =
        ImpedimentTimeline.of("x", updates, CONVENTION, Instant.parse("2026-09-01T05:00:00Z"), NOW);

    assertThat(t.overlapMs(T0, NOW)).isEqualTo(5 * 3_600_000L);
  }

  @Test
  void anEmptyConventionRecognisesNothing() {
    ImpedimentTimeline t =
        timeline(
            field(h(0), "", "Infra"), field(h(5), "Infra", "None"), ImpedimentConvention.off());

    assertThat(t.isEmpty()).isTrue();
    assertThat(t.overlapMs(T0, NOW)).isZero();
    assertThat(t.hoursByReason(EVERYTHING)).isEmpty();
  }

  /** Só o campo configurado é lido: outro reference name não impede. */
  @Test
  void onlyTheConfiguredFieldIsRead() {
    ImpedimentTimeline t =
        timeline(
            field(h(0), "", "Infra"),
            field(h(5), "Infra", "None"),
            new ImpedimentConvention("Custom.Bloqueio"));

    assertThat(t.isEmpty()).isTrue();
  }

  /** Impedimento fora das janelas contadas (backlog, por exemplo) não entra na quebra. */
  @Test
  void onlyImpedimentInsideTheCountedWindowsIsAttributed() {
    ImpedimentTimeline t =
        timeline(field(h(0), "", "Infra"), field(h(10), "Infra", ""), CONVENTION);

    List<Interval> window = List.of(new Interval(h(6).toEpochMilli(), h(8).toEpochMilli()));

    assertThat(t.hoursByReason(window)).containsExactly(Map.entry("infra", 2.0));
  }

  /** A invariante: a soma dos motivos é exatamente o tempo impedido. */
  @Test
  void theReasonsOfAnItemSumToItsImpededTime() {
    ImpedimentTimeline t =
        timeline(
            field(h(0), "", "Infra"),
            field(h(4), "Infra", "Cliente"),
            field(h(9), "Cliente", "None"),
            field(h(12), "None", "Aprovação"),
            CONVENTION);

    double sum =
        t.hoursByReason(EVERYTHING).values().stream().mapToDouble(Double::doubleValue).sum();

    assertThat(sum).isEqualTo(t.overlapMs(T0, NOW) / 3_600_000.0);
  }

  // ---- vários campos ----

  /** O Core Card só usa {@code Custom.Impedimento}: o segundo campo da lista também é sinal. */
  @Test
  void anItemWithOnlyTheSecondFieldIsImpeded() {
    ImpedimentTimeline t =
        timeline(second(h(0), "None", "Parceiro"), second(h(5), "Parceiro", "None"), CONVENTION);

    assertThat(t.overlapMs(T0, NOW)).isEqualTo(5 * 3_600_000L);
    assertThat(t.hoursByReason(EVERYTHING)).containsExactly(Map.entry("parceiro", 5.0));
  }

  /**
   * O histórico real da Plataforma: None → Parceiro → Infra → Parceiro, sem sair do impedimento.
   */
  @Test
  void anItemWithOnlyTheFirstFieldFollowsEachValue() {
    ImpedimentTimeline t =
        timeline(
            field(h(0), "None", "Parceiro"),
            field(h(2), "Parceiro", "Infra"),
            field(h(5), "Infra", "Parceiro"),
            field(h(6), "Parceiro", "None"),
            CONVENTION);

    assertThat(t.hoursByReason(EVERYTHING))
        .containsOnly(Map.entry("parceiro", 3.0), Map.entry("infra", 3.0));
    assertThat(t.blocked()).hasSize(1);
  }

  /**
   * Os dois campos setados ao mesmo tempo: o primeiro da lista dá o motivo, e as horas contam uma
   * vez só. Quando ele é limpo, o segundo assume o trecho seguinte.
   */
  @Test
  void whenBothFieldsAreSetTheFirstOfTheListPrevailsWithoutDoubleCounting() {
    ImpedimentTimeline t =
        timeline(
            second(h(0), "", "Infra"),
            field(h(2), "", "Parceiro"),
            field(h(6), "Parceiro", "None"),
            second(h(8), "Infra", "None"),
            CONVENTION);

    assertThat(t.hoursByReason(EVERYTHING))
        .containsOnly(Map.entry("infra", 4.0), Map.entry("parceiro", 4.0));
    assertThat(t.overlapMs(T0, NOW)).isEqualTo(8 * 3_600_000L);
    assertThat(t.blocked()).hasSize(1);
  }

  /** A ordem da lista é a prioridade: invertida, o mesmo histórico dá o outro motivo. */
  @Test
  void theOrderOfTheListIsThePriority() {
    JsonNode a = second(h(0), "", "Infra");
    JsonNode b = field(h(0), "", "Parceiro");
    JsonNode c = field(h(4), "Parceiro", "");
    JsonNode d = second(h(4), "Infra", "");

    assertThat(timeline(a, b, c, d, CONVENTION).hoursByReason(EVERYTHING))
        .containsExactly(Map.entry("parceiro", 4.0));
    assertThat(
            timeline(a, b, c, d, new ImpedimentConvention("Custom.Impedimento, Custom.impediment"))
                .hoursByReason(EVERYTHING))
        .containsExactly(Map.entry("infra", 4.0));
  }

  /** O campo inicial de cada um vem do oldValue da sua própria primeira mudança. */
  @Test
  void eachFieldIsSeededByItsOwnFirstChange() {
    ImpedimentTimeline t =
        timeline(
            field(h(0), "", "Infra"),
            second(h(6), "Business", ""),
            field(h(8), "Infra", ""),
            CONVENTION);

    // Custom.Impedimento já estava em Business antes da primeira mudança dele: o item segue
    // impedido
    // até h(8), sempre por Infra, que vem antes na lista.
    assertThat(t.hoursByReason(EVERYTHING)).containsExactly(Map.entry("infra", 8.0));
  }

  @Test
  void fieldNamesMatchRegardlessOfLetterCase() {
    ImpedimentTimeline t =
        timeline(
            field(h(0), "", "Infra"),
            field(h(3), "Infra", "None"),
            new ImpedimentConvention("custom.IMPEDIMENT"));

    assertThat(t.hoursByReason(EVERYTHING)).containsExactly(Map.entry("infra", 3.0));
  }

  @Test
  void aListWithSpacesAndEmptyEntriesIsRead() {
    ImpedimentTimeline t =
        timeline(
            second(h(0), "", "Cyber"),
            second(h(2), "Cyber", ""),
            new ImpedimentConvention("  , Custom.impediment ,, Custom.Impedimento , "));

    assertThat(t.hoursByReason(EVERYTHING)).containsExactly(Map.entry("cyber", 2.0));
  }

  @Test
  void anEmptyListSwitchesTheSignalOff() {
    ImpedimentTimeline t =
        timeline(
            field(h(0), "", "Infra"), second(h(5), "", "Infra"), new ImpedimentConvention(" , "));

    assertThat(t.isEmpty()).isTrue();
  }

  // ---- helpers ----

  private static Instant h(int hours) {
    return T0.plusSeconds(hours * 3600L);
  }

  private static ImpedimentTimeline timeline(JsonNode a, ImpedimentConvention c) {
    return ImpedimentTimeline.of("x", updates(a), c, null, NOW);
  }

  private static ImpedimentTimeline timeline(JsonNode a, JsonNode b, ImpedimentConvention c) {
    return ImpedimentTimeline.of("x", updates(a, b), c, null, NOW);
  }

  private static ImpedimentTimeline timeline(
      JsonNode a, JsonNode b, JsonNode d, ImpedimentConvention c) {
    return ImpedimentTimeline.of("x", updates(a, b, d), c, null, NOW);
  }

  private static ImpedimentTimeline timeline(
      JsonNode a, JsonNode b, JsonNode d, JsonNode e, ImpedimentConvention c) {
    return ImpedimentTimeline.of("x", updates(a, b, d, e), c, null, NOW);
  }

  private static JsonNode field(Instant at, String from, String to) {
    return raw(at.toString(), kv("Custom.impediment", from, to));
  }

  private static JsonNode second(Instant at, String from, String to) {
    return raw(at.toString(), kv("Custom.Impedimento", from, to));
  }

  private static JsonNode tags(Instant at, String from, String to) {
    return raw(at.toString(), kv("System.Tags", from, to));
  }

  private static String kv(String field, String from, String to) {
    return "\"" + field + "\":{\"oldValue\":\"" + from + "\",\"newValue\":\"" + to + "\"}";
  }

  private static JsonNode raw(String revisedDate, String fields) {
    return json("{\"revisedDate\":\"" + revisedDate + "\",\"fields\":{" + fields + "}}");
  }

  private static JsonNode updates(JsonNode... entries) {
    StringBuilder sb = new StringBuilder("{\"value\":[");
    for (int i = 0; i < entries.length; i++) {
      sb.append(i > 0 ? "," : "").append(entries[i]);
    }
    return json(sb.append("]}").toString());
  }

  private static JsonNode json(String raw) {
    try {
      return JSON.readTree(raw);
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }
}
