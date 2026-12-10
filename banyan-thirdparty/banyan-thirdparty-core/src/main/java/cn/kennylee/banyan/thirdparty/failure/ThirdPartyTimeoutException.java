package cn.kennylee.banyan.thirdparty.failure;

import cn.kennylee.banyan.commons.error.ErrorCode;

/**
 * 读取超时失败：本地客户端在读取超时内没有收到完整响应。
 *
 * <p>是 {@link ThirdPartyServerException} 的子类：调用方可以只捕获本类型来处理超时，
 * 也可以按服务器异常统一处理全部失败。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public class ThirdPartyTimeoutException extends ThirdPartyServerException {

    /**
     * 构造超时异常。
     *
     * @param clientName 客户端名称
     * @param failure    失败分类，非空
     * @param errorCode  本库侧错误码
     * @param cause      原始异常，可为 null
     */
    public ThirdPartyTimeoutException(String clientName, Failure failure, ErrorCode errorCode, Throwable cause) {
        super(clientName, failure, errorCode, cause);
    }
}
