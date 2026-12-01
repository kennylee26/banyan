# banyan-excel-parser-fastexcel

基于 FastExcel 的解析实现：把 xlsx / CSV 输入源流式解码成目标类型的行，按批次推给公共层。

## 一、模块能力

- **流式读取与分批**：按 `batchSize` 攒批推给公共层，解析阶段单线程、不驻留全量数据；支持按名称或索引选 sheet、多行表头、CSV（UTF-8），以及 `headerAlias` / `@ExcelProperty` / 字段名三种表头映射。
- **类型转换**：DTO 路径把单元格字符串转常见基本类型、包装类型、`BigDecimal`、`LocalDate`、`LocalDateTime` 与枚举；日期接受 ISO、`yyyy/M/d`、`yyyyMMdd`，日期时间接受 ISO、`yyyy-MM-dd HH:mm:ss`、`yyyy/M/d HH:mm:ss`，布尔接受 `true`/`false`、`1`/`0`、`是`/`否`，其它类型视为不支持。
- **按列号无表头读取**：`rawXlsx()` / `rawCsv()` 用 `ReadCellData` 取原生值（数字 `BigDecimal`、日期 `LocalDateTime`、字符串与布尔），数字取原始值、不受单元格显示格式影响；空单元格与整行无值的行跳过、不计数。CSV 全为字符串，日期由 `ExcelCells.as` 多格式兜底。
- **真早停**：`maxRows` 在 DTO 与按列号两条监听器上都在 `hasNext` 处早停，停止前主动 flush，最后不足一批的行不丢；`maxConsecutiveEmptyRows` 仅按列号模式生效。
- **引入即可用**：compile 直传 FastExcel 及其传递依赖，不需要再单独声明 FastExcel 或 POI。
- **已知边界**：CSV 物理行号不可靠（纯空行 `\n` 被丢弃、后续行号重排），`maxConsecutiveEmptyRows` 在 CSV 上只统计逗号占位行（`,,`）；xlsx 的日期化只看单元格格式、不看数值大小（`2.5` 配日期格式也会被当日期）。

适合需要真实读取 xlsx / CSV、又不想自己适配 Excel 库的项目；只需要零依赖契约、想换用别的读取库，或需要读取公式样式等 FastExcel 未暴露能力的场景，请改用 `banyan-excel-parser` 并自行实现 `ExcelRowReader`。

## 二、引入

```xml
<dependency>
    <groupId>cn.kennylee.banyan</groupId>
    <artifactId>banyan-excel-parser-fastexcel</artifactId>
</dependency>
```

版本由项目 BOM 管理；引入后 FastExcel 及其传递依赖（如 POI）会进入使用方依赖链。

## 三、快速开始

```java
ParseResult result = FastExcelParsers.xlsx(OrderRow.class)
    .batchSize(500)
    .read(inputStream, batch -> saveBatch(batch.rows()));
```

CSV：

```java
FastExcelParsers.csv(OrderRow.class)
    .read(file, batch -> handle(batch.rows()));
```

表头别名：

```java
FastExcelParsers.xlsx(OrderRow.class)
    .headerAlias("* 用户手机号", "mobile")
    .read(file, batch -> handle(batch.rows()));
```

按列号无表头（首行即数据，数值取原始值）：

```java
FastExcelParsers.rawXlsx()
    .maxRows(50)
    .read(file, batch -> {
        for (Map<String, Object> row : batch.rows()) {
            BigDecimal amount = ExcelCells.as(row, "C", BigDecimal.class);
        }
    });
```

## 四、表头与 sheet

- `headRowNumber` 默认 1；多行表头时用最后一行的文案建立列映射。
- `sheet(SheetRef.ofName("订单"))` 与 `sheet(SheetRef.ofIndex(1))` 二选一，后设覆盖先设。
- 表头列没有任何字段匹配时，该列被忽略；字段没有匹配列时保持默认值。

## 五、CSV

CSV 与 xlsx 走同一读取入口，公共层的能力（批次、保序、并发、`maxRows`、别名）都适用；CSV 没有 sheet 语义，`sheet` 配置对 CSV 无影响。编码固定 UTF-8。

## 六、依赖边界

- 只有本模块 compile 依赖 `cn.idev.excel:fastexcel`；公共模块 `banyan-excel-parser` 的主依赖链看不到它。
- FastExcel 的传递依赖（POI 等）随本模块进入使用方，由使用方的 BOM 与 Maven 调解。
- 本模块不是 starter，没有自动装配与配置项。

## 七、能力 → 代码位置

| 能力 | 源码位置 | 关键类型 |
|---|---|---|
| FastExcel 读取入口 | [`src/main/java/cn/kennylee/banyan/excel/parser/fastexcel/`](src/main/java/cn/kennylee/banyan/excel/parser/fastexcel/) | `FastExcelRowReader`、`FastExcelParsers` |
| 表头与字段映射 | [`src/main/java/cn/kennylee/banyan/excel/parser/fastexcel/`](src/main/java/cn/kennylee/banyan/excel/parser/fastexcel/) | `RowMapper` |
| 类型转换 | [`src/main/java/cn/kennylee/banyan/excel/parser/fastexcel/`](src/main/java/cn/kennylee/banyan/excel/parser/fastexcel/) | `ValueConverters` |
| 按列号原生值读取 | [`src/main/java/cn/kennylee/banyan/excel/parser/fastexcel/`](src/main/java/cn/kennylee/banyan/excel/parser/fastexcel/) | `CellValues` |
| 按列号监听与早停 | [`src/main/java/cn/kennylee/banyan/excel/parser/fastexcel/`](src/main/java/cn/kennylee/banyan/excel/parser/fastexcel/) | `FastExcelRowReader.RawRowListener` |

公共契约与参数说明见 `banyan-excel-parser` 模块的 README。
