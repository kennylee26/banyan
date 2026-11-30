package cn.kennylee.banyan.excel.parser.fastexcel;

import cn.kennylee.banyan.excel.parser.ParseResult;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 实现模块早停测试：最大行数真早停、末批不丢、连续空行阈值与默认关闭。
 *
 * @author kennylee
 * @since 0.1.0
 */
class EarlyStopTest {

    private final List<File> tempFiles = new ArrayList<>();

    @AfterEach
    void cleanup() {
        tempFiles.forEach(File::delete);
    }

    @Test
    @DisplayName("达到最大行数早停且最后不足一批不丢")
    void stopsAtMaxRowsAndKeepsLastPartialBatch() {
        // given
        File file = writeRows(100);
        List<Integer> batchSizes = new ArrayList<>();

        // when
        ParseResult result = FastExcelParsers.rawXlsx()
            .batchSize(7)
            .maxRows(50)
            .read(file, batch -> batchSizes.add(batch.size()));

        // then
        assertEquals(50, result.totalRows());
        assertEquals(8, result.batchCount());
        assertEquals(50, batchSizes.stream().mapToInt(Integer::intValue).sum());
        assertEquals(1, batchSizes.get(batchSizes.size() - 1), "最后一批应保留不足一批的 1 行");
        assertTrue(result.truncated());
    }

    @Test
    @DisplayName("文件行数小于上限时不早停也不截断")
    void notTruncatedWhenFileSmaller() {
        // given
        File file = writeRows(10);

        // when
        ParseResult result = FastExcelParsers.rawXlsx()
            .maxRows(50)
            .read(file, batch -> {
            });

        // then
        assertEquals(10, result.totalRows());
        assertFalse(result.truncated());
    }

    @Test
    @DisplayName("显式开启连续空行阈值时在空段处提前停止")
    void stopsAfterConsecutiveEmptyRows() {
        // given
        File file = writeGapRows();
        List<Map<String, Object>> rows = new ArrayList<>();

        // when
        ParseResult result = FastExcelParsers.rawXlsx()
            .maxConsecutiveEmptyRows(3)
            .read(file, batch -> rows.addAll(batch.rows()));

        // then
        assertEquals(2, rows.size(), "连续 3 行空后应停止，空段之后的数据不再读取");
        assertEquals("a", rows.get(0).get("A"));
        assertEquals("b", rows.get(1).get("A"));
        assertFalse(result.truncated(), "空行阈值早停不算 maxRows 截断");
    }

    @Test
    @DisplayName("默认关闭连续空行阈值时跳过空行且读取后续数据")
    void readsPastEmptyRowsByDefault() {
        // given
        File file = writeGapRows();
        List<Map<String, Object>> rows = new ArrayList<>();

        // when
        FastExcelParsers.rawXlsx().read(file, batch -> rows.addAll(batch.rows()));

        // then
        assertEquals(3, rows.size(), "空行被跳过，空段之后的数据仍被读取");
        assertEquals("c", rows.get(2).get("A"));
    }

    /**
     * 写出 count 行数据，A 列为 {@code r{i}}、B 列为数字。
     */
    private File writeRows(int count) {
        File file = tempFile();
        try (Workbook workbook = new XSSFWorkbook(); FileOutputStream out = new FileOutputStream(file)) {
            Sheet sheet = workbook.createSheet();
            for (int i = 0; i < count; i++) {
                Row row = sheet.createRow(i);
                row.createCell(0).setCellValue("r" + i);
                row.createCell(1).setCellValue(i);
            }
            workbook.write(out);
        } catch (IOException e) {
            throw new IllegalStateException("写入测试夹具失败", e);
        }
        return file;
    }

    /**
     * 两行数据、三行空、一行数据。
     */
    private File writeGapRows() {
        File file = tempFile();
        try (Workbook workbook = new XSSFWorkbook(); FileOutputStream out = new FileOutputStream(file)) {
            Sheet sheet = workbook.createSheet();
            sheet.createRow(0).createCell(0).setCellValue("a");
            sheet.createRow(1).createCell(0).setCellValue("b");
            sheet.createRow(2);
            sheet.createRow(3);
            sheet.createRow(4);
            sheet.createRow(5).createCell(0).setCellValue("c");
            workbook.write(out);
        } catch (IOException e) {
            throw new IllegalStateException("写入测试夹具失败", e);
        }
        return file;
    }

    private File tempFile() {
        try {
            File file = File.createTempFile("early-stop-", ".xlsx");
            tempFiles.add(file);
            return file;
        } catch (IOException e) {
            throw new IllegalStateException("创建临时文件失败", e);
        }
    }
}
