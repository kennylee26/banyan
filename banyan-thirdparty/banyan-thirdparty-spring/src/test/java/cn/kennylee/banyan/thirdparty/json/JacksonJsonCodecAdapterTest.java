package cn.kennylee.banyan.thirdparty.json;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Jackson 适配器测试：委托 commons-spring 的 JSON 编解码接口。
 *
 * @author kennylee
 * @since 0.1.0
 */
class JacksonJsonCodecAdapterTest {

    /** 适配器实例。 */
    private final JacksonJsonCodecAdapter codec = new JacksonJsonCodecAdapter();

    /** 对象序列化为 JSON 文本。 */
    @Test
    void serializesObject() {
        // given
        String json = codec.toJson(Map.of("orderNo", "X1", "quantity", 3));

        // then
        assertThat(json).contains("\"orderNo\":\"X1\"");
        assertThat(json).contains("\"quantity\":3");
    }

    /** null 序列化为 null 文本。 */
    @Test
    void serializesNull() {
        // when
        assertThat(codec.toJson(null)).isEqualTo("null");
    }

    /** JSON 文本反序列化为指定类型。 */
    @Test
    void deserializesToTypedObject() {
        // given
        OrderDto order = codec.fromJson("{\"orderNo\":\"X1\",\"quantity\":3}", OrderDto.class);

        // then
        assertThat(order.getOrderNo()).isEqualTo("X1");
        assertThat(order.getQuantity()).isEqualTo(3);
    }

    /** null 文本反序列化为 null。 */
    @Test
    void deserializesNullText() {
        // when
        assertThat(codec.fromJson("null", OrderDto.class)).isNull();
    }

    /** 带泛型参数的类型：core 的 TypeReference 转成 Type 后委托。 */
    @Test
    void deserializesGenericType() {
        // given
        List<OrderDto> orders = codec.fromJson("[{\"orderNo\":\"X1\"},{\"orderNo\":\"X2\"}]",
                new TypeReference<List<OrderDto>>() {
                });

        // then
        assertThat(orders).hasSize(2);
        assertThat(orders.get(1).getOrderNo()).isEqualTo("X2");
    }

    /** 带泛型参数的 Map。 */
    @Test
    void deserializesGenericMap() {
        // given
        Map<String, OrderDto> byId = codec.fromJson("{\"a\":{\"orderNo\":\"X1\"}}",
                new TypeReference<Map<String, OrderDto>>() {
                });

        // then
        assertThat(byId).containsKey("a");
        assertThat(byId.get("a").getOrderNo()).isEqualTo("X1");
    }

    /** java.time 按 ISO 文本输出。 */
    @Test
    void writesJavaTimeAsIsoText() {
        // given
        String json = codec.toJson(LocalDateTime.of(2024, 1, 2, 3, 4, 5));

        // then
        assertThat(json).isEqualTo("\"2024-01-02T03:04:05\"");
    }

    /** BigDecimal 保精度。 */
    @Test
    void keepsBigDecimalPrecision() {
        // when
        assertThat(codec.toJson(new BigDecimal("12345678901234567890.123")))
                .isEqualTo("12345678901234567890.123");
    }

    /** 未知字段忽略。 */
    @Test
    void ignoresUnknownProperties() {
        // given
        OrderDto order = codec.fromJson("{\"orderNo\":\"X1\",\"unknown\":\"x\"}", OrderDto.class);

        // then
        assertThat(order.getOrderNo()).isEqualTo("X1");
    }

    /** 序列化失败时抛异常。 */
    @Test
    void serializationFailureThrows() {
        // when
        assertThatThrownBy(() -> codec.toJson(new Unserializable()))
                .isInstanceOf(RuntimeException.class);
    }

    /** 反序列化失败时抛异常。 */
    @Test
    void deserializationFailureThrows() {
        // when
        assertThatThrownBy(() -> codec.fromJson("not json", OrderDto.class))
                .isInstanceOf(RuntimeException.class);
    }

    /** 适配器实现 core 的 ThirdPartyJsonCodec 接口。 */
    @Test
    void implementsCoreJsonCodec() {
        // when
        assertThat(codec).isInstanceOf(ThirdPartyJsonCodec.class);
    }

    /** 适配器可基于给定的 commons-spring 编解码构造。 */
    @Test
    void canWrapGivenCommonsCodec() {
        // given
        cn.kennylee.banyan.commons.spring.json.JsonCodec delegate =
                new cn.kennylee.banyan.commons.spring.json.JacksonJsonCodec();
        JacksonJsonCodecAdapter adapter = new JacksonJsonCodecAdapter(delegate);

        // when
        assertThat(adapter.toJson(Map.of("k", "v"))).isEqualTo("{\"k\":\"v\"}");
    }

    /** 测试用的响应对象。 */
    public static final class OrderDto {

        private String orderNo;

        private int quantity;

        public String getOrderNo() {
            return orderNo;
        }

        public void setOrderNo(String orderNo) {
            this.orderNo = orderNo;
        }

        public int getQuantity() {
            return quantity;
        }

        public void setQuantity(int quantity) {
            this.quantity = quantity;
        }
    }

    /** 无法序列化的对象。 */
    static final class Unserializable {

        /**
         * 抛异常的取值方法。
         *
         * @return 永不返回
         */
        public String getBroken() {
            throw new IllegalStateException("broken");
        }
    }
}
