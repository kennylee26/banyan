package cn.kennylee.banyan.thirdparty.log;

import org.slf4j.event.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * 收集式日志替身：记录每条日志的级别、类别与内容，供测试断言。
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class CollectingLogger implements ExchangeLogger {

    /** 收到的日志。 */
    private final List<Entry> entries = new ArrayList<>();

    @Override
    public void log(Level level, String category, String message) {
        entries.add(new Entry(level, category, message));
    }

    /**
     * 获取收到的全部日志。
     *
     * @return 日志列表
     */
    public List<Entry> entries() {
        return List.copyOf(entries);
    }

    /**
     * 是否有指定级别与类别的日志。
     *
     * @param level    级别
     * @param category 类别（包含匹配）
     * @return true 表示有
     */
    public boolean has(Level level, String category) {
        return entries.stream().anyMatch(e -> e.level() == level && e.category().contains(category));
    }

    /**
     * 获取最后一条摘要日志的内容。
     *
     * @return 摘要内容；没有时为空串
     */
    public String summary() {
        return entries.stream()
                .filter(e -> e.category().contains("摘要"))
                .map(Entry::message)
                .reduce((first, second) -> second)
                .orElse("");
    }

    /**
     * 一条日志。
     *
     * @param level    级别
     * @param category 类别
     * @param message  内容
     */
    public record Entry(Level level, String category, String message) {
    }
}
