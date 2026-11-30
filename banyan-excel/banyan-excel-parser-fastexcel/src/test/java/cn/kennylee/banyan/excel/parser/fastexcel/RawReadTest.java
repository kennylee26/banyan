package cn.kennylee.banyan.excel.parser.fastexcel;

import cn.kennylee.banyan.excel.parser.ExcelCells;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * 实现模块无表头读取测试：按列号返回 Map、原生值保精度、空列过滤与 CSV 字符串。
 *
 * @author kennylee
 * @since 0.1.0
 */
class RawReadTest {

    private final List<File> tempFiles = new ArrayList<>();

    @AfterEach
    void cleanup() {
        tempFiles.forEach(File::delete);
    }

    @Test
    @DisplayName("无表头按列号读取，数值取原始值不受显示格式影响")
    void readsRawNumbersWithoutDisplayLoss() {
        // given
        File file = writeRawFixture();
        List<Map<String, Object>> rows = new ArrayList<>();

        // when
        FastExcelParsers.rawXlsx().read(file, batch -> rows.addAll(batch.rows()));

        // then
        assertEquals(2, rows.size(), "空行应被跳过，只剩两行有数据");
        Map<String, Object> first = rows.get(0);
        assertEquals(Set.of("A", "B", "C", "D", "E"), first.keySet());
        assertEquals(0, new BigDecimal("3.7").compareTo(ExcelCells.as(first, "A", BigDecimal.class)),
            "3.7 配整数格式不应变成 4");
        assertEquals(0, new BigDecimal("12345.678").compareTo(ExcelCells.as(first, "B", BigDecimal.class)),
            "科学计数格式不应丢精度");
        assertEquals("007", ExcelCells.as(first, "C", String.class));
        assertEquals(LocalDate.of(2026, 11, 30), ExcelCells.as(first, "D", LocalDate.class));
        assertEquals(Boolean.TRUE, ExcelCells.as(first, "E", Boolean.class));

        Map<String, Object> second = rows.get(1);
        assertEquals(Set.of("A"), second.keySet(), "空列不应进 Map");
        assertEquals("x", second.get("A"));
    }

    @Test
    @DisplayName("CSV 按列号读取为字符串并由 as 兜底转换")
    void readsCsvAsStrings() throws IOException {
        // given
        File file = tempFile(".csv");
        Files.writeString(file.toPath(), "3.7,2026/11/30,007,true\n,,\n", StandardCharsets.UTF_8);
        List<Map<String, Object>> rows = new ArrayList<>();

        // when
        FastExcelParsers.rawCsv().read(file, batch -> rows.addAll(batch.rows()));

        // then
        assertEquals(1, rows.size(), "全空单元格的 ,, 行应整行跳过");
        Map<String, Object> row = rows.get(0);
        assertEquals(0, new BigDecimal("3.7").compareTo(ExcelCells.as(row, "A", BigDecimal.class)));
        assertEquals(LocalDate.of(2026, 11, 30), ExcelCells.as(row, "B", LocalDate.class));
        assertEquals("007", ExcelCells.as(row, "C", String.class));
        assertEquals(Boolean.TRUE, ExcelCells.as(row, "D", Boolean.class));
    }

    @Test
    @DisplayName("全为空单元格的行整行跳过且不计数")
    void skipsEmptyRows() {
        // given
        File file = writeRawFixture();
        List<Map<String, Object>> rows = new ArrayList<>();

        // when
        var result = FastExcelParsers.rawXlsx().read(file, batch -> rows.addAll(batch.rows()));

        // then
        assertFalse(result.truncated());
        assertEquals(rows.size(), result.totalRows(), "空行不应计入 totalRows");
    }

    private File writeRawFixture() {
        File file = tempFile(".xlsx");
        try (Workbook workbook = new XSSFWorkbook(); FileOutputStream out = new FileOutputStream(file)) {
            Sheet sheet = workbook.createSheet();
            CellStyle integerStyle = workbook.createCellStyle();
            integerStyle.setDataFormat(workbook.createDataFormat().getFormat("0"));
            CellStyle scientificStyle = workbook.createCellStyle();
            scientificStyle.setDataFormat(workbook.createDataFormat().getFormat("0.00E+00"));
            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(workbook.createDataFormat().getFormat("yyyy/mm/dd"));

            Row row = sheet.createRow(0);
            Cell a = row.createCell(0);
            a.setCellValue(3.7);
            a.setCellStyle(integerStyle);
            Cell b = row.createCell(1);
            b.setCellValue(12345.678);
            b.setCellStyle(scientificStyle);
            row.createCell(2).setCellValue("007");
            Cell d = row.createCell(3);
            d.setCellValue(LocalDate.of(2026, 11, 30));
            d.setCellStyle(dateStyle);
            row.createCell(4).setCellValue(true);

            sheet.createRow(1);

            Row onlyA = sheet.createRow(2);
            onlyA.createCell(0).setCellValue("x");

            workbook.write(out);
        } catch (IOException e) {
            throw new IllegalStateException("写入测试夹具失败", e);
        }
        return file;
    }

    private File tempFile(String suffix) {
        try {
            File file = File.createTempFile("raw-read-", suffix);
            tempFiles.add(file);
            return file;
        } catch (IOException e) {
            throw new IllegalStateException("创建临时文件失败", e);
        }
    }
}
