package cn.kennylee.banyan.thirdparty.json;

import cn.kennylee.banyan.commons.util.Strings;

import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * 属性名从 Java 名到 JSON 名的转换规则。
 *
 * <p>命名策略只作用于<b>未显式指定 JSON 名</b>的属性；属性上显式指定的名字始终生效，
 * 不被策略覆盖。因此同一实体可以混用多种命名风格：未指定的属性按策略转换，
 * 显式指定的属性按指定的名字。</p>
 *
 * <p>内置两种：保持 Java 原名、驼峰转下划线（复用 {@link Strings#toUnderlineCase(String)}）。
 * 需要更细的控制时用 {@link #of(UnaryOperator)} 自定义转换函数。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class PropertyNaming {

    /** 保持 Java 原名。 */
    private static final PropertyNaming AS_IS = new PropertyNaming(name -> name);

    /** 驼峰转下划线。 */
    private static final PropertyNaming UNDERLINE = new PropertyNaming(Strings::toUnderlineCase);

    /** 转换函数。 */
    private final UnaryOperator<String> converter;

    private PropertyNaming(UnaryOperator<String> converter) {
        this.converter = converter;
    }

    /**
     * 保持 Java 原名。
     *
     * @return 命名策略
     */
    public static PropertyNaming asIs() {
        return AS_IS;
    }

    /**
     * 驼峰转下划线。
     *
     * @return 命名策略
     */
    public static PropertyNaming underline() {
        return UNDERLINE;
    }

    /**
     * 自定义转换函数。函数返回 null 时回落到原名。
     *
     * @param converter 转换函数，非空
     * @return 命名策略
     */
    public static PropertyNaming of(UnaryOperator<String> converter) {
        Objects.requireNonNull(converter, "命名转换函数不能为空");
        return new PropertyNaming(converter);
    }

    /**
     * 把 Java 属性名转为 JSON 名。
     *
     * @param propertyName Java 属性名，可为 null
     * @return JSON 名；入参为 null 时返回 null
     */
    public String toJsonName(String propertyName) {
        if (propertyName == null) {
            return null;
        }
        String converted = converter.apply(propertyName);
        return converted == null ? propertyName : converted;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PropertyNaming that)) {
            return false;
        }
        return converter.equals(that.converter);
    }

    @Override
    public int hashCode() {
        return converter.hashCode();
    }

    @Override
    public String toString() {
        if (this == AS_IS) {
            return "asIs";
        }
        if (this == UNDERLINE) {
            return "underline";
        }
        return "custom";
    }
}
