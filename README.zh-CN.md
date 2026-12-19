# banyan

[English](README.md) | [简体中文](README.zh-CN.md)

基于 Spring Boot 的基础设施工具箱。

> 榕树的气根垂到地上就能长成新的树干，一棵树最终长成一片林子。

## 模块

| 模块 | 说明 |
|---|---|
| `banyan-bom` | 依赖版本管理 |
| `banyan-commons` | 纯 JDK 静态工具与可插拔能力接口，零 Spring、零第三方（内含 HMAC-SHA256 签名与防重放、header 传播上下文与日志脱敏） |
| `banyan-commons-spring` | 依赖 Spring 的公共层：可替换接口、Servlet header 读取与装配骨架 |
| `banyan-test` | 公共测试装备：内嵌 MongoDB / H2 配置、契约测试基类（test-support jar） |
| `banyan-cache` | 统一缓存接口，Provider 可插拔，内置可扩展的穿透防护占位 |
| `banyan-trace` | Trace ID 生成、传播与日志集成，兼容 servlet、reactive、dubbo、feign |
| `banyan-log` | 应用生命周期日志、可选 logback 输出片段与纯 JDK 日志值工具 |
| `banyan-sign` | OpenAPI 签名模块族父模块 |
| `banyan-sign-openapi` | 服务端验签与解密：注解驱动、可重复读 body、统一 401 |
| `banyan-sign-client` | 第三方可拷贝的协议内核：AES-GCM 加密与 HMAC-SHA256 签名，零 banyan 依赖 |
| `banyan-sign-client-httpclient5` | Apache HttpClient 5 适配器：自动加密、签名与附加 header |
| `banyan-sign-client-resttemplate` | Spring RestTemplate 适配器：自动加密、签名与附加 header |
| `banyan-sign-client-jdkhttp` | JDK HttpClient 适配器：对已有 `HttpRequest` 生成已签名请求 |
| `banyan-data` | 数据访问层（Das）父模块 |
| `banyan-data-core` | 公共契约：分页、排序、查询条件、查询策略、校验 |
| `banyan-data-mysql-mybatis` | 基于 MyBatis-Plus 的 MySQL 数据访问层 |
| `banyan-data-mongodb-springdata` | 基于 Spring Data MongoDB 的数据访问层 |
| `banyan-mq` | 消息中间件父模块 |
| `banyan-mq-core` | 消息公共契约：消息模型、发送与消费契约、逻辑实例路由、后端 SPI 与能力声明 |
| `banyan-mq-commons-spring` | Spring 共享基础设施：统一配置、默认 JSON 编解码、逻辑实例路由 |
| `banyan-mq-producer` | 生产者门面：同步发送、事务提交后发送、延迟消息、实例路由 |
| `banyan-mq-consumer` | 方法级 `@MqConsumer`、一类多消费者、环境后缀隔离、重试语义 |
| `banyan-mq-kafka-spring` | 基于 spring-kafka 的 Kafka 后端 |
| `banyan-mq-rocketmq-apache` | 基于 rocketmq-spring-boot-starter 的 RocketMQ 后端 |
| `banyan-spring` | Spring Boot 应用能力扩展父模块（强依赖 Spring 生态，提供 enabled 开关） |
| `banyan-spring-feign` | Feign 能力：header 转发、请求/响应日志与自动装配 |
| `banyan-spring-mvc` | Spring MVC 能力：按优先级分级的异常 advice、可替换错误响应与可选 Jackson 增强 |
| `banyan-spring-config-encryption` | 配置项加密：配置文件里的密文值在 Environment 装配阶段解密 |
| `banyan-spring-gateway` | Spring Cloud Gateway 能力：可按 traceId 检索的请求/响应日志、可选跨域与统一异常响应 |
| `banyan-excel` | 表格读写模块族父模块 |
| `banyan-excel-exporter` | 零依赖导出契约：批次数据源、行写入器 SPI、导出流程与结果、按列号无表头写出与 `skipRows` |
| `banyan-excel-exporter-fastexcel` | 基于 FastExcel 的实现：xlsx 模板填充、自动分 sheet、CSV 输出与按列号无表头写出 |
| `banyan-excel-parser` | 零依赖解析契约：推送式分批读取、行读取器 SPI、结果、列号工具与真早停 |
| `banyan-excel-parser-fastexcel` | 基于 FastExcel 的实现：xlsx 流式读取、表头别名、sheet 选择、CSV 与保原始精度的按列号读取 |
| `banyan-remote` | 声明式远程调用模块族父模块 |
| `banyan-remote-core` | 纯 JDK 契约：`@RemoteClient` 注解、三态开关、服务名解析与创建扩展点 |
| `banyan-remote-feign` | Feign 实现：客户端自动注册、服务端 controller 自动生成 |
| `banyan-thirdparty` | 第三方 HTTP 防腐层模块族父模块 |
| `banyan-thirdparty-core` | 纯 JDK 核心：每个第三方一个 definition、交换快照、失败两类、重试、降级、日志三层、传输 SPI |
| `banyan-thirdparty-spring` | Spring 装配：默认 JSON 编解码、按第三方应用 JSON 约定、配置属性、缺类降级 |

