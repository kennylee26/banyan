# banyan-spring-config-encryption

配置项加密。配置文件里的密文值在 Environment 装配阶段解密后交给应用，`@Value`、`@ConfigurationProperties` 与占位符引用拿到的都是明文。

## 一、模块能力

- **密文透明解密**：配置里写 `BE(aes-gcm:...)`，应用读到的是明文；未包裹的明文逐字符原样返回，密文与明文可共存。
- **覆盖本地与远程配置**：应用自身的配置文件、各 profile、`spring.config.import` 导入的配置源（含远程配置中心），以及在装配之后才注入的远程配置源，都会被解密。
- **不停机换密钥**：`previous-password-envs` 存旧密钥的环境变量名，密文格式不变；新密钥解不开时依次试旧密钥。
- **失败即失败**：出现密文而取不到密钥、密钥错误、密文被篡改、算法标识未知，一律启动失败，不降级为密文原值。配置里没有密文时不因缺密钥而失败。
- **严格模式提醒**（默认关闭）：开启后必须能取到当前密钥；命中敏感键规则的明文只打 WARN，用于生产等需要提醒的环境。
- **算法可替换，自带生成器**：内置 AES-256-GCM 与 ChaCha20-Poly1305 两种，算法标识写在密文里可共存，使用方可提供自己的实现；模块自带命令行入口生成密文与随机密钥，密钥优先从系统属性或环境变量读、取不到时交互提示，明文从标准输入读。

适合有合规要求、凭证不能明文落盘的项目；不需要加密配置、或已有一套配置中心加密方案的项目，引入前先确认别重复建设。各能力的源码位置见文末「七、能力 → 代码位置」。

## 二、引入

```xml
<dependency>
    <groupId>cn.kennylee.banyan</groupId>
    <artifactId>banyan-spring-config-encryption</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```

接入点是 `EnvironmentPostProcessor` 与 `ApplicationContextInitializer`（`META-INF/spring.factories` 注册），早于自动装配，因此本模块不注册 bean、不提供 `AutoConfiguration.imports`。

## 三、配置

| 配置项 | 默认 | 说明 |
|---|---|---|
| `banyan.spring.config-encryption.enabled` | `true` | 总开关；关闭时不包装任何配置源 |
| `banyan.spring.config-encryption.prefix` | `BE` | 密文前缀，只写标识本身、不带括号；括号由实现补全 |
| `banyan.spring.config-encryption.password-property` | `banyan.encrypt.password` | 当前密钥的系统属性名，优先级最高 |
| `banyan.spring.config-encryption.password-env` | `BANYAN_ENCRYPT_PASSWORD` | 当前密钥的环境变量名，优先级次之 |
| `banyan.spring.config-encryption.password-file` | （空） | 当前密钥的密钥文件路径，优先级最低 |
| `banyan.spring.config-encryption.previous-password-envs` | `[]` | 旧密钥的环境变量名列表 |
| `banyan.spring.config-encryption.strict` | `false` | 严格模式 |
| `banyan.spring.config-encryption.sensitive-keys` | 见下 | 严格模式的敏感键规则 |

默认敏感键规则：`password`、`secret`、`token`、`credential`、`private-key`、`access-key`、`secret-key`、`api-key`。按点分段的精确匹配（只看最后一段），所以 `app.password-policy.min-length` 不会误报。

完整默认值与注释见 [`banyan-spring-config-encryption.yml`](banyan-spring-config-encryption.yml)，全仓总表见 [`CONFIGURATION.md`](../../CONFIGURATION.md)。

**本模块自身的配置键必须明文书写。** 密钥绝不从 Environment 读——否则会形成「解密配置源依赖密钥、密钥依赖配置源」的循环。

## 四、用法

### 4.1 生成密文

密钥优先从系统属性或环境变量读，取不到时无参运行会交互提示输入密钥（密钥文件配置仅运行时生效，生成器不读取）；明文从标准输入读——命令行参数会进 shell 历史、进程列表与 CI 日志。

```bash
# 生成一个随机密钥
java -cp banyan-commons.jar:banyan-spring-config-encryption.jar \
  cn.kennylee.banyan.spring.configencryption.CipherTool genkey

# 用密钥加密一段明文：标准输入传入明文，标准输出得到密文片段
BANYAN_ENCRYPT_PASSWORD='<密钥>' java -cp banyan-commons.jar:banyan-spring-config-encryption.jar \
  cn.kennylee.banyan.spring.configencryption.CipherTool
```

在 IDE 里直接无参运行且未配置密钥时，会依次提示输入密钥与明文（此时首行会被当作密钥，不要把明文单独经管道传入）：

```
请输入密钥：
请输入要加密的明文：
aes-gcm:<负载>
```

输出是不带 `BE(...)` 前缀外壳的密文片段 `<算法标识>:<负载>`；写进配置时按配置前缀包裹成完整信封（默认即 `BE(aes-gcm:<负载>)`）。

### 4.2 写进配置

