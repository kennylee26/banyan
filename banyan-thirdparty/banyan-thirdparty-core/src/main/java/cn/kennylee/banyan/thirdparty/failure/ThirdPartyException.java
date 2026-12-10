package cn.kennylee.banyan.thirdparty.failure;

import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.commons.error.Messages;
import cn.kennylee.banyan.thirdparty.exchange.ExchangeSnapshot;

import java.util.Objects;

/**
 * 第三方调用失败的异常基类。
 *
 * <p>服务器类失败抛 {@link ThirdPartyServerException}，其中读取超时抛其子类
 * {@link ThirdPartyTimeoutException}；业务类失败抛 {@link ThirdPartyBusinessException}。
 * 三者都是本类的子类，调用方可以只捕获本类。</p>
 *
 * <p>异常消息与文本输出只含摘要：客户端名、请求方法、请求地址、响应状态码、
 * 第三方原始码与消息、尝试次数、耗时。<b>不含任何请求头、响应头、请求体与响应体</b>——
 * 那些值通过 {@link #getSnapshot()} 显式取得，避免异常被框架默认打印或序列化时泄露凭据。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public class ThirdPartyException extends RuntimeException {

    /** 客户端名称。 */
    private final String clientName;

    /** 失败分类与第三方原始信息。 */
    private final Failure failure;

    /** 本库侧错误码。 */
    private final ErrorCode errorCode;

    /** 交换快照；组装阶段失败时可能为 null。 */
    private transient ExchangeSnapshot snapshot;

    /** 是否可按策略重试。 */
    private boolean retryable;

    /** 摘要：请求方法。 */
    private transient String summaryMethod;

    /** 摘要：请求地址。 */
    private transient String summaryUrl;

    /** 摘要：响应状态码。 */
    private transient int summaryStatus;

    /** 摘要：尝试次数。 */
    private transient int summaryAttempts;

    /** 摘要：耗时（毫秒）。 */
    private transient long summaryDurationMillis;

    /**
     * 构造异常。
     *
     * @param clientName 客户端名称
     * @param failure    失败分类与第三方原始信息，非空
     * @param errorCode  本库侧错误码
     * @param cause      原始异常，可为 null
     */
    protected ThirdPartyException(String clientName, Failure failure, ErrorCode errorCode, Throwable cause) {
        super(errorCode.messageKey(), cause);
        this.clientName = clientName;
        this.failure = Objects.requireNonNull(failure, "失败分类不能为空");
        this.errorCode = errorCode;
    }

    /**
     * 构造服务器类异常。
     *
     * @param clientName 客户端名称
     * @param failure    失败分类，非空
     * @return 异常实例
     */
    public static ThirdPartyException ofServer(String clientName, Failure failure) {
        return ofServer(clientName, failure, null);
    }

    /**
     * 构造服务器类异常并保留原始异常。
     *
     * @param clientName 客户端名称
     * @param failure    失败分类，非空
     * @param cause      原始异常，可为 null
     * @return 异常实例
     */
    public static ThirdPartyException ofServer(String clientName, Failure failure, Throwable cause) {
        if (failure.getCategory() == FailureCategory.TIMEOUT) {
            return new ThirdPartyTimeoutException(clientName, failure,
                    ErrorCode.THIRDPARTY_CALL_FAILED, cause);
        }
        return new ThirdPartyServerException(clientName, failure, cause);
    }

    /**
     * 构造业务类异常。
     *
     * @param clientName 客户端名称
     * @param failure    失败分类，非空
     * @return 异常实例
     */
    public static ThirdPartyException ofBusiness(String clientName, Failure failure) {
        return ofBusiness(clientName, failure, null);
    }

    /**
     * 构造业务类异常并保留原始异常。
     *
     * @param clientName 客户端名称
     * @param failure    失败分类，非空
     * @param cause      原始异常，可为 null
     * @return 异常实例
     */
    public static ThirdPartyException ofBusiness(String clientName, Failure failure, Throwable cause) {
        if (failure.getCategory() == FailureCategory.TIMEOUT) {
            return new ThirdPartyTimeoutException(clientName, failure,
                    ErrorCode.THIRDPARTY_CALL_FAILED, cause);
        }
        return new ThirdPartyBusinessException(clientName, failure, cause);
    }

    /**
     * 构造指定错误码的异常，类别由调用方给出。
     *
     * @param clientName 客户端名称
     * @param failure    失败分类，非空
     * @param errorCode  本库侧错误码
     * @param cause      原始异常，可为 null
     * @return 异常实例；超时返回超时异常，其余按失败是否为服务器类决定具体类型
     */
    public static ThirdPartyException of(String clientName, Failure failure, ErrorCode errorCode, Throwable cause) {
        if (failure.getCategory() == FailureCategory.TIMEOUT) {
            return new ThirdPartyTimeoutException(clientName, failure, errorCode, cause);
        }
        return failure.isServerSide()
                ? new ThirdPartyServerException(clientName, failure, errorCode, cause)
                : new ThirdPartyBusinessException(clientName, failure, errorCode, cause);
    }

    /**
     * 填入摘要信息：请求方法、请求地址、响应状态码、尝试次数、耗时。
     *
     * @param method         请求方法
     * @param url            请求地址
     * @param status         响应状态码；无响应时为 0
     * @param attempts       尝试次数
     * @param durationMillis 耗时（毫秒）
     * @return 本实例
     */
    public ThirdPartyException withSummary(String method, String url, int status, int attempts, long durationMillis) {
        this.summaryMethod = method;
        this.summaryUrl = url;
        this.summaryStatus = status;
        this.summaryAttempts = attempts;
        this.summaryDurationMillis = durationMillis;
        return this;
    }

    /**
     * 挂上交换快照。
     *
     * @param snapshot 交换快照
     * @return 本实例
     */
    public ThirdPartyException withSnapshot(ExchangeSnapshot snapshot) {
        this.snapshot = snapshot;
        return this;
    }

    /**
     * 标记本次失败可按策略重试。
     *
     * @return 本实例
     */
    public ThirdPartyException asRetryable() {
        this.retryable = true;
        return this;
    }

    /**
     * 获取客户端名称。
     *
     * @return 客户端名称
     */
    public String getClientName() {
        return clientName;
    }

    /**
     * 获取失败分类与第三方原始信息。
     *
     * @return 失败对象
     */
    public Failure getFailure() {
        return failure;
    }

    /**
     * 获取本库侧错误码。
     *
     * @return 错误码
     */
    public ErrorCode getErrorCode() {
        return errorCode;
    }

    /**
     * 获取交换快照，含原始请求与响应报文、header、耗时与尝试记录。
     *
     * <p>快照不实现序列化，其文本输出只含摘要。需要原始报文时从这里取，
     * 不要把快照写进日志、APM 属性或错误页。</p>
     *
     * @return 交换快照；组装阶段失败时可能为 null
     */
    public ExchangeSnapshot getSnapshot() {
        return snapshot;
    }

    /**
     * 本次失败是否可按策略重试。
     *
     * @return true 表示可重试
     */
    public boolean isRetryable() {
        return retryable;
    }

    @Override
    public String getMessage() {
        return Messages.get(errorCode, clientName, summaryStatus,
                failure.getVendorCode(), failure.getVendorMessage())
                + summaryText();
    }

    @Override
    public String toString() {
        return getClass().getSimpleName() + "{client=" + clientName
                + ", category=" + failure.getCategory()
                + ", vendorCode=" + failure.getVendorCode()
                + summaryText() + '}';
    }

    private String summaryText() {
        if (summaryMethod == null && summaryUrl == null) {
            return "";
        }
        return " [method=" + summaryMethod + ", url=" + summaryUrl
                + ", status=" + summaryStatus + ", attempts=" + summaryAttempts
                + ", durationMs=" + summaryDurationMillis + "]";
    }
}
