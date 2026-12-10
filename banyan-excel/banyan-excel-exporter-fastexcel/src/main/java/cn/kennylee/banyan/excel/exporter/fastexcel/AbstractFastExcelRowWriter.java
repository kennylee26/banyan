package cn.kennylee.banyan.excel.exporter.fastexcel;

import cn.idev.excel.ExcelWriter;
import cn.idev.excel.write.metadata.WriteSheet;
import cn.kennylee.banyan.commons.error.BanyanException;
import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.excel.exporter.ExcelRowWriter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * FastExcel 行写入器公共骨架：持有底层写入器，提供逐批写入与关闭。
 *
 * @param <T> 行数据类型
 * @author kennylee
 * @since 0.1.0
 */
abstract class AbstractFastExcelRowWriter<T> implements ExcelRowWriter<T> {

    /** 最大列索引，对应 xlsx 物理上限第 16384 列（列名 XFD）。 */
    private static final int MAX_COLUMN_INDEX = 16383;

    /** 底层写入器。 */
    protected ExcelWriter writer;

    /** 当前 sheet。 */
    protected WriteSheet writeSheet;

    /** 是否按列号写出。 */
    protected boolean columnMode;

    /** 每个 sheet 前置留空的物理行数。 */
    protected int skipRows;

    @Override
    public void write(List<T> rows) {
        if (columnMode) {
            writer.write(toColumnRows(rows), writeSheet);
        } else {
            writer.write(rows, writeSheet);
        }
    }

    @Override
    public void close() throws IOException {
        if (writer != null) {
            writer.close();
        }
    }

    /**
     * 把「大写列名 → 值」的行转成按列顺序排列的值行，缺列补 {@code null}。
     */
    @SuppressWarnings("unchecked")
    private List<List<Object>> toColumnRows(List<T> rows) {
        List<Map<String, Object>> maps = (List<Map<String, Object>>) rows;
        int width = 0;
        for (Map<String, Object> map : maps) {
            for (String column : map.keySet()) {
                width = Math.max(width, columnIndex(column) + 1);
            }
        }
        List<List<Object>> result = new ArrayList<>(maps.size());
        for (Map<String, Object> map : maps) {
            List<Object> line = new ArrayList<>(width);
            for (int i = 0; i < width; i++) {
                line.add(null);
            }
            for (Map.Entry<String, Object> entry : map.entrySet()) {
                line.set(columnIndex(entry.getKey()), protectValue(entry.getValue()));
            }
            result.add(line);
        }
        return result;
    }

    /** 写出前的值保护：默认原样，子类可按格式覆盖（如 CSV 公式转义）。 */
    protected Object protectValue(Object value) {
        return value;
    }

    private static int columnIndex(String column) {
        if (column == null || column.isEmpty()) {
            throw new BanyanException(ErrorCode.EXPORT_CONFIG_INVALID, "column");
        }
        // 最大列 XFD 只有 3 个字母，超过即越界；提前拦截可避免进位累加溢出。
        if (column.length() > 3) {
            throw new BanyanException(ErrorCode.EXPORT_CONFIG_INVALID, "column:" + column);
        }
        int index = 0;
        for (int i = 0; i < column.length(); i++) {
            char c = column.charAt(i);
            if (c < 'A' || c > 'Z') {
                throw new BanyanException(ErrorCode.EXPORT_CONFIG_INVALID, "column:" + column);
            }
            index = index * 26 + (c - 'A' + 1);
        }
        index = index - 1;
        if (index > MAX_COLUMN_INDEX) {
            throw new BanyanException(ErrorCode.EXPORT_CONFIG_INVALID, "column:" + column);
        }
        return index;
    }
}
