package cn.kennylee.banyan.thirdparty.log;

import org.slf4j.event.Level;

/**
 * 交换日志的输出接口。
 *
 * <p>核心模块提供基于 slf4j 的默认实现；使用方可替换为自定义实现（例如自定义格式，
 * 或同时上报指标）。替换后日志选项（脱敏、忽略、截断、级别）的语义不变——
 * 级别由调用流程按选项判定后传入本接口。</p>
 *
 * <p>实现只需按级别与类别输出消息，<b>不负责</b>脱敏与截断：那两项由流程在传入前完成。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
@FunctionalInterface
public interface ExchangeLogger {

    /**
     * 输出一条日志。
     *
     * @param level    日志级别
     * @param category 日志类别：摘要、请求、请求头、请求体、响应、响应头、响应体、重试、降级
     * @param message  日志内容；已按选项脱敏与截断
     */
    void log(Level level, String category, String message);
}
