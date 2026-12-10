package cn.kennylee.banyan.openapi.sign.web;

import java.io.IOException;

/**
 * 请求体超过可缓存上限。
 *
 * @author kennylee
 * @since 0.1.0
 */
final class BodyTooLargeException extends IOException {

    /**
     * 构造异常。
     *
     * @param message 说明
     */
    BodyTooLargeException(String message) {
        super(message);
    }
}