## 配置参考

每个含 java config 的模块目录下都有一份 `<artifactId>.yml` 显式配置参考；根目录 [`CONFIGURATION.md`](CONFIGURATION.md) 是全部 `banyan.*` 配置项的总表。新增或修改 java config 时，必须在同一次改动里同步更新对应 yml 与总表。这些文件只是文档，不参与构建、不打入 jar。

## 模块 README 约定

每个模块 README 开头先讲「这个模块带来什么」（能力清单与适用场景），再用「一、二、三……」编号章节组织引入、配置与用法，最后一节是「能力 → 代码位置」表，把每项能力链接到对应的源码包、关键类型与配置文件。新增模块或增删能力时，能力清单与代码位置表必须同步维护。

## 日志

`banyan-log` 提供应用生命周期日志，以及一组可选的 logback 输出片段。

模板**不会自动生效**，必须在自己的 `logback-spring.xml` 里显式 include：

```xml
<configuration>
    <include resource="banyan/logback/banyan-logback-spring.xml"/>

    <!-- 方案 A：自己定义 root -->
    <root level="INFO">
        <appender-ref ref="CONSOLE"/>
        <appender-ref ref="FILE-DAILY"/>
        <appender-ref ref="ERROR-FILE"/>
    </root>

    <!-- 方案 B：改用可选 root 片段（引入即把 root 交给本库） -->
    <!-- <include resource="banyan/logback/banyan-logback-root.xml"/> -->
</configuration>
```

- `banyan.log.enabled=false` 只管 Java 侧生命周期 bean；XML 模板的禁用方式是不 include。
- `<springProperty>` 要求宿主文件名必须是 `logback-spring.xml`。
- 可用 `banyan.log.logback.path`、`max-size`、`max-history`、`total-size-cap`、`trace-id-key` 调整片段。
- 未引入 `banyan-trace` 时 trace 字段显示 `N/A`；本模块不生成、不传播 TraceId。
- 可用 `logging.pattern.console` / `logging.pattern.file` 整体替换控制台/文件 pattern；本库自定义变量统一 `BANYAN_` 前缀。

## 模块用法文档

以下模块根目录有 `README.md`，写用法、示例与坑（Java package 职责仍由 `package-info.java` 承担）：

