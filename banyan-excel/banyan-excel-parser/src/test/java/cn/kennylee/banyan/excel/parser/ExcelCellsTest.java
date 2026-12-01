package cn.kennylee.banyan.excel.parser;

import cn.kennylee.banyan.commons.error.BanyanException;
import cn.kennylee.banyan.commons.error.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 公共层列号工具与单元格取值测试：列名换算、原生值转换与严格失败语义。
 *
 * @author kennylee
 * @since 0.1.0
 */
class ExcelCellsTest {

    @Test
    @DisplayName("列索引按 Excel 规则转大写列名")
    void indexToColumn() {
        // given / when / then
        assertEquals("A", ExcelCells.indexToColumn(0));
        assertEquals("Z", ExcelCells.indexToColumn(25));
        assertEquals("AA", ExcelCells.indexToColumn(26));
        assertEquals("AZ", ExcelCells.indexToColumn(51));
        assertEquals("BA", ExcelCells.indexToColumn(52));
        assertEquals("XFD", ExcelCells.indexToColumn(16383));
    }

    @Test
    @DisplayName("大写列名转列索引且可往返")
    void columnToIndex() {
        // given / when / then
        assertEquals(0, ExcelCells.columnToIndex("A"));
        assertEquals(25, ExcelCells.columnToIndex("Z"));
        assertEquals(26, ExcelCells.columnToIndex("AA"));
        assertEquals(16383, ExcelCells.columnToIndex("XFD"));
        for (int index : new int[] {0, 1, 25, 26, 51, 52, 700, 16383}) {
            assertEquals(index, ExcelCells.columnToIndex(ExcelCells.indexToColumn(index)));
        }
    }

    @Test
    @DisplayName("非法列索引抛配置异常")
    void rejectsInvalidIndex() {
        // given / when / then
        assertErrorCode(ErrorCode.PARSE_CONFIG_INVALID, () -> ExcelCells.indexToColumn(-1));
        assertErrorCode(ErrorCode.PARSE_CONFIG_INVALID, () -> ExcelCells.indexToColumn(16384));
    }

    @Test
    @DisplayName("非法列名抛配置异常")
    void rejectsInvalidColumn() {
        // given / when / then
        assertErrorCode(ErrorCode.PARSE_CONFIG_INVALID, () -> ExcelCells.columnToIndex(null));
        assertErrorCode(ErrorCode.PARSE_CONFIG_INVALID, () -> ExcelCells.columnToIndex(""));
        assertErrorCode(ErrorCode.PARSE_CONFIG_INVALID, () -> ExcelCells.columnToIndex("a"));
        assertErrorCode(ErrorCode.PARSE_CONFIG_INVALID, () -> ExcelCells.columnToIndex("A1"));
        assertErrorCode(ErrorCode.PARSE_CONFIG_INVALID, () -> ExcelCells.columnToIndex("XFE"));
    }

    @Test
    @DisplayName("超长列名抛配置异常且不整数溢出")
    void rejectsOverlongColumn() {
        // given / when / then
        assertErrorCode(ErrorCode.PARSE_CONFIG_INVALID, () -> ExcelCells.columnToIndex("AAAAAAAAAA"));
    }

    @Test
    @DisplayName("非法布尔字符串抛解析异常")
    void rejectsInvalidBoolean() {
        // given / when / then
        assertErrorCode(ErrorCode.PARSE_FAILED, () -> ExcelCells.as(row("A", "abc"), "A", Boolean.class));
    }

    @Test
    @DisplayName("as 从原始 BigDecimal 转 decimal/double/float 不丢精度")
    void convertsDecimal() {
        // given
        Map<String, Object> row = row("A", new BigDecimal("3.7"));

        // when / then
        assertEquals(0, new BigDecimal("3.7").compareTo(ExcelCells.as(row, "A", BigDecimal.class)));
        assertEquals(3.7d, ExcelCells.as(row, "A", double.class));
        assertEquals(3.7f, ExcelCells.as(row, "A", float.class));
        assertErrorCode(ErrorCode.PARSE_FAILED, () -> ExcelCells.as(row, "A", int.class));
    }

