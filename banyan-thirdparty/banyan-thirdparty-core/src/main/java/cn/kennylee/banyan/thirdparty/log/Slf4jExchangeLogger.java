package cn.kennylee.banyan.thirdparty.log;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * 基于 slf4j 的默认日志输出。
 *
 * <p>日志器名固定为 {@code cn.kennylee.banyan.thirdparty.exchange}，
 * 使用方按该名称配置级别即可控制交换日志的输出。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class Slf4jExchangeLogger implements ExchangeLogger {

    /** 日志器名。 */
    public static final String LOGGER_NAME = "cn.kennylee.banyan.thirdparty.exchange";

    /** 底层日志器。 */
    private final Logger logger;

    /**
     * 构造默认实现，使用固定日志器名。
     */
    public Slf4jExchangeLogger() {
        this(LoggerFactory.getLogger(LOGGER_NAME));
    }

    /**
     * 构造默认实现，使用给定日志器。
     *
     * @param logger 底层日志器，非空
     */
    public Slf4jExchangeLogger(Logger logger) {
        this.logger = logger;
    }

    @Override
    public void log(Level level, String category, String message) {
        switch (level) {
            case ERROR -> {
                if (logger.isErrorEnabled()) {
                    logger.error("[{}] {}", category, message);
                }
            }
            case WARN -> {
                if (logger.isWarnEnabled()) {
                    logger.warn("[{}] {}", category, message);
                }
            }
            case INFO -> {
                if (logger.isInfoEnabled()) {
                    logger.info("[{}] {}", category, message);
                }
            }
            case DEBUG -> {
                if (logger.isDebugEnabled()) {
                    logger.debug("[{}] {}", category, message);
                }
            }
            case TRACE -> {
                if (logger.isTraceEnabled()) {
                    logger.trace("[{}] {}", category, message);
                }
            }
            default -> {
                if (logger.isInfoEnabled()) {
                    logger.info("[{}] {}", category, message);
                }
            }
        }
    }
}