| 文档 | 内容 |
|---|---|
| [`banyan-commons/README.md`](banyan-commons/README.md) | commons 模块导航；[crypto 签名与防重放](banyan-commons/guides/crypto.md)、[常用工具](banyan-commons/guides/util.md)、[错误码](banyan-commons/guides/error.md)、[ID](banyan-commons/guides/id.md) |
| [`banyan-cache/README.md`](banyan-cache/README.md) | `put` 与 `putRaw`、泛型容器读取、Provider 替换、`banyan.cache.*` 配置 |
| [`banyan-log/README.md`](banyan-log/README.md) | 生命周期事件、`banyan.log.*`、logback 宿主 include 与 pattern 覆盖 |
| [`banyan-trace/README.md`](banyan-trace/README.md) | MDC 任务装饰器与线程池工厂 |
| [`banyan-sign/README.md`](banyan-sign/README.md) | 签名模块族概览与依赖方向 |
| [`banyan-sign/banyan-sign-openapi/README.md`](banyan-sign/banyan-sign-openapi/README.md) | `@OpenApiSigned`、配置项、401 错误体、可替换密钥与加密实现 |
| [`banyan-sign/banyan-sign-client/README.md`](banyan-sign/banyan-sign-client/README.md) | 第三方客户端：协议内核、HttpClient5 与 RestTemplate 用法、[对接指南](banyan-sign/banyan-sign-client/THIRD-PARTY-GUIDE.md) |
| [`banyan-data/README.md`](banyan-data/README.md) | 数据访问层公共契约、MySQL 与 MongoDB 快速接入、模块依赖方向 |
| [`banyan-data-mysql-mybatis/README.md`](banyan-data/banyan-data-mysql-mybatis/README.md) | `BanyanQueryWrapper`、LIKE 转义边界 |
| [`banyan-mq/README.md`](banyan-mq/README.md) | `@MqConsumer`、生产者/消费者拆分、实例路由、能力差异 |
| [`banyan-excel/README.md`](banyan-excel/README.md) | 表格读写模块族概览与依赖方向 |
| [`banyan-excel/banyan-excel-exporter/README.md`](banyan-excel/banyan-excel-exporter/README.md) | 零依赖导出契约：批次数据源、游标、上限、结果、按列号无表头写出与 `skipRows` |
| [`banyan-excel/banyan-excel-exporter-fastexcel/README.md`](banyan-excel/banyan-excel-exporter-fastexcel/README.md) | FastExcel 实现：xlsx 模板、自动分 sheet、CSV、按列号无表头写出 |
| [`banyan-excel/banyan-excel-parser/README.md`](banyan-excel/banyan-excel-parser/README.md) | 零依赖解析契约：推送式分批、行号、上限与结果、`ExcelCells` 与真早停 |
| [`banyan-excel/banyan-excel-parser-fastexcel/README.md`](banyan-excel/banyan-excel-parser-fastexcel/README.md) | FastExcel 实现：xlsx 流式读取、表头别名、sheet 选择、CSV、按列号无表头读取 |
| [`banyan-remote/README.md`](banyan-remote/README.md) | 声明式远程调用模块族概览与子模块索引 |
| [`banyan-remote/banyan-remote-core/README.md`](banyan-remote/banyan-remote-core/README.md) | `@RemoteClient` 契约、服务名两种模式、按服务配置与创建扩展点 |
| [`banyan-remote/banyan-remote-feign/README.md`](banyan-remote/banyan-remote-feign/README.md) | 客户端自动注册、服务端 controller 生成、配置与行为边界 |
| [`banyan-thirdparty/banyan-thirdparty-core/README.md`](banyan-thirdparty/banyan-thirdparty-core/README.md) | 流程十步、签名入参契约、失败两类、降级三层、重试预算、日志三层与脱敏、自定义传输与重试策略 |
| [`banyan-thirdparty/banyan-thirdparty-spring/README.md`](banyan-thirdparty/banyan-thirdparty-spring/README.md) | 自动装配、配置项、按第三方应用 JSON 约定、自定义 bean 优先、缺类降级 |

## 坐标

```xml
<dependency>
    <groupId>cn.kennylee.banyan</groupId>
    <artifactId>banyan-data-mongodb-springdata</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```

也可以用 BOM 统一管理版本：

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>cn.kennylee.banyan</groupId>
            <artifactId>banyan-bom</artifactId>
            <version>0.1.0-SNAPSHOT</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>
```

## 环境要求

- Java 17
- Spring Boot 3.4.x

## 构建

```bash
mvn clean install -DskipTests
```

只构建单个模块（含其依赖的模块）：

```bash
mvn -pl banyan-data/banyan-data-mysql-mybatis -am clean install -DskipTests
```

## 状态

早期阶段，API 尚未稳定。各模块已实现并以 `0.1.0-SNAPSHOT` 发布快照版本；在首个正式版本之前，公开 API 仍可能调整。

## License

[MIT](LICENSE) · `SPDX-License-Identifier: MIT`

每个发布的 jar 内也带有 `META-INF/LICENSE`。根 `pom.xml` 在 `process-resources` 阶段把根 `LICENSE` 复制到各模块的输出目录，所有模块（含新增模块）自动继承；**新模块不需要自己复制 `LICENSE`，也不要在子模块 pom 里重复配置该插件**。
