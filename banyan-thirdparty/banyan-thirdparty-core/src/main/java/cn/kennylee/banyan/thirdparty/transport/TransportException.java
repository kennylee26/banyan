package cn.kennylee.banyan.thirdparty.transport;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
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
        // JDK HttpClient 把连接阶段的超时包在 IOException 里，消息含 connect 字样
        if (cause instanceof IOException && cause.getMessage() != null
                && cause.getMessage().toLowerCase().contains("connect")) {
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
