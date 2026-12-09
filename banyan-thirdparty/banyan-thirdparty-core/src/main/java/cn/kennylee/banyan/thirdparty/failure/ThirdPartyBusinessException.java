package cn.kennylee.banyan.thirdparty.failure;

import cn.kennylee.banyan.commons.error.ErrorCode;

/**
 * 业务类失败：HTTP 正常，但第三方业务码表示失败，或第三方按自己的语义细分。
 *
 * @author kennylee
 * @since 0.1.0
 */
public class ThirdPartyBusinessException extends ThirdPartyException {

    /**
     * 构造业务类异常。
     *
     * @param clientName 客户端名称
     * @param failure    失败分类，非空
     * @param cause      原始异常，可为 null
     */
    public ThirdPartyBusinessException(String clientName, Failure failure, Throwable cause) {
        this(clientName, failure, ErrorCode.THIRDPARTY_CALL_FAILED, cause);
    }

    /**
     * 构造指定错误码的业务类异常。
     *
     * @param clientName 客户端名称
     * @param failure    失败分类，非空
     * @param errorCode  本库侧错误码
     * @param cause      原始异常，可为 null
     */
    public ThirdPartyBusinessException(String clientName, Failure failure, ErrorCode errorCode, Throwable cause) {
        super(clientName, failure, errorCode, cause);
    }
}
