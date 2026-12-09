package cn.kennylee.banyan.thirdparty.exchange;

import cn.kennylee.banyan.thirdparty.failure.Failure;
import cn.kennylee.banyan.thirdparty.failure.FailureCategory;

/**
 * 单次尝试的摘要记录。
 *
 * <p>每次尝试都记一条，含状态码、耗时、失败类别、第三方原始码与消息、失败原因。
 * 完整报文不保存在此，避免快照体积随重试次数膨胀；每次尝试的完整报文进 DEBUG 日志。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class AttemptRecord {

    /** 尝试序号，从 1 开始。 */
    private final int attemptNumber;

    /** 响应状态码；无响应时为 0。 */
    private final int status;

    /** 本次尝试耗时（毫秒）。 */
    private final long durationMillis;

    /** 失败分类；成功时为 null。 */
    private final Failure failure;

    /** 失败原因摘要；成功时为 null。 */
    private final String reason;

    private AttemptRecord(int attemptNumber, int status, long durationMillis, Failure failure, String reason) {
        this.attemptNumber = attemptNumber;
        this.status = status;
        this.durationMillis = durationMillis;
        this.failure = failure;
        this.reason = reason;
    }

    /**
     * 构造尝试记录。
     *
     * @param attemptNumber  尝试序号，从 1 开始
     * @param status         响应状态码；无响应时为 0
     * @param durationMillis 本次尝试耗时（毫秒）
     * @param failure        失败分类；成功时为 null
     * @param reason         失败原因摘要；成功时为 null
     * @return 尝试记录
     */
    public static AttemptRecord of(int attemptNumber, int status, long durationMillis,
                                   Failure failure, String reason) {
        return new AttemptRecord(attemptNumber, status, durationMillis, failure, reason);
    }

    /**
     * 获取尝试序号。
     *
     * @return 尝试序号，从 1 开始
     */
    public int getAttemptNumber() {
        return attemptNumber;
    }

    /**
     * 获取响应状态码。
     *
     * @return 响应状态码；无响应时为 0
     */
    public int getStatus() {
        return status;
    }

    /**
     * 获取本次尝试耗时。
     *
     * @return 耗时（毫秒）
     */
    public long getDurationMillis() {
        return durationMillis;
    }

    /**
     * 获取失败类别。
     *
     * @return 失败类别；成功时为 null
     */
    public FailureCategory getCategory() {
        return failure == null ? null : failure.getCategory();
    }

    /**
     * 获取失败对象。
     *
     * @return 失败对象；成功时为 null
     */
    public Failure getFailure() {
        return failure;
    }

    /**
     * 获取第三方原始业务码。
     *
     * @return 原始业务码；成功或第三方未给出时为 null
     */
    public String getVendorCode() {
        return failure == null ? null : failure.getVendorCode();
    }

    /**
     * 获取第三方原始消息。
     *
     * @return 原始消息；成功或第三方未给出时为 null
     */
    public String getVendorMessage() {
        return failure == null ? null : failure.getVendorMessage();
    }

    /**
     * 获取失败原因摘要。
     *
     * @return 失败原因摘要；成功时为 null
     */
    public String getReason() {
        return reason;
    }

    /**
     * 本次尝试是否成功。
     *
     * @return true 表示本次尝试成功
     */
    public boolean isSuccess() {
        return failure == null;
    }

    @Override
    public String toString() {
        return "AttemptRecord{number=" + attemptNumber + ", status=" + status
                + ", durationMs=" + durationMillis
                + ", category=" + (failure == null ? null : failure.getCategory())
                + ", reason=" + reason + '}';
    }
}
