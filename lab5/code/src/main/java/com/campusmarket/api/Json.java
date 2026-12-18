package com.campusmarket.api;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 只用 JDK 实现的严格 JSON 解析与输出。
 *
 * <p>解析结果：对象为 LinkedHashMap，数组为 ArrayList，字符串为 String，数字为 BigDecimal，
 * true/false 为 Boolean，null 为 {@link #NULL}。正文不是合法的 UTF-8、语法错误、
 * 对象里有重复字段或嵌套过深时抛出 {@link SyntaxException}，HTTP 入口返回 400。
 */
final class Json {

  /** JSON 中的 null。 */
  static final Object NULL = Special.NULL;

  /** 语法合法但位数过多、无法换算的数字，按取值不合规处理。 */
  static final Object UNREPRESENTABLE_NUMBER = Special.UNREPRESENTABLE_NUMBER;

  private static final int MAX_DEPTH = 64;
  private static final int MAX_NUMBER_LENGTH = 400;

  private final String text;
  private int pos;

  private Json(String text) {
    this.text = text;
  }

  /**
   * 解析 UTF-8 编码的 JSON 文本。
   *
   * @param utf8 请求正文
   * @return 解析结果
   * @throws SyntaxException 不是合法 JSON 时
   */
  static Object parse(byte[] utf8) throws SyntaxException {
    String text;
    try {
      text = StandardCharsets.UTF_8.newDecoder()
          .onMalformedInput(CodingErrorAction.REPORT)
          .onUnmappableCharacter(CodingErrorAction.REPORT)
          .decode(ByteBuffer.wrap(utf8)).toString();
    } catch (CharacterCodingException e) {
      throw new SyntaxException("正文不是合法的 UTF-8");
    }
    Json parser = new Json(text);
    parser.skipWhitespace();
    Object value = parser.readValue(0);
    parser.skipWhitespace();
    if (parser.pos != text.length()) {
      throw parser.error("JSON 值之后还有多余内容");
    }
    return value;
  }

  /**
   * 输出为紧凑的 JSON 文本。支持 Map、List、String、Number、Boolean 和 null。
   *
   * @param value 要输出的值
   * @return JSON 文本
   */
  static String write(Object value) {
    StringBuilder out = new StringBuilder();
    writeValue(out, value);
    return out.toString();
  }

  private Object readValue(int depth) throws SyntaxException {
    if (pos >= text.length()) {
      throw error("JSON 不完整");
    }
    char c = text.charAt(pos);
    switch (c) {
      case '{':
        return readObject(depth + 1);
      case '[':
        return readArray(depth + 1);
      case '"':
        return readString();
      case 't':
        return readLiteral("true", Boolean.TRUE);
      case 'f':
        return readLiteral("false", Boolean.FALSE);
      case 'n':
        return readLiteral("null", NULL);
      default:
        if (c == '-' || c >= '0' && c <= '9') {
          return readNumber();
        }
        throw error("无法识别的 JSON 值");
    }
  }

  private Map<String, Object> readObject(int depth) throws SyntaxException {
    checkDepth(depth);
    pos++;
    Map<String, Object> object = new LinkedHashMap<>();
    skipWhitespace();
    if (peek() == '}') {
      pos++;
      return object;
    }
    while (true) {
      skipWhitespace();
      if (peek() != '"') {
        throw error("对象的字段名必须是字符串");
      }
      final String key = readString();
      skipWhitespace();
      expect(':');
      skipWhitespace();
      Object value = readValue(depth);
      if (object.containsKey(key)) {
        throw error("对象中出现重复字段");
      }
      object.put(key, value);
      skipWhitespace();
      char c = peek();
      pos++;
      if (c == '}') {
        return object;
      }
      if (c != ',') {
        throw error("对象缺少逗号或右花括号");
      }
    }
  }

  private List<Object> readArray(int depth) throws SyntaxException {
    checkDepth(depth);
    pos++;
    List<Object> array = new ArrayList<>();
    skipWhitespace();
    if (peek() == ']') {
      pos++;
      return array;
    }
    while (true) {
      skipWhitespace();
      array.add(readValue(depth));
      skipWhitespace();
      char c = peek();
      pos++;
      if (c == ']') {
        return array;
      }
      if (c != ',') {
        throw error("数组缺少逗号或右方括号");
      }
    }
  }

  private String readString() throws SyntaxException {
    pos++;
    StringBuilder value = new StringBuilder();
    while (true) {
      if (pos >= text.length()) {
        throw error("字符串没有结束");
      }
      char c = text.charAt(pos++);
      if (c == '"') {
        return value.toString();
      }
      if (c < 0x20) {
        throw error("字符串中的控制字符必须转义");
      }
      if (c != '\\') {
        value.append(c);
        continue;
      }
      if (pos >= text.length()) {
        throw error("字符串没有结束");
      }
      char escape = text.charAt(pos++);
      switch (escape) {
        case '"', '\\', '/' -> value.append(escape);
        case 'b' -> value.append('\b');
        case 'f' -> value.append('\f');
        case 'n' -> value.append('\n');
        case 'r' -> value.append('\r');
        case 't' -> value.append('\t');
        case 'u' -> value.append(readHex());
        default -> throw error("无效的转义字符");
      }
    }
  }

  private char readHex() throws SyntaxException {
    if (pos + 4 > text.length()) {
      throw error("\\u 转义不完整");
    }
    int code = 0;
    for (int i = 0; i < 4; i++) {
      int digit = Character.digit(text.charAt(pos++), 16);
      if (digit < 0) {
        throw error("\\u 转义必须是 4 位十六进制数");
      }
      code = code * 16 + digit;
    }
    return (char) code;
  }

  private Object readNumber() throws SyntaxException {
    final int start = pos;
    if (peek() == '-') {
      pos++;
    }
    if (peek() == '0') {
      pos++;
    } else if (isDigit(peek())) {
      skipDigits();
    } else {
      throw error("数字格式不正确");
    }
    if (peek() == '.') {
      pos++;
      if (!isDigit(peek())) {
        throw error("小数点后必须有数字");
      }
      skipDigits();
    }
    if (peek() == 'e' || peek() == 'E') {
      pos++;
      if (peek() == '+' || peek() == '-') {
        pos++;
      }
      if (!isDigit(peek())) {
        throw error("指数部分必须有数字");
      }
      skipDigits();
    }
    String literal = text.substring(start, pos);
    if (literal.length() > MAX_NUMBER_LENGTH) {
      return UNREPRESENTABLE_NUMBER;
    }
    try {
      return new BigDecimal(literal);
    } catch (NumberFormatException e) {
      // 例如 1e9999999999：语法正确，但指数超出 BigDecimal 的范围
      return UNREPRESENTABLE_NUMBER;
    }
  }

  private Object readLiteral(String word, Object value) throws SyntaxException {
    if (!text.startsWith(word, pos)) {
      throw error("无法识别的 JSON 值");
    }
    pos += word.length();
    return value;
  }

  private void skipDigits() {
    while (isDigit(peek())) {
      pos++;
    }
  }

  private void skipWhitespace() {
    while (pos < text.length()) {
      char c = text.charAt(pos);
      if (c != ' ' && c != '\t' && c != '\n' && c != '\r') {
        return;
      }
      pos++;
    }
  }

  private void expect(char c) throws SyntaxException {
    if (peek() != c) {
      throw error("缺少 " + c);
    }
    pos++;
  }

  private char peek() {
    return pos < text.length() ? text.charAt(pos) : '\0';
  }

  private void checkDepth(int depth) throws SyntaxException {
    if (depth > MAX_DEPTH) {
      throw error("JSON 嵌套层数超过 " + MAX_DEPTH);
    }
  }

  private SyntaxException error(String message) {
    return new SyntaxException(message + "（位置 " + pos + "）");
  }

  private static boolean isDigit(char c) {
    return c >= '0' && c <= '9';
  }

  private static void writeValue(StringBuilder out, Object value) {
    if (value == null || value == NULL) {
      out.append("null");
    } else if (value instanceof String s) {
      writeString(out, s);
    } else if (value instanceof Boolean || value instanceof Number) {
      out.append(value instanceof BigDecimal d ? d.toPlainString() : value.toString());
    } else if (value instanceof Map<?, ?> map) {
      out.append('{');
      boolean first = true;
      for (Map.Entry<?, ?> entry : map.entrySet()) {
        if (!first) {
          out.append(',');
        }
        first = false;
        writeString(out, String.valueOf(entry.getKey()));
        out.append(':');
        writeValue(out, entry.getValue());
      }
      out.append('}');
    } else if (value instanceof List<?> list) {
      out.append('[');
      for (int i = 0; i < list.size(); i++) {
        if (i > 0) {
          out.append(',');
        }
        writeValue(out, list.get(i));
      }
      out.append(']');
    } else {
      throw new IllegalArgumentException("不支持输出为 JSON 的类型：" + value.getClass());
    }
  }

  private static void writeString(StringBuilder out, String s) {
    out.append('"');
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      switch (c) {
        case '"' -> out.append("\\\"");
        case '\\' -> out.append("\\\\");
        case '\n' -> out.append("\\n");
        case '\r' -> out.append("\\r");
        case '\t' -> out.append("\\t");
        case '\b' -> out.append("\\b");
        case '\f' -> out.append("\\f");
        default -> {
          if (c < 0x20 || c == 0x7f || (Character.isSurrogate(c) && !isPaired(s, i))) {
            out.append(String.format("\\u%04x", (int) c));
          } else {
            out.append(c);
          }
        }
      }
    }
    out.append('"');
  }

  /** 判断位置 i 上的代理字符是否属于一个完整的代理对。 */
  private static boolean isPaired(String s, int i) {
    char c = s.charAt(i);
    if (Character.isHighSurrogate(c)) {
      return i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i + 1));
    }
    return i > 0 && Character.isHighSurrogate(s.charAt(i - 1));
  }

  private enum Special {
    NULL,
    UNREPRESENTABLE_NUMBER
  }

  /**
   * 正文不是合法 JSON。
   */
  static final class SyntaxException extends Exception {

    private static final long serialVersionUID = 1L;

    SyntaxException(String message) {
      super(message);
    }
  }
}
