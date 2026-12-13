/**
 * 配置项加密：配置文件里的密文值在 Environment 装配阶段解密后交给应用。
 *
 * <p>接入点是 {@code EnvironmentPostProcessor} 与 {@code ApplicationContextInitializer}，
 * 早于自动装配，因此本包不提供 {@code AutoConfiguration.imports} 注册的 bean。
 * 密钥只从系统属性、环境变量与密钥文件读取，绝不从 Environment 读。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
package cn.kennylee.banyan.spring.configencryption;
