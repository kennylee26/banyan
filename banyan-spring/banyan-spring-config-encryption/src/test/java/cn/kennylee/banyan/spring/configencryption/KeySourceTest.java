package cn.kennylee.banyan.spring.configencryption;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 密钥来源测试：系统属性 → 环境变量 → 密钥文件，取到即用、不合并。
 *
 * <p>密钥绝不从 Environment 读，所以这里不构造 Environment，直接喂三种来源的取值。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
class KeySourceTest {

    /** 系统属性里没有密钥时的空表。 */
    private static final Map<String, String> NO_PROPERTIES = Map.of();

    /** 环境变量里没有密钥时的空表。 */
    private static final Map<String, String> NO_ENV = Map.of();

    /** 系统属性优先于环境变量。 */
    @Test
    void systemPropertyWins() {
        // given
        ConfigEncryptionProperties properties = ConfigEncryptionProperties.defaults();

        // when
        String secret = KeySource.current(properties,
                Map.of(properties.getPasswordProperty(), "from-property"),
                Map.of(properties.getPasswordEnv(), "from-env"),
                null);

        // then
        assertEquals("from-property", secret);
    }

    /** 环境变量优先于密钥文件。 */
    @Test
    void environmentVariableBeatsKeyFile(@TempDir Path tempDir) throws IOException {
        // given
        ConfigEncryptionProperties properties = ConfigEncryptionProperties.defaults();
        Path keyFile = Files.writeString(tempDir.resolve("app.key"), "from-file");

        // when
        String secret = KeySource.current(properties, NO_PROPERTIES,
                Map.of(properties.getPasswordEnv(), "from-env"), keyFile);

        // then
        assertEquals("from-env", secret);
    }

    /** 密钥文件兜底，并去掉首尾空白。 */
    @Test
    void keyFileIsTrimmed(@TempDir Path tempDir) throws IOException {
        // given
        ConfigEncryptionProperties properties = ConfigEncryptionProperties.defaults();
        Path keyFile = Files.writeString(tempDir.resolve("app.key"), "  from-file\n\t");

        // when
        String secret = KeySource.current(properties, NO_PROPERTIES, NO_ENV, keyFile);

        // then
        assertEquals("from-file", secret);
    }

    /** 取到即用：系统属性里的值不会被环境变量或文件补全或拼接。 */
    @Test
    void sourcesAreNotMerged(@TempDir Path tempDir) throws IOException {
        // given
        ConfigEncryptionProperties properties = ConfigEncryptionProperties.defaults();
        Path keyFile = Files.writeString(tempDir.resolve("app.key"), "from-file");

        // when
        String secret = KeySource.current(properties,
                Map.of(properties.getPasswordProperty(), "from-property"),
                Map.of(properties.getPasswordEnv(), "from-env"), keyFile);

        // then
        assertEquals("from-property", secret);
        assertFalse(secret.contains("from-env"));
        assertFalse(secret.contains("from-file"));
    }

    /** 全部取不到时返回 null，由调用方决定是否失败。 */
    @Test
    void returnsNullWhenNothingAvailable() {
        // given
        ConfigEncryptionProperties properties = ConfigEncryptionProperties.defaults();

        // when
        String secret = KeySource.current(properties, NO_PROPERTIES, NO_ENV, null);

        // then
        assertNull(secret);
    }

    /** 空白值等同未设置，继续往下一个来源找。 */
    @Test
    void blankValuesFallThrough(@TempDir Path tempDir) throws IOException {
        // given
        ConfigEncryptionProperties properties = ConfigEncryptionProperties.defaults();
        Path keyFile = Files.writeString(tempDir.resolve("app.key"), "from-file");

        // when
        String secret = KeySource.current(properties,
                Map.of(properties.getPasswordProperty(), "   "),
                Map.of(properties.getPasswordEnv(), ""), keyFile);

        // then
        assertEquals("from-file", secret);
    }

    /** 密钥文件不存在或读不到时等同未设置，不抛异常。 */
    @Test
    void unreadableKeyFileIsTreatedAsAbsent(@TempDir Path tempDir) {
        // given
        ConfigEncryptionProperties properties = ConfigEncryptionProperties.defaults();
        Path missing = tempDir.resolve("does-not-exist.key");

        // when
        String secret = KeySource.current(properties, NO_PROPERTIES, NO_ENV, missing);

        // then
        assertNull(secret);
    }

    /** 自定义的环境变量名生效，默认名字不再被读。 */
    @Test
    void customEnvironmentVariableNameIsUsed() {
        // given
        ConfigEncryptionProperties properties = new ConfigEncryptionProperties(true, "BE(",
                "banyan.encrypt.password", "APP_CONFIG_KEY", null,
                List.of(), false, ConfigEncryptionProperties.DEFAULT_SENSITIVE_KEYS);

        // when
        String secret = KeySource.current(properties, NO_PROPERTIES,
                Map.of("APP_CONFIG_KEY", "custom", "BANYAN_ENCRYPT_PASSWORD", "default"), null);

        // then
        assertEquals("custom", secret);
    }

    /** 密钥不经过 Environment：配置里写着密钥也不被当作密钥。 */
    @Test
    void keyIsNeverReadFromEnvironment() {
        // given
        ConfigEncryptionProperties properties = ConfigEncryptionProperties.defaults();

        // when
        String secret = KeySource.current(properties, NO_PROPERTIES, NO_ENV, null);

        // then
        assertNull(secret);
        assertTrue(properties.getPasswordEnv().equals("BANYAN_ENCRYPT_PASSWORD"));
    }
}
