package com.campusmarket.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 严格 JSON 解析：合法输入的解析结果，以及各种应返回 400 的输入。
 */
class JsonTest {

  private static Object parse(String text) throws Json.SyntaxException {
    return Json.parse(text.getBytes(StandardCharsets.UTF_8));
  }

  @Test
  void parsesObjectsWithAllValueTypes() throws Exception {
    Object value = parse(" {\"a\": [1, -2.5e1, true, false, null], \"b\": {\"c\": \"d\"}} ");
    Map<?, ?> object = (Map<?, ?>) value;
    List<?> array = (List<?>) object.get("a");
    assertEquals(new BigDecimal("1"), array.get(0));
    assertEquals(0, new BigDecimal("-25").compareTo((BigDecimal) array.get(1)));
    assertEquals(Boolean.TRUE, array.get(2));
    assertEquals(Boolean.FALSE, array.get(3));
    assertSame(Json.NULL, array.get(4));
    assertEquals(Map.of("c", "d"), object.get("b"));
  }

  @Test
  void decodesEscapesAndSurrogatePairs() throws Exception {
    assertEquals("a\"\\/\b\f\n\r\t🚀é",
        parse("\"a\\\"\\\\\\/\\b\\f\\n\\r\\t\\ud83d\\ude80\\u00e9\""));
    assertEquals("显示名", parse("\"显示名\""));
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "", " ", "{", "{\"a\":1", "{\"a\" 1}", "{a:1}", "{\"a\":1,}", "[1,]", "[1 2]",
      "{\"a\":1}x", "01", "1.", ".5", "-", "1e", "+1", "NaN", "Infinity", "tru", "nul",
      "'a'", "\"a", "\"\\x\"", "\"\\u12\"", "\"a\tb\"", "{\"a\":1,\"a\":2}",
      "{\"x\":{\"a\":1,\"a\":1}}", "{\"a\":1,\"\\u0061\":2}"})
  void rejectsBrokenJsonAndDuplicateKeys(String text) {
    assertThrows(Json.SyntaxException.class, () -> parse(text));
  }

  @Test
  void rejectsInvalidUtf8AndByteOrderMark() {
    byte[] invalid = {'"', (byte) 0xff, '"'};
    assertThrows(Json.SyntaxException.class, () -> Json.parse(invalid));
    byte[] bom = "\uFEFF{}".getBytes(StandardCharsets.UTF_8);
    assertThrows(Json.SyntaxException.class, () -> Json.parse(bom));
  }

  @Test
  void limitsNestingDepth() throws Exception {
    assertEquals(List.of(), unwrap(parse("[".repeat(64) + "]".repeat(64)), 63));
    assertThrows(Json.SyntaxException.class,
        () -> parse("[".repeat(65) + "]".repeat(65)));
  }

  @Test
  void hugeNumbersAreKeptAsUnrepresentable() throws Exception {
    assertSame(Json.UNREPRESENTABLE_NUMBER, parse("1e99999999999"));
    assertSame(Json.UNREPRESENTABLE_NUMBER, parse("1" + "0".repeat(500)));
  }

  @Test
  void writesCompactJsonWithEscapes() {
    Map<String, Object> value = new LinkedHashMap<>();
    value.put("s", "引号\"\\\n\u0001");
    value.put("n", 990L);
    value.put("b", true);
    value.put("z", null);
    value.put("l", List.of(1, "x"));
    assertEquals("{\"s\":\"引号\\\"\\\\\\n\\u0001\",\"n\":990,\"b\":true,\"z\":null,"
        + "\"l\":[1,\"x\"]}", Json.write(value));
  }

  private static Object unwrap(Object value, int levels) {
    Object current = value;
    for (int i = 0; i < levels; i++) {
      current = ((List<?>) current).get(0);
    }
    return current;
  }
}
