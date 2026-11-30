package cn.kennylee.banyan.excel.parser.fastexcel;

import cn.idev.excel.metadata.data.ReadCellData;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 把 fastexcel 的单元格数据转成纯 JDK 原生值。
 *
 * <p>优先使用 {@link ReadCellData#getData()}（数字为 {@link BigDecimal}、日期为 {@link LocalDateTime}、
 * 字符串与布尔为对应包装类型）；数字改用 {@link ReadCellData#getOriginalNumberValue()} 以避开 15 位有效数字舍入。
 * 本类只在实现模块内使用，fastexcel 类型不越过模块边界。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
final class CellValues {

    private CellValues() {
    }

    /**
     * 取单元格的原生值；空单元格返回 {@code null}。
     *
     * @param cell 单元格数据，可为 {@code null}
     * @return 纯 JDK 原生值或 {@code null}
     */
    static Object toValue(ReadCellData<?> cell) {
        if (cell == null) {
            return null;
        }
        Object data = cell.getData();
        if (data instanceof LocalDateTime) {
            return data;
        }
        if (data instanceof BigDecimal) {
            BigDecimal original = cell.getOriginalNumberValue();
            return original == null ? data : original;
        }
        if (data != null) {
            return data;
        }
        if (cell.getOriginalNumberValue() != null) {
            return cell.getOriginalNumberValue();
        }
        if (cell.getStringValue() != null) {
            return cell.getStringValue();
        }
        if (cell.getBooleanValue() != null) {
            return cell.getBooleanValue();
        }
        return null;
    }
}
