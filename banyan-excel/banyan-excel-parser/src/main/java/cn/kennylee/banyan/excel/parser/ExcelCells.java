package cn.kennylee.banyan.excel.parser;

import cn.kennylee.banyan.commons.error.BanyanException;
import cn.kennylee.banyan.commons.error.ErrorCode;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * 按列号取值的纯 JDK 工具：列索引与大写列名互转，以及从行 {@code Map} 中按列号取指定类型。
 *
 * <p>用于无表头模式：行数据以「大写列名 → 值」的 {@link Map} 表达，值可能是原生对象
 * （{@link BigDecimal}、{@link LocalDateTime}、{@link String}、{@link Boolean}），本类负责把值转成目标类型。
 * 转换失败快速抛出 {@link BanyanException}，不做宽松容错。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class ExcelCells {

    /** 最大列索引，对应 xlsx 物理上限第 16384 列（列名 XFD）。 */
    public static final int MAX_COLUMN_INDEX = 16383;

    private static final DateTimeFormatter[] DATE_FORMATTERS = {
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("yyyy/M/d"),
        DateTimeFormatter.ofPattern("yyyyMMdd")
    };

    private static final DateTimeFormatter[] DATE_TIME_FORMATTERS = {
        DateTimeFormatter.ISO_LOCAL_DATE_TIME,
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy/M/d HH:mm:ss")
    };

    private ExcelCells() {
    }

    /**
     * 把 0 起始的列索引转成大写 Excel 列名。
     *
     * @param index 0 起始列索引，范围 {@code 0..16383}
     * @return 大写列名，如 {@code 0 -> A}、{@code 26 -> AA}
     * @throws BanyanException 索引越界
     */
    public static String indexToColumn(int index) {
        if (index < 0 || index > MAX_COLUMN_INDEX) {
            throw new BanyanException(ErrorCode.PARSE_CONFIG_INVALID, "columnIndex:" + index);
        }
        StringBuilder builder = new StringBuilder();
        int current = index;
        while (current >= 0) {
            builder.append((char) ('A' + current % 26));
            current = current / 26 - 1;
        }
        return builder.reverse().toString();
    }

    /**
     * 把大写 Excel 列名转成 0 起始的列索引。
     *
     * @param column 大写列名，如 {@code A}、{@code XFD}
     * @return 0 起始列索引
     * @throws BanyanException 列名为空、含非大写字母或超过 XFD
     */
    public static int columnToIndex(String column) {
        if (column == null || column.isEmpty()) {
            throw new BanyanException(ErrorCode.PARSE_CONFIG_INVALID, "column");
        }
        // 最大列 XFD 只有 3 个字母，超过即越界；提前拦截可避免进位累加溢出。
        if (column.length() > 3) {
            throw new BanyanException(ErrorCode.PARSE_CONFIG_INVALID, "column:" + column);
        }
        int index = 0;
        for (int i = 0; i < column.length(); i++) {
            char c = column.charAt(i);
            if (c < 'A' || c > 'Z') {
                throw new BanyanException(ErrorCode.PARSE_CONFIG_INVALID, "column:" + column);
            }
            index = index * 26 + (c - 'A' + 1);
        }
        index = index - 1;
        if (index > MAX_COLUMN_INDEX) {
            throw new BanyanException(ErrorCode.PARSE_CONFIG_INVALID, "column:" + column);
        }
        return index;
    }

    /**
     * 从行 {@code Map} 中按列号取指定类型的值。
     *
     * <p>列不存在、行或值为 {@code null} 时返回 {@code null}；值已是目标类型时直接返回；
     * 原生 {@link BigDecimal} 可转 {@code int/long/float/double/BigDecimal}；字符串复用多格式兜底转日期、
     * 数字、枚举与布尔；{@link LocalDateTime} 可转 {@link LocalDate}。类型不兼容或转换失败抛
     * {@link BanyanException}（错误码 {@code PARSE_FAILED}）。</p>
     *
     * @param row    行数据，可为 {@code null}
     * @param column 大写列名
     * @param type   目标类型
     * @param <V>    目标类型
     * @return 转换后的值，或 {@code null}
     * @throws BanyanException 目标类型为空、列名非法或转换失败
     */
    public static <V> V as(Map<String, Object> row, String column, Class<V> type) {
        if (type == null) {
            throw new BanyanException(ErrorCode.PARSE_REQUIRED, "type");
        }
        if (row == null) {
            return null;
        }
        Object value = row.get(column);
        if (value == null) {
            return null;
        }
        if (!type.isPrimitive() && type.isInstance(value)) {
            return type.cast(value);
        }
        return cast(convert(value, type));
    }

    @SuppressWarnings("unchecked")
    private static <V> V cast(Object value) {
        return (V) value;
    }

    private static Object convert(Object value, Class<?> type) {
        if (type == String.class) {
            return toText(value);
        }
        if (value instanceof BigDecimal decimal) {
            return fromDecimal(decimal, type);
        }
        if (value instanceof Number number) {
            return fromDecimal(toDecimal(number), type);
        }
        if (value instanceof String text) {
            return fromString(text, type);
        }
        if (value instanceof LocalDateTime dateTime) {
            return fromDateTime(dateTime, type);
        }
        if (value instanceof LocalDate date) {
            return fromDate(date, type);
        }
        if (value instanceof Boolean bool) {
            return fromBoolean(bool, type);
        }
        throw conversionFailed(value, type);
    }

    private static Object fromDecimal(BigDecimal decimal, Class<?> type) {
        if (type == BigDecimal.class) {
            return decimal;
        }
        if (type == int.class || type == Integer.class) {
            try {
                return decimal.intValueExact();
            } catch (ArithmeticException e) {
                throw new BanyanException(ErrorCode.PARSE_FAILED, e);
            }
        }
        if (type == long.class || type == Long.class) {
            try {
                return decimal.longValueExact();
            } catch (ArithmeticException e) {
                throw new BanyanException(ErrorCode.PARSE_FAILED, e);
            }
        }
        if (type == short.class || type == Short.class) {
            try {
                return decimal.shortValueExact();
            } catch (ArithmeticException e) {
                throw new BanyanException(ErrorCode.PARSE_FAILED, e);
            }
        }
        if (type == byte.class || type == Byte.class) {
            try {
                return decimal.byteValueExact();
            } catch (ArithmeticException e) {
                throw new BanyanException(ErrorCode.PARSE_FAILED, e);
            }
        }
        if (type == float.class || type == Float.class) {
            return decimal.floatValue();
        }
        if (type == double.class || type == Double.class) {
            return decimal.doubleValue();
        }
        throw conversionFailed(decimal, type);
    }

    private static Object fromDateTime(LocalDateTime dateTime, Class<?> type) {
        if (type == LocalDateTime.class) {
            return dateTime;
        }
        if (type == LocalDate.class) {
            return dateTime.toLocalDate();
        }
        throw conversionFailed(dateTime, type);
    }

    private static Object fromDate(LocalDate date, Class<?> type) {
        if (type == LocalDate.class) {
            return date;
        }
        if (type == LocalDateTime.class) {
            return date.atStartOfDay();
        }
        throw conversionFailed(date, type);
    }

    private static Object fromBoolean(Boolean bool, Class<?> type) {
        if (type == boolean.class || type == Boolean.class) {
            return bool;
        }
        throw conversionFailed(bool, type);
    }

    private static Object fromString(String raw, Class<?> type) {
        if (type == String.class) {
            return raw;
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        try {
            if (type == int.class || type == Integer.class) {
                return Integer.valueOf(value);
            }
            if (type == long.class || type == Long.class) {
                return Long.valueOf(value);
            }
            if (type == short.class || type == Short.class) {
                return Short.valueOf(value);
            }
            if (type == byte.class || type == Byte.class) {
                return Byte.valueOf(value);
            }
            if (type == double.class || type == Double.class) {
                return Double.valueOf(value);
            }
            if (type == float.class || type == Float.class) {
                return Float.valueOf(value);
            }
            if (type == boolean.class || type == Boolean.class) {
                return parseBoolean(value);
            }
            if (type == BigDecimal.class) {
                return new BigDecimal(value);
            }
            if (type == LocalDate.class) {
                return parseLocalDate(value);
            }
            if (type == LocalDateTime.class) {
                return parseLocalDateTime(value);
            }
            if (type.isEnum()) {
                return parseEnum(value, type);
            }
        } catch (RuntimeException e) {
            throw new BanyanException(ErrorCode.PARSE_FAILED, e);
        }
        throw conversionFailed(raw, type);
    }

    private static boolean parseBoolean(String value) {
        if ("1".equals(value) || "是".equals(value) || "true".equalsIgnoreCase(value)) {
            return true;
        }
        if ("0".equals(value) || "否".equals(value) || "false".equalsIgnoreCase(value)) {
            return false;
        }
        throw new IllegalArgumentException("无法解析布尔值: " + value);
    }

    private static LocalDate parseLocalDate(String value) {
        return parseWithFallback(value, DATE_FORMATTERS, LocalDate::parse);
    }

    private static LocalDateTime parseLocalDateTime(String value) {
        return parseWithFallback(value, DATE_TIME_FORMATTERS, LocalDateTime::parse);
    }

    private static <T> T parseWithFallback(String value, DateTimeFormatter[] formatters,
                                           BiFunction<String, DateTimeFormatter, T> parser) {
        for (DateTimeFormatter formatter : formatters) {
            try {
                return parser.apply(value, formatter);
            } catch (DateTimeParseException ignored) {
                // 尝试下一个格式
            }
        }
        throw new BanyanException(ErrorCode.PARSE_FAILED,
            new IllegalArgumentException("无法解析日期或日期时间: " + value));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object parseEnum(String value, Class<?> type) {
        return Enum.valueOf((Class<? extends Enum>) type.asSubclass(Enum.class), value);
    }

    private static BigDecimal toDecimal(Number number) {
        if (number instanceof BigDecimal decimal) {
            return decimal;
        }
        if (number instanceof BigInteger integer) {
            return new BigDecimal(integer);
        }
        if (number instanceof Integer || number instanceof Long
            || number instanceof Short || number instanceof Byte) {
            return BigDecimal.valueOf(number.longValue());
        }
        return BigDecimal.valueOf(number.doubleValue());
    }

    private static String toText(Object value) {
        if (value instanceof String text) {
            return text;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.toPlainString();
        }
        return String.valueOf(value);
    }

    private static BanyanException conversionFailed(Object value, Class<?> type) {
        String source = value == null ? "null" : value.getClass().getSimpleName();
        return new BanyanException(ErrorCode.PARSE_FAILED,
            new IllegalArgumentException("无法转换: " + source + " -> " + type.getSimpleName()));
    }
}
