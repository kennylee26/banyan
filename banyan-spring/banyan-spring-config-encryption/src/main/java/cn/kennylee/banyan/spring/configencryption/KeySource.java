package cn.kennylee.banyan.spring.configencryption;

import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.commons.error.Messages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * 密钥来源解析：系统属性 → 环境变量 → 密钥文件，取到即用、不合并。
 *
 * <p>密钥绝不从 Environment 读（配置文件、配置中心、导入的配置源都不行），
 * 否则会形成「解密配置源依赖密钥、密钥依赖配置源」的循环。</p>
 *
 * <p>三种来源的取值由调用方传入，便于测试；生产路径见 {@link #current(ConfigEncryptionProperties)}。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
final class KeySource {

    private static final Logger LOG = LoggerFactory.getLogger(KeySource.class);

    private KeySource() {
    }

    /**
     * 从真实的系统属性与环境变量读取当前密钥。
     *
     * @param properties 模块配置
     * @return 当前密钥；取不到时为 null
     */
    static String current(ConfigEncryptionProperties properties) {
        return current(properties, toStringMap(System.getProperties()), System.getenv(),
                pathOf(properties.getPasswordFile()));
    }

    /**
     * 按优先级解析当前密钥。
     *
     * @param properties  模块配置
     * @param systemProps 系统属性表
     * @param environment 环境变量表
     * @param keyFile     密钥文件路径，可为 null
     * @return 当前密钥；取不到时为 null
     */
    static String current(ConfigEncryptionProperties properties, Map<String, String> systemProps,
                          Map<String, String> environment, Path keyFile) {
        String fromProperty = systemProps.get(properties.getPasswordProperty());
        if (isUsable(fromProperty)) {
            return fromProperty;
        }
        String fromEnv = environment.get(properties.getPasswordEnv());
        if (isUsable(fromEnv)) {
            return fromEnv;
        }
        return readKeyFile(keyFile);
    }

    /**
     * 读取旧密钥列表：只按环境变量名取值，密钥值从不经过配置文件。
     *
     * @param properties 模块配置
     * @return 旧密钥；未配置或取不到时为空列表
     */
    static List<String> previous(ConfigEncryptionProperties properties) {
        return previous(properties, System.getenv());
    }

    /**
     * 按环境变量名读取旧密钥列表。
     *
     * @param properties  模块配置
     * @param environment 环境变量表
     * @return 旧密钥；未配置或取不到时为空列表
     */
    static List<String> previous(ConfigEncryptionProperties properties, Map<String, String> environment) {
        List<String> result = new ArrayList<>();
        for (String name : properties.getPreviousPasswordEnvs()) {
            if (name == null || name.isBlank()) {
                continue;
            }
            String value = environment.get(name);
            if (isUsable(value)) {
                result.add(value);
            } else {
                LOG.warn(Messages.get(ErrorCode.CONFIG_ENCRYPTION_PREVIOUS_KEY_MISSING, name));
            }
        }
        return result;
    }

    /** 空白值等同未设置。 */
    private static boolean isUsable(String value) {
        return value != null && !value.isBlank();
    }

    /** 读密钥文件，去掉首尾空白；读不到时等同未设置。 */
    private static String readKeyFile(Path keyFile) {
        if (keyFile == null) {
            return null;
        }
        try {
            String content = Files.readString(keyFile);
            return isUsable(content) ? content.trim() : null;
        } catch (IOException e) {
            LOG.warn(Messages.get(ErrorCode.CONFIG_ENCRYPTION_KEY_FILE_UNREADABLE, keyFile));
            return null;
        }
    }

    /** 把路径字符串转成 Path；空白按未配置处理。 */
    private static Path pathOf(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        return Path.of(path);
    }

    /** 把系统属性表转成字符串表。 */
    private static Map<String, String> toStringMap(Properties properties) {
        Map<String, String> result = new HashMap<>();
        for (String name : properties.stringPropertyNames()) {
            result.put(name, properties.getProperty(name));
        }
        return result;
    }
}
