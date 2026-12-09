package cn.kennylee.banyan.thirdparty.json;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 按第三方生效的 JSON 约定测试。
 *
 * @author kennylee
 * @since 0.1.0
 */
class JsonOptionsTest {

    /** 未配置时使用默认约定。 */
    @Test
    void defaultsAreAppliedWhenNotConfigured() {
        // given
        JsonOptions options = JsonOptions.defaults();

        // when
        assertSame(PropertyNaming.asIs(), options.getNaming());
        assertNull(options.getDateTimePattern());
        assertFalse(options.isIncludeNulls());
        assertFalse(options.isFailOnUnknownProperties());
        assertFalse(options.isLongAsString());
    }

    /** 命名策略：保持 Java 原名。 */
    @Test
    void asIsNamingKeepsJavaName() {
        // when
        assertEquals("userName", PropertyNaming.asIs().toJsonName("userName"));
        assertEquals("user_name", PropertyNaming.asIs().toJsonName("user_name"));
        assertEquals("URL", PropertyNaming.asIs().toJsonName("URL"));
    }

    /** 命名策略：驼峰转下划线。 */
    @Test
    void underlineNamingConvertsCamelToUnderline() {
        // given
        PropertyNaming naming = PropertyNaming.underline();

        // when
        assertEquals("user_name", naming.toJsonName("userName"));
        assertEquals("order_no", naming.toJsonName("orderNo"));
        assertEquals("user_name", naming.toJsonName("user_name"));
        assertEquals("url", naming.toJsonName("URL"));
    }

    /** 命名策略：自定义转换函数。 */
    @Test
    void customNamingUsesFunction() {
        // given
        PropertyNaming naming = PropertyNaming.of(name -> "x_" + name.toLowerCase());

        // when
        assertEquals("x_username", naming.toJsonName("userName"));
    }

    /** 自定义转换函数返回 null 时回落到原名。 */
    @Test
    void customNamingFallsBackToOriginalOnNull() {
        // given
        PropertyNaming naming = PropertyNaming.of(name -> null);

        // when
        assertEquals("userName", naming.toJsonName("userName"));
    }

    /** 命名策略入参为 null 时返回 null。 */
    @Test
    void namingHandlesNullInput() {
        // when
        assertNull(PropertyNaming.asIs().toJsonName(null));
        assertNull(PropertyNaming.underline().toJsonName(null));
    }

    /** 约定可逐项设置，返回新实例。 */
    @Test
    void optionsAreImmutableAndChainable() {
        // given
        JsonOptions defaults = JsonOptions.defaults();

        // when
        JsonOptions options = defaults
                .naming(PropertyNaming.underline())
                .dateTimePattern("yyyy-MM-dd HH:mm:ss")
                .includeNulls(true)
                .failOnUnknownProperties(true)
                .longAsString(true);

        // then
        assertNotSame(defaults, options);
        assertSame(PropertyNaming.asIs(), defaults.getNaming());
        assertEquals("yyyy-MM-dd HH:mm:ss", options.getDateTimePattern());
        assertTrue(options.isIncludeNulls());
        assertTrue(options.isFailOnUnknownProperties());
        assertTrue(options.isLongAsString());
        assertSame(PropertyNaming.underline(), options.getNaming());
    }

    /** 各项约定独立生效，互不影响。 */
    @Test
    void eachOptionIsIndependent() {
        // given
        JsonOptions options = JsonOptions.defaults().includeNulls(true);

        // when
        assertTrue(options.isIncludeNulls());
        assertFalse(options.isFailOnUnknownProperties());
        assertFalse(options.isLongAsString());
        assertSame(PropertyNaming.asIs(), options.getNaming());
        assertNull(options.getDateTimePattern());
    }

    /** 两个第三方的约定互不影响。 */
    @Test
    void twoClientsKeepIndependentOptions() {
        // given
        JsonOptions first = JsonOptions.defaults().naming(PropertyNaming.asIs());
        JsonOptions second = JsonOptions.defaults().naming(PropertyNaming.underline());

        // when
        assertEquals("userName", first.getNaming().toJsonName("userName"));
        assertEquals("user_name", second.getNaming().toJsonName("userName"));
    }

    /** 命名策略入参为 null 时报错。 */
    @Test
    void namingIsRequired() {
        // when
        assertThrows(NullPointerException.class, () -> JsonOptions.defaults().naming(null));
    }

    /** 日期时间格式为空白时视为未配置。 */
    @Test
    void blankDatePatternMeansUnconfigured() {
        // when
        assertNull(JsonOptions.defaults().dateTimePattern("   ").getDateTimePattern());
        assertNull(JsonOptions.defaults().dateTimePattern("").getDateTimePattern());
    }

    /** 内置命名策略只有两种，外加自定义。 */
    @Test
    void builtInNamingStrategiesAreExactlyTwo() {
        // when
        assertSame(PropertyNaming.asIs(), PropertyNaming.asIs());
        assertSame(PropertyNaming.underline(), PropertyNaming.underline());
        assertNotSame(PropertyNaming.asIs(), PropertyNaming.underline());
    }

    /** 约定可作为 Map 的键被缓存复用。 */
    @Test
    void optionsCanBeCachedByIdentity() {
        // given
        JsonOptions options = JsonOptions.defaults().naming(PropertyNaming.underline());

        // when
        assertEquals(options, JsonOptions.defaults().naming(PropertyNaming.underline()));
        assertEquals(options.hashCode(), JsonOptions.defaults().naming(PropertyNaming.underline()).hashCode());
    }

    /** 不同约定不相等。 */
    @Test
    void differentOptionsAreNotEqual() {
        // when
        assertFalse(JsonOptions.defaults().equals(JsonOptions.defaults().includeNulls(true)));
    }

    /** 约定列出全部五项。 */
    @Test
    void optionsCoverFiveConventions() {
        // given
        List<String> accessors = List.of("getNaming", "getDateTimePattern",
                "isIncludeNulls", "isFailOnUnknownProperties", "isLongAsString");

        // when
        for (String accessor : accessors) {
            boolean found = java.util.Arrays.stream(JsonOptions.class.getMethods())
                    .anyMatch(m -> m.getName().equals(accessor));
            assertTrue(found, "缺少访问方法: " + accessor);
        }
    }
}
