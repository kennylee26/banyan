package cn.kennylee.banyan.thirdparty.json;

import java.util.Objects;

/**
 * 一个第三方的 JSON 约定。
 *
 * <p>按第三方生效，不影响其它第三方。一个应用内对接多家命名风格不同的第三方时，
 * 各自按自己的约定序列化与反序列化。</p>
 *
 * <p>不可变：每个设置方法返回新实例，可安全缓存复用。约定只作用于按 JSON 形态
 * 序列化与反序列化的内容；Map 的键原样输出，原始文本不序列化。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class JsonOptions {

    /** 默认约定。 */
    private static final JsonOptions DEFAULTS = new JsonOptions(
            PropertyNaming.asIs(), null, false, false, false, KeyOrdering.INSERTION);

    /** 命名策略。 */
    private final PropertyNaming naming;

    /** 日期时间格式；为 null 表示 ISO-8601。 */
    private final String dateTimePattern;

    /** 是否输出 null 值的属性。 */
    private final boolean includeNulls;

    /** 反序列化时遇到未知字段是否报错。 */
    private final boolean failOnUnknownProperties;

    /** 超出安全整数范围的长整数是否输出为字符串。 */
    private final boolean longAsString;

    /** 属性与 Map 键的排序方式。 */
    private final KeyOrdering keyOrdering;

    private JsonOptions(PropertyNaming naming, String dateTimePattern, boolean includeNulls,
                        boolean failOnUnknownProperties, boolean longAsString,
                        KeyOrdering keyOrdering) {
        this.naming = naming;
        this.dateTimePattern = dateTimePattern;
        this.includeNulls = includeNulls;
        this.failOnUnknownProperties = failOnUnknownProperties;
        this.longAsString = longAsString;
        this.keyOrdering = keyOrdering;
    }

    /**
     * 默认约定：属性名保持 Java 原名、日期时间按 ISO-8601、null 值的属性不输出、
     * 未知字段忽略不报错、长整数按数字输出。
     *
     * @return 默认约定
     */
    public static JsonOptions defaults() {
        return DEFAULTS;
    }

    /**
     * 设置命名策略。
     *
     * @param naming 命名策略，非空
     * @return 新的约定
     */
    public JsonOptions naming(PropertyNaming naming) {
        Objects.requireNonNull(naming, "命名策略不能为空");
        return new JsonOptions(naming, dateTimePattern, includeNulls, failOnUnknownProperties,
                longAsString, keyOrdering);
    }

    /**
     * 设置日期时间格式。空白字符串视为未配置。
     *
     * @param pattern 日期时间格式，如 {@code yyyy-MM-dd HH:mm:ss}
     * @return 新的约定
     */
    public JsonOptions dateTimePattern(String pattern) {
        String effective = pattern == null || pattern.isBlank() ? null : pattern;
        return new JsonOptions(naming, effective, includeNulls, failOnUnknownProperties,
                longAsString, keyOrdering);
    }

    /**
     * 设置是否输出 null 值的属性。
     *
     * @param includeNulls true 表示输出
     * @return 新的约定
     */
    public JsonOptions includeNulls(boolean includeNulls) {
        return new JsonOptions(naming, dateTimePattern, includeNulls, failOnUnknownProperties,
                longAsString, keyOrdering);
    }

    /**
     * 设置反序列化时遇到未知字段是否报错。
     *
     * @param failOnUnknownProperties true 表示报错
     * @return 新的约定
     */
    public JsonOptions failOnUnknownProperties(boolean failOnUnknownProperties) {
        return new JsonOptions(naming, dateTimePattern, includeNulls, failOnUnknownProperties,
                longAsString, keyOrdering);
    }

    /**
     * 设置超出安全整数范围的长整数是否输出为字符串。
     *
     * @param longAsString true 表示输出为字符串
     * @return 新的约定
     */
    public JsonOptions longAsString(boolean longAsString) {
        return new JsonOptions(naming, dateTimePattern, includeNulls, failOnUnknownProperties,
                longAsString, keyOrdering);
    }

    /**
     * 设置属性与 Map 键的排序方式。签名覆盖序列化后的 JSON 时，键序是签名输入的一部分。
     *
     * @param keyOrdering 排序方式，非空
     * @return 新的约定
     */
    public JsonOptions keyOrdering(KeyOrdering keyOrdering) {
        Objects.requireNonNull(keyOrdering, "排序方式不能为空");
        return new JsonOptions(naming, dateTimePattern, includeNulls, failOnUnknownProperties,
                longAsString, keyOrdering);
    }

    /**
     * 获取属性与 Map 键的排序方式。
     *
     * @return 排序方式
     */
    public KeyOrdering getKeyOrdering() {
        return keyOrdering;
    }

    /**
     * 获取命名策略。
     *
     * @return 命名策略
     */
    public PropertyNaming getNaming() {
        return naming;
    }

    /**
     * 获取日期时间格式。
     *
     * @return 日期时间格式；未配置时为 null，表示 ISO-8601
     */
    public String getDateTimePattern() {
        return dateTimePattern;
    }

    /**
     * 是否输出 null 值的属性。
     *
     * @return true 表示输出
     */
    public boolean isIncludeNulls() {
        return includeNulls;
    }

    /**
     * 反序列化时遇到未知字段是否报错。
     *
     * @return true 表示报错
     */
    public boolean isFailOnUnknownProperties() {
        return failOnUnknownProperties;
    }

    /**
     * 超出安全整数范围的长整数是否输出为字符串。
     *
     * @return true 表示输出为字符串
     */
    public boolean isLongAsString() {
        return longAsString;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof JsonOptions that)) {
            return false;
        }
        return includeNulls == that.includeNulls
                && failOnUnknownProperties == that.failOnUnknownProperties
                && longAsString == that.longAsString
                && keyOrdering == that.keyOrdering
                && naming.equals(that.naming)
                && Objects.equals(dateTimePattern, that.dateTimePattern);
    }

    @Override
    public int hashCode() {
        return Objects.hash(naming, dateTimePattern, includeNulls, failOnUnknownProperties,
                longAsString, keyOrdering);
    }

    @Override
    public String toString() {
        return "JsonOptions{naming=" + naming + ", dateTimePattern=" + dateTimePattern
                + ", includeNulls=" + includeNulls
                + ", failOnUnknownProperties=" + failOnUnknownProperties
                + ", longAsString=" + longAsString
                + ", keyOrdering=" + keyOrdering + '}';
    }
}
