package cn.kennylee.banyan.thirdparty.transport;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.util.Locale;
import java.util.Objects;

/**
 * 传输失败异常。
 *
 * <p>按原始异常的类型归类为读取超时、连接失败或其它，并保留原始异常作为异常链，
 * 供调用流程做失败分类与重试判定。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public class TransportException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** 失败归类。 */
    private final TransportFailure failure;

    /**
     * 构造传输异常。
     *
     * @param failure 失败归类，非空
     * @param cause   原始异常
     */
    protected TransportException(TransportFailure failure, Throwable cause) {
        super(cause == null ? null : cause.getMessage(), cause);
        this.failure = Objects.requireNonNull(failure, "失败归类不能为空");
    }

    /**
     * 按原始异常的类型归类构造传输异常。
     *
     * <p>读取超时与连接失败各自归类，其余归为其它。原始异常已是传输异常时沿用其归类。</p>
     *
     * @param cause 原始异常，非空
     * @return 传输异常
     */
    public static TransportException of(Throwable cause) {
        Objects.requireNonNull(cause, "原始异常不能为空");
        if (cause instanceof TransportException transportException) {
            return transportException;
        }
        return new TransportException(classify(cause), cause);
    }

    /**
     * 显式指定归类构造传输异常。
     *
     * @param failure 失败归类，非空
     * @param cause   原始异常
     * @return 传输异常
     */
    public static TransportException of(TransportFailure failure, Throwable cause) {
        return new TransportException(failure, cause);
    }

    /**
     * 构造归类为读取超时的传输异常。
     *
     * <p>供自定义传输实现显式标注超时使用：底层 HTTP 客户端的超时异常类型不在自动识别
     * 范围内时，用本工厂即可保证归类正确。</p>
     *
     * @param cause 原始异常，非空
     * @return 传输异常
     */
    public static TransportException timeout(Throwable cause) {
        return new TransportException(TransportFailure.TIMEOUT,
                Objects.requireNonNull(cause, "原始异常不能为空"));
    }

    /**
     * 按异常类型归类。
     *
     * @param cause 原始异常
     * @return 失败归类
     */
    public static TransportFailure classify(Throwable cause) {
        if (cause instanceof TransportException transportException) {
            return transportException.getFailure();
        }
        if (cause instanceof HttpTimeoutException || cause instanceof SocketTimeoutException) {
            return TransportFailure.TIMEOUT;
        }
        if (cause instanceof ConnectException || cause instanceof UnknownHostException) {
            return TransportFailure.CONNECT;
        }
        // 自定义 HTTP 客户端（OkHttp / Apache 等）的超时异常类型不在上面的 JDK 类型里，
        // 按类名或消息兜底识别（OkHttp 读超时会抛 InterruptedIOException，消息为 "timeout"）；
        // 显式 timeout(...) 仍是更可靠的标注方式
        if (cause.getClass().getSimpleName().toLowerCase(Locale.ROOT).contains("timeout")) {
            return TransportFailure.TIMEOUT;
        }
        if (cause.getMessage() != null
                && cause.getMessage().toLowerCase(Locale.ROOT).contains("timeout")) {
            return TransportFailure.TIMEOUT;
        }
        // JDK HttpClient 把连接阶段的超时包在 IOException 里，消息含 connect 字样
        if (cause instanceof IOException && cause.getMessage() != null
                && cause.getMessage().toLowerCase(Locale.ROOT).contains("connect")) {
            return TransportFailure.CONNECT;
        }
        return TransportFailure.OTHER;
    }

    /**
     * 获取失败归类。
     *
     * @return 失败归类
     */
    public TransportFailure getFailure() {
        return failure;
    }
}
