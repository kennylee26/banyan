package cn.kennylee.banyan.thirdparty.json;

import cn.kennylee.banyan.commons.util.Strings;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;

import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 按 JSON 约定构造 Jackson 编解码实例。
 *
 * <p>每个第三方用自己的约定构造一个实例，相同约定复用同一实例。
 * 使用方为某个第三方提供自定义编解码时，由客户端 definition 接管，不再套用这里的约定。</p>
 *
 * <p><b>命名策略与显式名字</b>：Jackson 的
 * {@code ALLOW_EXPLICIT_PROPERTY_RENAMING} 默认关闭，带显式名字的属性会跳过命名策略，
 * 因此「显式名字不被命名策略覆盖」成立。本类<b>不开启</b>该开关。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class JacksonJsonCodecs {

    /** 按约定缓存编解码实例。 */
    private static final Map<JsonOptions, ThirdPartyJsonCodec> CACHE = new ConcurrentHashMap<>();

    private JacksonJsonCodecs() {
    }

    /**
     * 按约定取编解码实例，相同约定复用同一实例。
     *
     * @param options JSON 约定，非空
     * @return 编解码实例
     */
    public static ThirdPartyJsonCodec forOptions(JsonOptions options) {
        Objects.requireNonNull(options, "JSON 约定不能为空");
        return CACHE.computeIfAbsent(options, JacksonJsonCodecs::create);
    }

    /** 按约定构造编解码实例。 */
    private static ThirdPartyJsonCodec create(JsonOptions options) {
        // 只注册一个 JavaTimeModule：重复注册同类模块时后者的 serializer 不生效
        JavaTimeModule timeModule = new JavaTimeModule();
        if (options.getDateTimePattern() != null) {
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern(options.getDateTimePattern());
            timeModule.addSerializer(java.time.LocalDateTime.class,
                    new LocalDateTimeSerializer(formatter));
            // 反序列化先按 pattern，失败再按 ISO-8601（响应可能与请求格式不同）
            timeModule.addDeserializer(java.time.LocalDateTime.class,
                    new LenientLocalDateTimeDeserializer(formatter));
        }
        JsonMapper.Builder builder = JsonMapper.builder()
                .addModule(timeModule)
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

        // 命名策略：显式名字的属性不被覆盖（不开启 ALLOW_EXPLICIT_PROPERTY_RENAMING）
        builder.propertyNamingStrategy(namingStrategy(options.getNaming()));

        // null 值处理（Jackson 2.x 用 serializationInclusion）
        if (!options.isIncludeNulls()) {
            builder.serializationInclusion(JsonInclude.Include.NON_NULL);
        }

        // 未知字段处理
        if (options.isFailOnUnknownProperties()) {
            builder.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        }

        // 键排序：签名覆盖序列化后的 JSON 时键序是签名输入的一部分
        if (options.getKeyOrdering() == KeyOrdering.NATURAL) {
            builder.enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY);
            builder.enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
        }

        // 长整数按字符串输出
        if (options.isLongAsString()) {
            SimpleModule longModule = new SimpleModule();
            longModule.addSerializer(Long.class, ToStringSerializer.instance);
            longModule.addSerializer(Long.TYPE, ToStringSerializer.instance);
            builder.addModule(longModule);
        }

        ObjectMapper mapper = builder.build();
        return new JacksonJsonCodecAdapter(
                new cn.kennylee.banyan.commons.spring.json.JacksonJsonCodec(mapper));
    }

    /** 构造命名策略。 */
    private static com.fasterxml.jackson.databind.PropertyNamingStrategy namingStrategy(
            PropertyNaming naming) {
        if (naming == PropertyNaming.asIs()) {
            return PropertyNamingStrategies.LOWER_CAMEL_CASE;
        }
        if (naming == PropertyNaming.underline()) {
            return PropertyNamingStrategies.SNAKE_CASE;
        }
        // 自定义转换函数：包一层，保留 Jackson 的默认推导
        return new com.fasterxml.jackson.databind.PropertyNamingStrategy() {
            @Override
            public String nameForField(com.fasterxml.jackson.databind.cfg.MapperConfig<?> config,
                                       com.fasterxml.jackson.databind.introspect.AnnotatedField field,
                                       String defaultName) {
                return applyCustom(naming, defaultName);
            }

            @Override
            public String nameForGetterMethod(com.fasterxml.jackson.databind.cfg.MapperConfig<?> config,
                                             com.fasterxml.jackson.databind.introspect.AnnotatedMethod method,
                                             String defaultName) {
                return applyCustom(naming, defaultName);
            }

            @Override
            public String nameForSetterMethod(com.fasterxml.jackson.databind.cfg.MapperConfig<?> config,
                                             com.fasterxml.jackson.databind.introspect.AnnotatedMethod method,
                                             String defaultName) {
                return applyCustom(naming, defaultName);
            }

            @Override
            public String nameForConstructorParameter(
                    com.fasterxml.jackson.databind.cfg.MapperConfig<?> config,
                    com.fasterxml.jackson.databind.introspect.AnnotatedParameter ctorParam,
                    String defaultName) {
                return applyCustom(naming, defaultName);
            }
        };
    }

    /** 宽松的日期时间反序列化：先按约定格式，失败再按 ISO-8601。 */
    private static final class LenientLocalDateTimeDeserializer
            extends JsonDeserializer<java.time.LocalDateTime> {

        private final DateTimeFormatter formatter;

        private LenientLocalDateTimeDeserializer(DateTimeFormatter formatter) {
            this.formatter = formatter;
        }

        @Override
        public java.time.LocalDateTime deserialize(JsonParser parser, DeserializationContext context)
                throws IOException {
            String text = parser.getText();
            if (text == null || text.isBlank()) {
                return null;
            }
            try {
                return java.time.LocalDateTime.parse(text, formatter);
            } catch (DateTimeParseException e) {
                // 响应可能用 ISO-8601，与请求格式不同
                return java.time.LocalDateTime.parse(text);
            }
        }
    }

    private static String applyCustom(PropertyNaming naming, String defaultName) {
        String converted = naming.toJsonName(defaultName);
        return converted == null ? defaultName : converted;
    }

    /** 清理缓存，仅供测试。 */
    static void clearCache() {
        CACHE.clear();
    }
}
