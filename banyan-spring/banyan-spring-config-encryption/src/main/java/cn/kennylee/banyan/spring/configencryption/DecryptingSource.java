package cn.kennylee.banyan.spring.configencryption;

import org.springframework.core.env.PropertySource;

/**
 * 解密包装器的公共契约：两个变体（Map 支撑与非 Map 支撑）都要提供。
 *
 * <p>扫描器与严格模式按本接口识别已包装的源，不依赖具体变体。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
interface DecryptingSource {

    /**
     * 被委托的原配置源。
     *
     * @return 原配置源
     */
    PropertySource<?> delegate();

    /**
     * 启动时把源里所有密文解一遍，结果填进缓存。
     *
     * @throws IllegalArgumentException 任意密文解密失败
     */
    void preDecrypt();
}
