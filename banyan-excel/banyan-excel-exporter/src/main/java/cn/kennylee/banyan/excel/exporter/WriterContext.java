package cn.kennylee.banyan.excel.exporter;

import java.io.File;
import java.io.InputStream;

/**
 * 行写入器的打开上下文。
 *
 * @param target    写出目标临时文件
 * @param rowType   表头类，用于列定义；按列号写出时为 {@code null}
 * @param template  模板输入流，可为 {@code null}；由导出流程负责关闭
 * @param skipRows  每个 sheet 前置留空的物理行数
 * @param columnMode 是否按列号写出（行数据为 {@code Map<String, Object>}）
 * @param <T>       行数据类型
 * @author kennylee
 * @since 0.1.0
 */
public record WriterContext<T>(File target, Class<T> rowType, InputStream template,
                               int skipRows, boolean columnMode) {
}
