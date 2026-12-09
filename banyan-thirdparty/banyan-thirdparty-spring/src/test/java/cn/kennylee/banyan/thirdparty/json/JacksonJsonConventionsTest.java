package cn.kennylee.banyan.thirdparty.json;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * JSON 约定的 key 排序与日期反序列化测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class JacksonJsonConventionsTest {

    /** 默认按插入顺序输出。 */
    @Test
    void defaultOrderingIsInsertion() {
        // given
        assertThat(JsonOptions.defaults().getKeyOrdering()).isEqualTo(KeyOrdering.INSERTION);

        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(JsonOptions.defaults());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("z", 1);
        body.put("a", 2);
        body.put("m", 3);

        // then
        assertThat(codec.toJson(body)).isEqualTo("{\"z\":1,\"a\":2,\"m\":3}");
    }

    /** 自然序输出：签名覆盖序列化后的 JSON 时键序是签名输入的一部分。 */
    @Test
    void naturalOrderingSortsMapKeys() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().keyOrdering(KeyOrdering.NATURAL));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("z", 1);
        body.put("a", 2);
        body.put("m", 3);

        // when
        assertThat(codec.toJson(body)).isEqualTo("{\"a\":2,\"m\":3,\"z\":1}");
    }

    /** 自然序输出：bean 属性按字段名字母序。 */
    @Test
    void naturalOrderingSortsBeanProperties() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().keyOrdering(KeyOrdering.NATURAL));

        String json = codec.toJson(new ThreeFields());

        // then
        assertThat(json.indexOf("\"alpha\"")).isLessThan(json.indexOf("\"beta\""));
        assertThat(json.indexOf("\"beta\"")).isLessThan(json.indexOf("\"gamma\""));
    }

    /** 两家第三方的排序约定互不影响。 */
    @Test
    void twoClientsKeepIndependentOrdering() {
        // given
        ThirdPartyJsonCodec insertion = JacksonJsonCodecs.forOptions(JsonOptions.defaults());
        ThirdPartyJsonCodec natural = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().keyOrdering(KeyOrdering.NATURAL));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("z", 1);
        body.put("a", 2);

        // then
        assertThat(insertion.toJson(body)).isEqualTo("{\"z\":1,\"a\":2}");
        assertThat(natural.toJson(body)).isEqualTo("{\"a\":2,\"z\":1}");
    }

    /** 排序与命名策略可叠加。 */
    @Test
    void orderingCombinesWithNaming() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(JsonOptions.defaults()
                .naming(PropertyNaming.underline())
                .keyOrdering(KeyOrdering.NATURAL));

        String json = codec.toJson(new ThreeFields());

        // then
        assertThat(json).contains("\"alpha\"", "\"beta\"", "\"gamma\"");
    }

    /** 日期按 pattern 序列化。 */
    @Test
    void dateTimeSerializesByPattern() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().dateTimePattern("yyyy-MM-dd HH:mm:ss"));

        // when
        assertThat(codec.toJson(LocalDateTime.of(2024, 1, 2, 3, 4, 5)))
                .isEqualTo("\"2024-01-02 03:04:05\"");
    }

    /** 日期按 pattern 反序列化（此前只有序列化器，响应解析会失败）。 */
    @Test
    void dateTimeDeserializesByPattern() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().dateTimePattern("yyyy-MM-dd HH:mm:ss"));

        WithDate dto = codec.fromJson("{\"at\":\"2024-01-02 03:04:05\"}", WithDate.class);

        // then
        assertThat(dto.getAt()).isEqualTo(LocalDateTime.of(2024, 1, 2, 3, 4, 5));
    }

    /** 反序列化容忍 ISO-8601（响应可能与请求格式不同）。 */
    @Test
    void dateTimeDeserializationToleratesIso() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().dateTimePattern("yyyy-MM-dd HH:mm:ss"));

        WithDate dto = codec.fromJson("{\"at\":\"2024-01-02T03:04:05\"}", WithDate.class);

        // then
        assertThat(dto.getAt()).isEqualTo(LocalDateTime.of(2024, 1, 2, 3, 4, 5));
    }

    /** 未配 pattern 时按 ISO-8601 双向。 */
    @Test
    void defaultDateTimeIsIsoBothWays() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(JsonOptions.defaults());

        // when
        assertThat(codec.toJson(LocalDateTime.of(2024, 1, 2, 3, 4, 5)))
                .isEqualTo("\"2024-01-02T03:04:05\"");
        WithDate dto = codec.fromJson("{\"at\":\"2024-01-02T03:04:05\"}", WithDate.class);

        // then
        assertThat(dto.getAt()).isEqualTo(LocalDateTime.of(2024, 1, 2, 3, 4, 5));
    }

    /** 无法解析的日期抛异常。 */
    @Test
    void unparseableDateThrows() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().dateTimePattern("yyyy-MM-dd HH:mm:ss"));

        // when
        assertThatThrownBy(() -> codec.fromJson("{\"at\":\"not-a-date\"}", WithDate.class))
                .isInstanceOf(RuntimeException.class);
    }

    /** 排序方式为必填。 */
    @Test
    void orderingIsRequired() {
        // when
        assertThatThrownBy(() -> JsonOptions.defaults().keyOrdering(null))
                .isInstanceOf(NullPointerException.class);
    }

    /** 排序参与约定的相等判断。 */
    @Test
    void orderingParticipatesInEquality() {
        // given
        JsonOptions insertion = JsonOptions.defaults();
        JsonOptions natural = JsonOptions.defaults().keyOrdering(KeyOrdering.NATURAL);

        // then
        assertThat(insertion).isNotEqualTo(natural);
        assertThat(insertion).isEqualTo(JsonOptions.defaults());
    }

    /** 排序方式只有两种。 */
    @Test
    void orderingHasTwoValues() {
        // when
        assertThat(KeyOrdering.values()).containsExactly(KeyOrdering.INSERTION, KeyOrdering.NATURAL);
    }

    /** 数组元素顺序不受排序影响。 */
    @Test
    void arrayOrderIsNotAffectedByOrdering() {
        // given
        ThirdPartyJsonCodec codec = JacksonJsonCodecs.forOptions(
                JsonOptions.defaults().keyOrdering(KeyOrdering.NATURAL));

        // when
        assertThat(codec.toJson(List.of("z", "a", "m"))).isEqualTo("[\"z\",\"a\",\"m\"]");
    }

    /** 测试用实体：三个字段。 */
    public static final class ThreeFields {

        private String gamma = "g";

        private String alpha = "a";

        private String beta = "b";

        public String getGamma() {
            return gamma;
        }

        public void setGamma(String gamma) {
            this.gamma = gamma;
        }

        public String getAlpha() {
            return alpha;
        }

        public void setAlpha(String alpha) {
            this.alpha = alpha;
        }

        public String getBeta() {
            return beta;
        }

        public void setBeta(String beta) {
            this.beta = beta;
        }
    }

    /** 测试用实体：带日期。 */
    public static final class WithDate {

        private LocalDateTime at;

        public LocalDateTime getAt() {
            return at;
        }

        public void setAt(LocalDateTime at) {
            this.at = at;
        }
    }
}
