package cn.kennylee.banyan.thirdparty.log;

import cn.kennylee.banyan.commons.log.LoggingOptions;
import org.slf4j.event.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 交换日志的选项：脱敏、忽略、截断，以及三层日志各自的级别。
 *
 * <p>内部持有 {@link LoggingOptions} 复用其脱敏、忽略与截断配置，
 * 再叠加本模块特有的总开关、请求头层级别与报文层级别。</p>
 *
 * <p>本类不向 {@link LoggingOptions} 新增字段——那个类型已随 commons 发布并被
 * {@code spring-feign} 绑定到 yml，扩展它会改变已发布 API 的配置面。</p>
 *
 * <p>不可变：每个设置方法返回新实例。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class ExchangeLogOptions {

    /** 第三方常见的凭据头：默认脱敏，避免 DEBUG 级别下明文进日志。 */
    private static final List<String> DEFAULT_MASKED_HEADERS = List.of(
            "Authorization", "Cookie", "Set-Cookie",
            "token", "apiKey", "api-key", "privateKey", "private-key",
            "client_id", "clientId", "client_secret", "clientSecret",
            "sign", "signature", "accessToken", "access-token", "refreshToken");

    /** 常见的敏感查询参数名：默认脱敏。 */
    private static final List<String> DEFAULT_MASKED_QUERY_PARAMS = List.of(
            "sign", "signature", "token", "access_token", "accessToken",
            "apiKey", "api_key", "privateKey", "private_key",
            "client_secret", "clientSecret", "key", "secret");

    /** 常见的敏感 JSON 字段名：默认脱敏。 */
    private static final List<String> DEFAULT_MASKED_BODY_FIELDS = List.of(
            "clientSecret", "client_secret", "secret", "secretKey", "secret_key",
            "password", "passwd", "apiKey", "api_key", "privateKey", "private_key",
            "accessToken", "access_token", "refreshToken", "refresh_token",
            "cardInfo", "cardNo", "card_no", "cvv", "idCard", "id_card");

    /** 敏感值占位符。 */
    public static final String MASKED = "***";

    /** 默认选项：总开关开启，摘要 INFO，请求头与报文 DEBUG，三类脱敏全开。 */
    private static final ExchangeLogOptions DEFAULTS = new ExchangeLogOptions(
            defaultLogging(), true, Level.INFO, Level.DEBUG, Level.DEBUG,
            DEFAULT_MASKED_QUERY_PARAMS, true, DEFAULT_MASKED_BODY_FIELDS, true);

    /** 构造带扩展默认脱敏名单的日志配置。 */
    private static LoggingOptions defaultLogging() {
        LoggingOptions logging = new LoggingOptions();
        logging.setMaskedHeaders(new ArrayList<>(DEFAULT_MASKED_HEADERS));
        return logging;
    }

    /** 脱敏、忽略与截断配置。 */
    private final LoggingOptions logging;

    /** 是否输出交换日志。 */
    private final boolean enabled;

    /** 摘要层级别。 */
    private final Level summaryLevel;

    /** 请求头层级别。 */
    private final Level headerLevel;

    /** 报文层级别。 */
    private final Level bodyLevel;

    /** 需要脱敏的查询参数名。 */
    private final List<String> maskedQueryParams;

    /** 是否对请求体与响应体的敏感字段脱敏。 */
    private final boolean maskBody;

    /** 需要脱敏的 JSON 字段名。 */
    private final List<String> maskedBodyFields;

    /** 是否对完整地址里的敏感查询参数脱敏（快照与日志共用）。 */
    private final boolean maskUrl;

    private ExchangeLogOptions(LoggingOptions logging, boolean enabled, Level summaryLevel,
                               Level headerLevel, Level bodyLevel,
                               List<String> maskedQueryParams, boolean maskBody,
                               List<String> maskedBodyFields, boolean maskUrl) {
        this.logging = logging;
        this.enabled = enabled;
        this.summaryLevel = summaryLevel;
        this.headerLevel = headerLevel;
        this.bodyLevel = bodyLevel;
        this.maskedQueryParams = List.copyOf(maskedQueryParams);
        this.maskBody = maskBody;
        this.maskedBodyFields = List.copyOf(maskedBodyFields);
        this.maskUrl = maskUrl;
    }

    /**
     * 默认选项。
     *
     * @return 默认选项
     */
    public static ExchangeLogOptions defaults() {
        return DEFAULTS;
    }

    /**
     * 基于给定的脱敏配置构造选项。
     *
     * @param logging 脱敏、忽略与截断配置，非空
     * @return 新的选项
     */
    public static ExchangeLogOptions of(LoggingOptions logging) {
        Objects.requireNonNull(logging, "日志配置不能为空");
        return new ExchangeLogOptions(logging, true, Level.INFO, Level.DEBUG, Level.DEBUG,
                DEFAULT_MASKED_QUERY_PARAMS, true, DEFAULT_MASKED_BODY_FIELDS, true);
    }

    /**
     * 设置是否输出交换日志。关闭后三层都不输出。
     *
     * @param enabled true 表示输出
     * @return 新的选项
     */
    public ExchangeLogOptions enabled(boolean enabled) {
        return new ExchangeLogOptions(logging, enabled, summaryLevel, headerLevel, bodyLevel,
                maskedQueryParams, maskBody, maskedBodyFields, maskUrl);
    }

    /**
     * 设置摘要层级别。
     *
     * @param level 级别，非空
     * @return 新的选项
     */
    public ExchangeLogOptions summaryLevel(Level level) {
        return new ExchangeLogOptions(logging, enabled,
                Objects.requireNonNull(level, "摘要层级别不能为空"), headerLevel, bodyLevel,
                maskedQueryParams, maskBody, maskedBodyFields, maskUrl);
    }

    /**
     * 设置请求头层级别。
     *
     * @param level 级别，非空
     * @return 新的选项
     */
    public ExchangeLogOptions headerLevel(Level level) {
        return new ExchangeLogOptions(logging, enabled, summaryLevel,
                Objects.requireNonNull(level, "请求头层级别不能为空"), bodyLevel,
                maskedQueryParams, maskBody, maskedBodyFields, maskUrl);
    }

    /**
     * 设置报文层级别。调到 INFO 即报文常开。
     *
     * @param level 级别，非空
     * @return 新的选项
     */
    public ExchangeLogOptions bodyLevel(Level level) {
        return new ExchangeLogOptions(logging, enabled, summaryLevel, headerLevel,
                Objects.requireNonNull(level, "报文层级别不能为空"),
                maskedQueryParams, maskBody, maskedBodyFields, maskUrl);
    }

    /**
     * 设置需要脱敏的查询参数名。
     *
     * @param maskedQueryParams 查询参数名列表，非空
     * @return 新的选项
     */
    public ExchangeLogOptions maskedQueryParams(List<String> maskedQueryParams) {
        Objects.requireNonNull(maskedQueryParams, "脱敏查询参数名单不能为空");
        return new ExchangeLogOptions(logging, enabled, summaryLevel, headerLevel, bodyLevel,
                maskedQueryParams, maskBody, maskedBodyFields, maskUrl);
    }

    /**
     * 设置是否对请求体与响应体的敏感字段脱敏，默认开启。
     *
     * @param maskBody true 表示脱敏
     * @return 新的选项
     */
    public ExchangeLogOptions maskBody(boolean maskBody) {
        return new ExchangeLogOptions(logging, enabled, summaryLevel, headerLevel, bodyLevel,
                maskedQueryParams, maskBody, maskedBodyFields, maskUrl);
    }

    /**
     * 设置需要脱敏的 JSON 字段名。
     *
     * @param maskedBodyFields JSON 字段名列表，非空
     * @return 新的选项
     */
    public ExchangeLogOptions maskedBodyFields(List<String> maskedBodyFields) {
        Objects.requireNonNull(maskedBodyFields, "脱敏字段名单不能为空");
        return new ExchangeLogOptions(logging, enabled, summaryLevel, headerLevel, bodyLevel,
                maskedQueryParams, maskBody, maskedBodyFields, maskUrl);
    }

    /**
     * 设置是否对完整地址里的敏感查询参数脱敏，默认开启。关闭后快照与日志里的地址含原始值。
     *
     * @param maskUrl true 表示脱敏
     * @return 新的选项
     */
    public ExchangeLogOptions maskUrl(boolean maskUrl) {
        return new ExchangeLogOptions(logging, enabled, summaryLevel, headerLevel, bodyLevel,
                maskedQueryParams, maskBody, maskedBodyFields, maskUrl);
    }

    /**
     * 关闭全部脱敏：请求头、查询参数、报文字段都打印原值。仅用于排查问题。
     *
     * @return 新的选项
     */
    public ExchangeLogOptions withoutMasking() {
        LoggingOptions plain = new LoggingOptions();
        plain.setMaskSensitive(false);
        plain.setMaskedHeaders(new ArrayList<>(logging.getMaskedHeaders()));
        plain.setIgnoredHeaders(new ArrayList<>(logging.getIgnoredHeaders()));
        plain.setMaxBodyLength(logging.getMaxBodyLength());
        return new ExchangeLogOptions(plain, enabled, summaryLevel, headerLevel, bodyLevel,
                maskedQueryParams, false, maskedBodyFields, false);
    }

    /**
     * 获取脱敏、忽略与截断配置。
     *
     * @return 日志配置
     */
    public LoggingOptions getLogging() {
        return logging;
    }

    /**
     * 是否输出交换日志。
     *
     * @return true 表示输出
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 获取摘要层级别。
     *
     * @return 摘要层级别
     */
    public Level getSummaryLevel() {
        return summaryLevel;
    }

    /**
     * 获取请求头层级别。
     *
     * @return 请求头层级别
     */
    public Level getHeaderLevel() {
        return headerLevel;
    }

    /**
     * 获取报文层级别。
     *
     * @return 报文层级别
     */
    public Level getBodyLevel() {
        return bodyLevel;
    }

    /**
     * 获取需要脱敏的查询参数名。
     *
     * @return 查询参数名列表
     */
    public List<String> getMaskedQueryParams() {
        return maskedQueryParams;
    }

    /**
     * 是否对报文字段脱敏。
     *
     * @return true 表示脱敏
     */
    public boolean isMaskBody() {
        return maskBody;
    }

    /**
     * 获取需要脱敏的 JSON 字段名。
     *
     * @return JSON 字段名列表
     */
    public List<String> getMaskedBodyFields() {
        return maskedBodyFields;
    }

    /**
     * 是否对完整地址里的敏感查询参数脱敏。
     *
     * @return true 表示脱敏
     */
    public boolean isMaskUrl() {
        return maskUrl;
    }

    /**
     * 获取默认的脱敏请求头名单。
     *
     * @return 默认脱敏头名单
     */
    public static List<String> defaultMaskedHeaders() {
        return List.copyOf(DEFAULT_MASKED_HEADERS);
    }

    @Override
    public String toString() {
        return "ExchangeLogOptions{enabled=" + enabled + ", summaryLevel=" + summaryLevel
                + ", headerLevel=" + headerLevel + ", bodyLevel=" + bodyLevel
                + ", maskBody=" + maskBody + ", maskUrl=" + maskUrl + '}';
    }
}