    @Test
    @DisplayName("as 从原始 BigDecimal 转整数与长整型")
    void convertsDecimalToInteger() {
        // given
        Map<String, Object> row = row("A", new BigDecimal("42"));

        // when / then
        assertEquals(42, ExcelCells.as(row, "A", int.class));
        assertEquals(42L, ExcelCells.as(row, "A", long.class));
    }

    @Test
    @DisplayName("as 从 BigDecimal 转 short 与 byte")
    void convertsDecimalToShortAndByte() {
        // given
        Map<String, Object> shortRow = row("A", new BigDecimal("12"));
        Map<String, Object> byteRow = row("B", new BigDecimal("7"));

        // when / then
        assertEquals((short) 12, ExcelCells.as(shortRow, "A", short.class));
        assertEquals((byte) 7, ExcelCells.as(byteRow, "B", byte.class));
        assertErrorCode(ErrorCode.PARSE_FAILED,
            () -> ExcelCells.as(row("A", new BigDecimal("40000")), "A", short.class));
    }

    @Test
    @DisplayName("as 从字符串转日期与数字，复用多格式兜底")
    void convertsString() {
        // given
        Map<String, Object> dateRow = row("A", "2026/11/30");
        Map<String, Object> numRow = row("B", "1.2300");
        Map<String, Object> leadingZero = row("C", "007");

        // when / then
        assertEquals(LocalDate.of(2026, 11, 30), ExcelCells.as(dateRow, "A", LocalDate.class));
        assertEquals(0, new BigDecimal("1.2300").compareTo(ExcelCells.as(numRow, "B", BigDecimal.class)));
        assertEquals(7, ExcelCells.as(leadingZero, "C", int.class));
        assertErrorCode(ErrorCode.PARSE_FAILED, () -> ExcelCells.as(numRow, "B", int.class));
        assertErrorCode(ErrorCode.PARSE_FAILED, () -> ExcelCells.as(row("E", "abc"), "E", int.class));
    }

    @Test
    @DisplayName("as 从 LocalDateTime 取 LocalDate 或保留原值")
    void convertsDateTime() {
        // given
        LocalDateTime dateTime = LocalDateTime.of(2026, 11, 30, 13, 45, 6);
        Map<String, Object> row = row("A", dateTime);

        // when / then
        assertEquals(dateTime.toLocalDate(), ExcelCells.as(row, "A", LocalDate.class));
        assertEquals(dateTime, ExcelCells.as(row, "A", LocalDateTime.class));
    }

    @Test
    @DisplayName("as 缺列、空行或空值返回 null")
    void returnsNullForAbsent() {
        // given
        Map<String, Object> row = new HashMap<>();
        row.put("A", null);

        // when / then
        assertNull(ExcelCells.as(row, "A", String.class));
        assertNull(ExcelCells.as(row, "Z", String.class));
        assertNull(ExcelCells.as(null, "A", String.class));
    }

    @Test
    @DisplayName("as 类型不兼容抛解析异常")
    void rejectsIncompatible() {
        // given / when / then
        assertErrorCode(ErrorCode.PARSE_FAILED, () -> ExcelCells.as(row("A", true), "A", LocalDate.class));
        assertErrorCode(ErrorCode.PARSE_FAILED, () -> ExcelCells.as(row("A", 3.7d), "A", LocalDate.class));
    }

    @Test
    @DisplayName("as 目标类型为空抛必需异常")
    void rejectsNullType() {
        // given / when / then
        assertErrorCode(ErrorCode.PARSE_REQUIRED, () -> ExcelCells.as(row("A", "x"), "A", null));
    }

    private static Map<String, Object> row(String column, Object value) {
        Map<String, Object> map = new HashMap<>();
        map.put(column, value);
        return map;
    }

    private static void assertErrorCode(ErrorCode expected, org.junit.jupiter.api.function.Executable action) {
        BanyanException exception = assertThrows(BanyanException.class, action);
        assertEquals(expected, exception.getErrorCode());
    }
}
