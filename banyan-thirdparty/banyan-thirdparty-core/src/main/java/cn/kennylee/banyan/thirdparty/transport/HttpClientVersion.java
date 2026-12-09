package cn.kennylee.banyan.thirdparty.transport;

/**
 * 默认传输使用的 HTTP 版本。
 *
 * @author kennylee
 * @since 0.1.0
 */
public enum HttpClientVersion {

    /** HTTP/2：自动尝试升级，不支持时回落 HTTP/1.1。 */
    HTTP_2,

    /** HTTP/1.1：个别第三方对 h2 升级有问题时指定。 */
    HTTP_1_1
}
