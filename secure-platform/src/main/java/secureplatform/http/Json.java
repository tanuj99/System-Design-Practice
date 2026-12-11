package secureplatform.http;

import java.util.regex.Pattern;

public final class Json {
    private Json() {}
    public static String field(String json, String name) { java.util.regex.Matcher m = Pattern.compile("\\\"" + Pattern.quote(name) + "\\\"\\s*:\\s*\\\"([^\\\"]*)\\\"").matcher(json); return m.find() ? m.group(1) : null; }
    public static String quote(String value) { return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }
    public static String object(String... fields) { return "{" + String.join(",", fields) + "}"; }
    public static String fieldValue(String name, String value) { return quote(name) + ":" + quote(value); }
}
