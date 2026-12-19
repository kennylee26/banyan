package cn.kennylee.banyan.spring.gateway.error;

/**
 * 网关错误响应体：只含错误码与固定文案，不回显原始异常信息。
 *
 * @param code    错误码
 * @param message 面向调用方的固定文案
 * @author kennylee
 * @since 0.1.0
 */
public record GatewayErrorResponse(String code, String message) {

    /**
     * 转为 JSON 文本。
     *
     * @return JSON 文本
     */
    public String toJson() {
        return "{\"code\":\"" + escape(code) + "\",\"message\":\"" + escape(message) + "\"}";
    }

    private static String escape(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
