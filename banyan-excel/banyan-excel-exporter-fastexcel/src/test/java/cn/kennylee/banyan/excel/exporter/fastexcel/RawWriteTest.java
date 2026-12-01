package cn.kennylee.banyan.excel.exporter.fastexcel;

import cn.kennylee.banyan.excel.exporter.BatchSource;
import cn.kennylee.banyan.commons.error.BanyanException;
import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.excel.exporter.ExcelExportResult;
import cn.kennylee.banyan.excel.exporter.ExportCursor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 实现模块按列号写出测试：无表头、列位置正确、skipRows 物理行号与分 sheet 同样跳过。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RawWriteTest {

    @Test
    @DisplayName("按列号写出无表头且列位置正确")
    void writesRawWithoutHeader() throws IOException {
        // given
        List<Map<String, Object>> data = List.of(row("x1", 1, "z1"), row("x2", null, "z2"));

        // when
        ExcelExportResult result = FastExcelExporters.rawXlsx(source(data)).export();

        // then
        try (Workbook workbook = new XSSFWorkbook(new FileInputStream(result.file()))) {
            Sheet sheet = workbook.getSheetAt(0);
            Row first = sheet.getRow(0);
            assertEquals("x1", first.getCell(0).getStringCellValue());
            assertEquals(1, (int) first.getCell(1).getNumericCellValue());
            assertEquals("z1", first.getCell(2).getStringCellValue());
            Row second = sheet.getRow(1);
            assertEquals("x2", second.getCell(0).getStringCellValue());
            assertEquals("z2", second.getCell(2).getStringCellValue());
            assertTrue(cellIsBlank(second, 1), "缺列不应串位");
        }
        result.deleteFile();
    }

    @Test
    @DisplayName("skipRows 让数据从物理第 N+1 行开始")
    void skipsRowsBeforeData() throws IOException {
        // given
        List<Map<String, Object>> data = List.of(row("a", 1, "c"));

        // when
        ExcelExportResult result = FastExcelExporters.rawXlsx(source(data)).skipRows(3).export();

        // then
        assertNotNull(result.file());
        try (Workbook workbook = new XSSFWorkbook(new FileInputStream(result.file()))) {
            Sheet sheet = workbook.getSheetAt(0);
            assertNull(sheet.getRow(0), "前 3 行应留空");
            assertNull(sheet.getRow(1));
            assertNull(sheet.getRow(2));
            assertEquals("a", sheet.getRow(3).getCell(0).getStringCellValue(), "数据应落在物理第 4 行");
        }
        result.deleteFile();
    }

    @Test
    @DisplayName("自动分 sheet 时每个 sheet 同样跳过前置行")
    void skipsRowsOnEverySheet() throws IOException {
        // given
        List<Map<String, Object>> data = List.of(row("a", 1, "c"), row("b", 2, "d"), row("e", 3, "f"));

        // when
        ExcelExportResult result = FastExcelExporters.rawXlsx(source(data))
            .sheetCapacity(3)
            .skipRows(1)
            .export();

        // then
        try (Workbook workbook = new XSSFWorkbook(new FileInputStream(result.file()))) {
            Sheet first = workbook.getSheetAt(0);
            assertNull(first.getRow(0));
            assertEquals("a", first.getRow(1).getCell(0).getStringCellValue());
            assertEquals("b", first.getRow(2).getCell(0).getStringCellValue());
            Sheet second = workbook.getSheetAt(1);
            assertNull(second.getRow(0), "第二个 sheet 也应跳过首行");
            assertEquals("e", second.getRow(1).getCell(0).getStringCellValue());
        }
        result.deleteFile();
    }

    @Test
    @DisplayName("CSV 按列号写出无表头")
    void writesRawCsvWithoutHeader() throws IOException {
        // given
        List<Map<String, Object>> data = List.of(row("x1", 1, "z1"));

        // when
        ExcelExportResult result = FastExcelExporters.rawCsv(source(data)).export();

        // then
        List<String> lines = Files.readAllLines(result.file().toPath(), StandardCharsets.UTF_8);
        assertEquals(1, lines.size(), "CSV 不应多出表头行");
        String line = lines.get(0).replace("﻿", "");
        assertEquals(List.of("x1", "1", "z1"), List.of(line.split(",", -1)));
        result.deleteFile();
    }

    @Test
    @DisplayName("超出 XFD 的三字母列名抛配置异常而非底层库异常")
    void rejectsColumnBeyondXfd() {
        // given
        Map<String, Object> bad = new LinkedHashMap<>();
        bad.put("XFE", "value");

        // when
        BanyanException exception = assertThrows(BanyanException.class,
            () -> FastExcelExporters.rawXlsx(source(List.of(bad))).export());

        // then
        assertEquals(ErrorCode.EXPORT_CONFIG_INVALID, exception.getErrorCode());
    }

    private static Map<String, Object> row(String a, Integer b, String c) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("A", a);
        if (b != null) {
            row.put("B", b);
        }
        row.put("C", c);
        return row;
    }

    private static boolean cellIsBlank(Row row, int index) {
        Cell cell = row.getCell(index);
        return cell == null || cell.getCellType() == CellType.BLANK
            || (cell.getCellType() == CellType.STRING && cell.getStringCellValue().isEmpty());
    }

    private static BatchSource<Map<String, Object>> source(List<Map<String, Object>> data) {
        return new BatchSource<>() {
            @Override
            public List<Map<String, Object>> loadNextBatch(ExportCursor cursor, int batchSize) {
                int from = cursor.exportedCount();
                if (from >= data.size()) {
                    return List.of();
                }
                int to = Math.min(data.size(), from + batchSize);
                return new ArrayList<>(data.subList(from, to));
            }
        };
    }
}
