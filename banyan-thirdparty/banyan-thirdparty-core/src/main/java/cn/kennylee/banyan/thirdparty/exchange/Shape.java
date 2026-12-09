package cn.kennylee.banyan.thirdparty.exchange;

import cn.kennylee.banyan.thirdparty.json.TypeReference;

/**
 * 调用返回形态：决定响应体如何还原为业务数据。
 *
 * @author kennylee
 * @since 0.1.0
 */
public interface Shape {

    /**
     * 目标类型的原始 Class；非类型化形态返回 null。
     *
     * @return 原始类型
     */
    default Class<?> rawType() {
        return null;
    }

    /**
     * 带泛型参数的目标类型；非泛型形态返回 null。
     *
     * @return 带泛型参数的类型
     */
    default TypeReference<?> genericType() {
        return null;
    }

    /** 指定类型。 */
    /**
     * 嵌套类型 Typed。
     *
     * @author kennylee
     * @since 0.1.0
     */
    final class Typed implements Shape {

        private final Class<?> type;

        public Typed(Class<?> type) {
            this.type = type;
        }

        @Override
        public Class<?> rawType() {
            return type;
        }
    }

    /** 带泛型参数的类型。 */
    /**
     * 嵌套类型 Generic。
     *
     * @author kennylee
     * @since 0.1.0
     */
    final class Generic implements Shape {

        private final TypeReference<?> type;

        public Generic(TypeReference<?> type) {
            this.type = type;
        }

        @Override
        public Class<?> rawType() {
            java.lang.reflect.Type resolved = type.getType();
            return resolved instanceof Class<?> clazz ? clazz : Object.class;
        }

        @Override
        public TypeReference<?> genericType() {
            return type;
        }

        /**
         * 获取带泛型参数的目标类型。
         *
         * @return 目标类型
         */
        public TypeReference<?> type() {
            return type;
        }
    }

    /** 原始文本。 */
    /**
     * 嵌套类型 Text。
     *
     * @author kennylee
     * @since 0.1.0
     */
    final class Text implements Shape {
    }

    /** 二进制字节。 */
    /**
     * 嵌套类型 Bytes。
     *
     * @author kennylee
     * @since 0.1.0
     */
    final class Bytes implements Shape {
    }

    /** 无返回体。 */
    /**
     * 嵌套类型 None。
     *
     * @author kennylee
     * @since 0.1.0
     */
    final class None implements Shape {
    }
}
