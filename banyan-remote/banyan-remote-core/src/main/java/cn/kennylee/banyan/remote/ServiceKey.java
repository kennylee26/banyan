package cn.kennylee.banyan.remote;

import java.util.Arrays;

/**
 * 服务标识的截取规则：取包名的前若干段，把点换成短横线。
 *
 * @author kennylee
 * @since 0.1.0
 */
public final class ServiceKey {

    private ServiceKey() {
    }

    /**
     * 按深度截取服务标识。
     *
     * <p>深度大于包名的段数时取完整包名。</p>
     *
     * @param packageName 包名
     * @param depth 保留的段数，必须为正数
     * @return 服务标识
     * @throws IllegalArgumentException 深度不为正数时抛出
     */
    public static String of(String packageName, int depth) {
        if (depth <= 0) {
            throw new IllegalArgumentException("service-name-depth must be positive: " + depth);
        }
        String[] segments = packageName.split("\\.");
        int keep = Math.min(depth, segments.length);
        return String.join("-", Arrays.copyOf(segments, keep));
    }
}
