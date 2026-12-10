package cn.kennylee.banyan.thirdparty.failure;

import cn.kennylee.banyan.commons.error.ErrorCode;

/**
 * 服务器类失败：第三方没有给出有效业务应答（连接失败、读取超时、HTTP 状态码异常、响应无法解析）。
 *
 * <p>读取超时由子类 {@link ThirdPartyTimeoutException} 表达，调用方可以只捕获该子类。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public class ThirdPartyServerException extends ThirdPartyException {

    /**
     * 构造服务器类异常。
     *
     * @param clientName 客户端名称
     * @param failure    失败分类，非空
     * @param cause      原始异常，可为 null
     */
    public ThirdPartyServerException(String clientName, Failure failure, Throwable cause) {
        this(clientName, failure, defaultErrorCode(failure), cause);
    }

    /**
     * 构造指定错误码的服务器类异常。
     *
     * @param clientName 客户端名称
     * @param failure    失败分类，非空
     * @param errorCode  本库侧错误码
     * @param cause      原始异常，可为 null
     */
    public ThirdPartyServerException(String clientName, Failure failure, ErrorCode errorCode, Throwable cause) {
        super(clientName, failure, errorCode, cause);
    }

    private static ErrorCode defaultErrorCode(Failure failure) {
        return failure.getCategory() == FailureCategory.UNPARSEABLE
                ? ErrorCode.THIRDPARTY_RESPONSE_UNPARSEABLE
                : ErrorCode.THIRDPARTY_CALL_FAILED;
    }
}