```yaml
spring:
  datasource:
    password: BE(aes-gcm:AcflOyCN/GKYUsQpBEyBtAyA3Y5SfVgvbGDOFKgXckN0tprZpt8ruRinrTJ0Vj8rM7varudKPls=)
  data:
    redis:
      password: BE(aes-gcm:...)
```

同一个明文每次加密得到的密文不同（随机 salt 与 IV），都能解回。密文自包含 salt、IV 与认证标签，解密不需要任何外部上下文。

### 4.3 提供密钥

按「系统属性 → 环境变量 → 密钥文件」取到即用，不合并：

```bash
# 系统属性（优先级最高）
java -Dbanyan.encrypt.password='<密钥>' -jar app.jar

# 环境变量
BANYAN_ENCRYPT_PASSWORD='<密钥>' java -jar app.jar

# 密钥文件（K8s Secret 挂载文件的常见形态）
banyan.spring.config-encryption.password-file=/run/secrets/app.key
```

### 4.4 换密钥

三步，全程不用停机：

1. 加入新密钥，把旧密钥移入 `previous-password-envs`；
2. 重新生成密文并更新配置；
3. 从 `previous-password-envs` 移除旧密钥。

```yaml
banyan:
  spring:
    config-encryption:
      previous-password-envs:
        - BANYAN_ENCRYPT_PASSWORD_OLD   # 只写名字，密钥值不经过配置文件
```

## 五、边界与注意事项

- **不解密操作系统环境变量里的值。** 密钥通常正来自环境变量，给它加密没有安全收益。
- **不解密配置中心自身的连接凭证**（配置中心的用户名与密码）。用 `spring.config.import` 拉取时，连接发生在解密能力装配之前。
- **不识别其它库的包裹形式**：`ENC(...)`（jasypt）与 `{cipher}`（Spring Cloud）原样返回。
- **解密后的明文会进入 Environment**，Actuator 的 `/actuator/env` 与 `/configprops` 读得到。Spring Boot 默认按 `management.endpoint.env.keys-to-sanitize` 脱敏（password / secret / key / token 等）；自定义键名需要自行加进去。
- **密钥派生有成本**：每个密文用 PBKDF2-HMAC-SHA256 派生（10 万次迭代）。启动时会把所有密文解密一遍——这样密钥错误、密文被篡改、算法标识未知都会在启动时暴露，而不是等到某个键被读到。解密结果按密文本身缓存，后续读取不再派生。密文很多时启动会变慢。
- **算法标识绑定派生参数**：调整派生成本时新增算法标识，不改已有标识的参数，旧密文照常可解。
- **适配权重**：包装器保持宽松绑定与配置文件行号；不包装 `configurationProperties`、占位源、`systemEnvironment` 与 `systemProperties`。

## 六、算法扩展

内置两种实现，算法标识写在密文里所以可以共存：

| 算法标识 | 实现 |
|---|---|
| `aes-gcm` | AES-256-GCM，默认 |
| `chacha20-poly1305` | ChaCha20-Poly1305 |

两种实现都在 `banyan-commons` 的 `cn.kennylee.banyan.commons.crypto` 包里，纯 JDK、零第三方。使用方提供自己的 `ConfigCipher` 实现时，用新的算法标识即可，不影响已有密文。

## 七、能力 → 代码位置

| 能力 | 源码位置 | 关键类型 |
|---|---|---|
| 配置源包装与扫描 | [`configencryption/`](src/main/java/cn/kennylee/banyan/spring/configencryption/) | `DecryptingPropertySource`、`ConfigSourceScanner` |
| 接入点（EPP 与 Initializer） | [`configencryption/`](src/main/java/cn/kennylee/banyan/spring/configencryption/)、[`spring.factories`](src/main/resources/META-INF/spring.factories) | `ConfigEncryptionEnvironmentPostProcessor`、`ConfigEncryptionBootstrapInitializer` |
| 密文信封与密钥轮换 | [`configencryption/`](src/main/java/cn/kennylee/banyan/spring/configencryption/) | `ConfigDecryptor` |
| 密钥来源 | [`configencryption/`](src/main/java/cn/kennylee/banyan/spring/configencryption/) | `KeySource` |
| 严格模式 | [`configencryption/`](src/main/java/cn/kennylee/banyan/spring/configencryption/) | `StrictMode` |
| 配置读取 | [`configencryption/`](src/main/java/cn/kennylee/banyan/spring/configencryption/) | `ConfigEncryptionProperties`、`ConfigEncryptionPropertiesReader` |
| 密文生成器 | [`configencryption/`](src/main/java/cn/kennylee/banyan/spring/configencryption/) | `CipherTool` |
| 算法 Provider | `banyan-commons` 的 `cn.kennylee.banyan.commons.crypto` | `ConfigCipher`、`AesGcmConfigCipher`、`ChaCha20Poly1305ConfigCipher` |
| 配置参考 | [`banyan-spring-config-encryption.yml`](banyan-spring-config-encryption.yml) | 全部键与默认值 |
