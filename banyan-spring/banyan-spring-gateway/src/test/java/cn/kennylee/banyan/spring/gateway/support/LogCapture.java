package cn.kennylee.banyan.spring.gateway.support;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 测试用日志捕获：把指定 logger 的事件收集到列表里。
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class LogCapture implements AutoCloseable {

    private final Logger logger;
    private final Level previousLevel;
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    private LogCapture(Logger logger) {
        this.logger = logger;
        this.previousLevel = logger.getLevel();
        appender.start();
        logger.addAppender(appender);
        logger.setLevel(Level.DEBUG);
    }

    /**
     * 捕获指定类 logger 的日志。
     *
     * @param type logger 所属类型
     * @return 捕获器
     */
    public static LogCapture attach(Class<?> type) {
        return new LogCapture((Logger) LoggerFactory.getLogger(type));
    }

    /**
     * 按 logger 名捕获日志。
     *
     * @param name logger 名
     * @return 捕获器
     */
    public static LogCapture attach(String name) {
        return new LogCapture((Logger) LoggerFactory.getLogger(name));
    }

    /**
     * 全部日志事件。
     *
     * @return 事件列表
     */
    public List<ILoggingEvent> events() {
        return appender.list;
    }

    /**
     * 指定级别的日志消息。
     *
     * @param level 级别
     * @return 消息列表
     */
    public List<String> messages(Level level) {
        return appender.list.stream()
                .filter(e -> e.getLevel() == level)
                .map(ILoggingEvent::getFormattedMessage)
                .toList();
    }

    /**
     * DEBUG 级日志消息。
     *
     * @return 消息列表
     */
    public List<String> debugMessages() {
        return messages(Level.DEBUG);
    }

    /**
     * WARN 级日志消息。
     *
     * @return 消息列表
     */
    public List<String> warnMessages() {
        return messages(Level.WARN);
    }

    @Override
    public void close() {
        logger.detachAppender(appender);
        logger.setLevel(previousLevel);
    }
}
