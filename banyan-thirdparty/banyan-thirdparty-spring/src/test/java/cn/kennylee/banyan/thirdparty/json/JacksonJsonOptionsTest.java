package cn.kennylee.banyan.thirdparty.json;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 默认编解码按第三方应用 JSON 约定的测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class JacksonJsonOptionsTest {

    /** 保持原名的约定。 */
    @Test
    void asIsNamingKeepsJavaName() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(JsonOptions.defaults());

        String json = codec.toJson(new MixedDto());

        // then
        assertThat(json).contains("\"userName\":\"kenny\"");
        assertThat(json).contains("\"orderNo\":\"X1\"");
    }

    /** 驼峰转下划线的约定。 */
    @Test
    void underlineNamingConvertsCamelCase() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().naming(PropertyNaming.underline()));

        String json = codec.toJson(new MixedDto());

        // then
        assertThat(json).contains("\"user_name\":\"kenny\"");
        assertThat(json).contains("\"order_no\":\"X1\"");
    }

    /** 两家第三方的约定互不影响。 */
    @Test
    void twoClientsKeepIndependentOptions() {
        // given
        ThirdPartyJsonCodec asIs = JacksonJsonCodecs.forOptions(JsonOptions.defaults());
        ThirdPartyJsonCodec underline = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().naming(PropertyNaming.underline()));

        // then
        assertThat(asIs.toJson(new MixedDto())).contains("\"userName\"");
        assertThat(underline.toJson(new MixedDto())).contains("\"user_name\"");
    }

    /** 显式指定的名字不被命名策略覆盖。 */
    @Test
    void explicitNameIsNotOverriddenByNaming() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().naming(PropertyNaming.underline()));

        String json = codec.toJson(new MixedDto());

        // then
        // userId 显式指定为 userId，命名策略不覆盖
        assertThat(json).contains("\"userId\":\"u1\"");
        assertThat(json).doesNotContain("\"user_id\"");
    }

    /** 同一实体混用驼峰与下划线。 */
    @Test
    void mixedNamingInSameEntity() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().naming(PropertyNaming.underline()));

        String json = codec.toJson(new MixedDto());

        // then
        // 未显式指定的按下划线，显式指定的保持驼峰
        assertThat(json).contains("\"user_name\"");
        assertThat(json).contains("\"userId\"");
    }

    /** 显式名字在反序列化时生效。 */
    @Test
    void explicitNameWorksOnDeserialization() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().naming(PropertyNaming.underline()));

        MixedDto dto = codec.fromJson(
                "{\"userId\":\"u1\",\"user_name\":\"kenny\",\"order_no\":\"X1\"}", MixedDto.class);

        // then
        assertThat(dto.getUserId()).isEqualTo("u1");
        assertThat(dto.getUserName()).isEqualTo("kenny");
        assertThat(dto.getOrderNo()).isEqualTo("X1");
    }

    /** 自定义命名转换函数按属性名返回指定名字。 */
    @Test
    void customNamingFunctionOverridesByPropertyName() {
        // given
        // 对 userName 返回指定名字，其余转下划线
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(JsonOptions.defaults()
                .naming(PropertyNaming.of(name -> "userName".equals(name) ? "userName"
                        : cn.kennylee.banyan.commons.util.Strings.toUnderlineCase(name))));

        String json = codec.toJson(new MixedDto());

        // then
        assertThat(json).contains("\"userName\":\"kenny\"");
        assertThat(json).contains("\"order_no\":\"X1\"");
    }

    /** Map 的键不被命名策略转换。 */
    @Test
    void mapKeysAreNotRenamed() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().naming(PropertyNaming.underline()));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("userName", "kenny");
        body.put("order_no", "X1");

        String json = codec.toJson(body);

        // then
        assertThat(json).contains("\"userName\"");
        assertThat(json).contains("\"order_no\"");
        assertThat(json).doesNotContain("\"user_name\"");
    }

    /** 日期时间格式按约定。 */
    @Test
    void dateTimePatternApplies() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().dateTimePattern("yyyy-MM-dd HH:mm:ss"));

        String json = codec.toJson(LocalDateTime.of(2024, 1, 2, 3, 4, 5));

        // then
        assertThat(json).isEqualTo("\"2024-01-02 03:04:05\"");
    }

    /** 默认日期时间按 ISO-8601。 */
    @Test
    void defaultDateTimeIsIso() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(JsonOptions.defaults());

        // when
        assertThat(codec.toJson(LocalDateTime.of(2024, 1, 2, 3, 4, 5)))
                .isEqualTo("\"2024-01-02T03:04:05\"");
    }

    /** null 值默认不输出。 */
    @Test
    void nullsAreExcludedByDefault() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(JsonOptions.defaults());

        String json = codec.toJson(new MixedDto());

        // then
        assertThat(json).doesNotContain("\"remark\"");
    }

    /** 配置输出 null 值后输出。 */
    @Test
    void nullsAreIncludedWhenConfigured() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().includeNulls(true));

        String json = codec.toJson(new MixedDto());

        // then
        assertThat(json).contains("\"remark\":null");
    }

    /** 未知字段默认忽略。 */
    @Test
    void unknownPropertiesIgnoredByDefault() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(JsonOptions.defaults());

        MixedDto dto = codec.fromJson("{\"userName\":\"kenny\",\"unknown\":\"x\"}", MixedDto.class);

        // then
        assertThat(dto.getUserName()).isEqualTo("kenny");
    }

    /** 配置未知字段报错后抛异常。 */
    @Test
    void unknownPropertiesFailWhenConfigured() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().failOnUnknownProperties(true));

        // when
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> codec.fromJson("{\"userName\":\"kenny\",\"unknown\":\"x\"}", MixedDto.class))
                .isInstanceOf(RuntimeException.class);
    }

    /** 超出安全整数范围的长整数按字符串输出。 */
    @Test
    void longAsStringApplies() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().longAsString(true));

        String json = codec.toJson(Map.of("id", 9007199254740993L));

        // then
        assertThat(json).contains("\"9007199254740993\"");
    }

    /** 默认长整数按数字输出。 */
    @Test
    void longIsNumberByDefault() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(JsonOptions.defaults());

        String json = codec.toJson(Map.of("id", 9007199254740993L));

        // then
        assertThat(json).contains("9007199254740993");
        assertThat(json).doesNotContain("\"9007199254740993\"");
    }

    /** 按约定缓存实例：相同约定复用。 */
    @Test
    void sameOptionsReuseInstance() {
        // given
        JsonOptions options = JsonOptions.defaults().naming(PropertyNaming.underline());

        // when
        assertThat(JacksonJsonCodecs.forOptions(options))
                .isSameAs(JacksonJsonCodecs.forOptions(options));
    }

    /** 不同约定的实例不同。 */
    @Test
    void differentOptionsGiveDifferentInstances() {
        // given
        ThirdPartyJsonCodec first = JacksonJsonCodecs.forOptions(JsonOptions.defaults());
        ThirdPartyJsonCodec second = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().naming(PropertyNaming.underline()));

        // when
        assertThat(first).isNotSameAs(second);
    }

    /** BigDecimal 保精度不受约定影响。 */
    @Test
    void bigDecimalPrecisionKept() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().naming(PropertyNaming.underline()));

        // when
        assertThat(codec.toJson(new BigDecimal("12345678901234567890.123")))
                .isEqualTo("12345678901234567890.123");
    }

    /** 测试用实体：混用显式名字与未指定名字。 */
    public static final class MixedDto {

        @JsonProperty("userId")
        private String userId;

        private String userName;

        private String orderNo;

        private String remark;

        public String getUserId() {
            return userId;
        }

        public void setUserId(String userId) {
            this.userId = userId;
        }

        public String getUserName() {
            return userName;
        }

        public void setUserName(String userName) {
            this.userName = userName;
        }

        public String getOrderNo() {
            return orderNo;
        }

        public void setOrderNo(String orderNo) {
            this.orderNo = orderNo;
        }

        public String getRemark() {
            return remark;
        }

        public void setRemark(String remark) {
            this.remark = remark;
        }

        /**
         * 构造带值的实例。
         */
        public MixedDto() {
            this.userId = "u1";
            this.userName = "kenny";
            this.orderNo = "X1";
        }
    }
}
