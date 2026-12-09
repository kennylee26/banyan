package cn.kennylee.banyan.thirdparty.transport;

/**
 * 传输失败的归类。
 *
 * @author kennylee
 * @since 0.1.0
 */
public enum TransportFailure {

    /** 读取超时：在读取超时内没有收到完整响应。 */
    TIMEOUT,

    /** 连接失败：连不上、DNS 解析失败、连接被拒。 */
    CONNECT,

    /** 其它：无法归类到以上两类。 */
    OTHER
}
