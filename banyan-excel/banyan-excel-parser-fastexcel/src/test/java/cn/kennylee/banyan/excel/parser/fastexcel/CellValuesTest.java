package cn.kennylee.banyan.excel.parser.fastexcel;

import cn.idev.excel.enums.CellDataTypeEnum;
import cn.idev.excel.metadata.data.ReadCellData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 单元格取值测试：数字优先取未舍入原始值、日期取原生对象、空单元格返回 null。
 *
 * @author kennylee
 * @since 0.1.0
 */
class CellValuesTest {

    @Test
    @DisplayName("数字优先取未舍入的原始值")
    void prefersOriginalNumberValue() {
        // given
        ReadCellData<BigDecimal> cell = new ReadCellData<>();
        cell.setType(CellDataTypeEnum.NUMBER);
        cell.setData(new BigDecimal("1.23456789012346E+19"));
        cell.setNumberValue(new BigDecimal("1.23456789012346E+19"));
        cell.setOriginalNumberValue(new BigDecimal("12345678901234567890"));

        // when
        Object value = CellValues.toValue(cell);

        // then
        assertEquals(0, new BigDecimal("12345678901234567890").compareTo((BigDecimal) value));
    }

    @Test
    @DisplayName("日期取 fastexcel 已填好的原生对象")
    void returnsLocalDateTime() {
        // given
        LocalDateTime dateTime = LocalDateTime.of(2026, 11, 30, 13, 45, 6);
        ReadCellData<LocalDateTime> cell = new ReadCellData<>();
        cell.setType(CellDataTypeEnum.NUMBER);
        cell.setData(dateTime);

        // when / then
        assertEquals(dateTime, CellValues.toValue(cell));
    }

    @Test
    @DisplayName("空单元格与 null 返回 null")
    void returnsNullForEmpty() {
        // given
        ReadCellData<String> cell = new ReadCellData<>();
        cell.setType(CellDataTypeEnum.EMPTY);

        // when / then
        assertNull(CellValues.toValue(cell));
        assertNull(CellValues.toValue(null));
    }
}
