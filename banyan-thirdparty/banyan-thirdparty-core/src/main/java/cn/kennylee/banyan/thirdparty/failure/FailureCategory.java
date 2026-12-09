package cn.kennylee.banyan.thirdparty.failure;

/**
 * 调用失败的类别。
 *
 * <p>前四类为服务器类：第三方没有给出有效业务应答。后四类为业务类：HTTP 正常，
 * 但第三方业务码表示失败，或第三方按自己的语义细分。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
public enum FailureCategory {

    /** 连接失败：连不上、DNS 解析失败、连接被拒。服务器类。 */
    TRANSPORT(true),

    /** 读取超时：在读取超时内没有收到完整响应。服务器类。 */
    TIMEOUT(true),

    /** HTTP 状态码异常：响应状态码非 2xx。服务器类。 */
    HTTP_STATUS(true),

    /** 响应无法解析：响应体不是约定的 JSON、缺少必需字段、解包失败。服务器类。 */
    UNPARSEABLE(true),

    /** 请求组装或签名阶段失败：请求尚未发出，本地故障（密钥配错、加密异常等）。服务器类。 */
    ASSEMBLY(true),

    /** 业务失败：HTTP 正常，第三方业务码表示失败。业务类。 */
    BUSINESS(false),

    /** 限流：第三方明确表示请求过于频繁。业务类。 */
    RATE_LIMITED(false),

    /** 鉴权失效：令牌过期或鉴权失败，可触发令牌刷新后重试。业务类。 */
    AUTH(false),

    /** 自定义：由第三方自行细分，用自定义标签表达语义。业务类。 */
    CUSTOM(false);

    /** 是否服务器类。 */
    private final boolean serverSide;

    FailureCategory(boolean serverSide) {
        this.serverSide = serverSide;
    }

    /**
     * 是否服务器类失败。
     *
     * @return true 表示第三方没有给出有效业务应答
     */
    public boolean isServerSide() {
        return serverSide;
    }
}
