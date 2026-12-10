package cn.kennylee.banyan.excel.parser.fastexcel;

import cn.idev.excel.ExcelReader;
import cn.idev.excel.FastExcel;
import cn.idev.excel.context.AnalysisContext;
import cn.idev.excel.enums.ReadDefaultReturnEnum;
import cn.idev.excel.metadata.data.ReadCellData;
import cn.idev.excel.read.builder.ExcelReaderBuilder;
import cn.idev.excel.read.listener.ReadListener;
import cn.idev.excel.read.metadata.ReadSheet;
import cn.idev.excel.read.metadata.holder.ReadRowHolder;
import cn.idev.excel.support.ExcelTypeEnum;
import cn.kennylee.banyan.commons.error.BanyanException;
import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.excel.parser.ExcelCells;
import cn.kennylee.banyan.excel.parser.ExcelRowReader;
import cn.kennylee.banyan.excel.parser.ParseFormat;
import cn.kennylee.banyan.excel.parser.ReaderContext;
import cn.kennylee.banyan.excel.parser.ReadBatch;
import cn.kennylee.banyan.excel.parser.RowError;
import cn.kennylee.banyan.excel.parser.RowSink;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 基于 FastExcel 的行读取器：按表头建立列到字段的映射，逐行解码后推给公共层。
 *
 * <p>解析本身单线程串行；并发与背压由公共层处理。不关闭调用方传入的输入流。</p>
 *
 * @param <T> 行类型
 * @author kennylee
 * @since 0.1.0
 */
public final class FastExcelRowReader<T> implements ExcelRowReader<T> {

    private ExcelReader reader;

    private ReadSheet readSheet;

    private SinkListener<T> listener;

    private RawRowListener<T> rawListener;

    @Override
    public void open(ReaderContext<T> context) throws IOException {
        // 仅按列号模式且启用连续空行阈值时才需要让空行到达监听器；DTO 路径保持原行为。
        boolean ignoreEmptyRow = context.ignoreEmptyRow()
            && (!context.columnMode() || context.maxConsecutiveEmptyRows() < 0);
        ExcelReaderBuilder builder = FastExcel.read(context.source())
            .excelType(toType(context.format()))
            .headRowNumber(context.headRowNumber())
            .ignoreEmptyRow(ignoreEmptyRow)
            .autoCloseStream(false);
        if (context.columnMode()) {
            this.rawListener = new RawRowListener<>(context);
            builder.readDefaultReturn(ReadDefaultReturnEnum.READ_CELL_DATA);
            builder.registerReadListener(rawListener);
        } else {
            this.listener = new SinkListener<>(context);
            builder.readDefaultReturn(ReadDefaultReturnEnum.READ_CELL_DATA);
            builder.registerReadListener(listener);
        }
        if (context.format() == ParseFormat.CSV) {
            builder.charset(StandardCharsets.UTF_8);
        }
        this.reader = builder.build();
        this.readSheet = new ReadSheet(context.sheet().index(), context.sheet().name());
    }

    @Override
    public void read(RowSink<T> sink) {
        if (rawListener != null) {
            rawListener.bindSink(sink);
        } else {
            listener.bindSink(sink);
        }
        reader.read(readSheet);
    }

    @Override
    public void close() throws IOException {
        if (reader != null) {
            reader.close();
        }
    }

    private static ExcelTypeEnum toType(ParseFormat format) {
        return switch (format) {
            case XLSX -> ExcelTypeEnum.XLSX;
            case CSV -> ExcelTypeEnum.CSV;
        };
    }

    /**
     * 把 FastExcel 的逐行回调转成批次推进。
     */
    private static final class SinkListener<T> implements ReadListener<Map<Integer, ReadCellData<?>>> {

        private final ReaderContext<T> context;

        private RowMapper<T> mapper;

        private RowSink<T> sink;

        private final List<T> buffer = new ArrayList<>();

        private int bufferFirstRowIndex;

        private int emittedRows;

        private volatile boolean stopped;

        SinkListener(ReaderContext<T> context) {
            this.context = context;
        }

        void bindSink(RowSink<T> sink) {
            this.sink = sink;
        }

        @Override
        public void invokeHead(Map<Integer, ReadCellData<?>> headMap, AnalysisContext analysisContext) {
            this.mapper = RowMapper.create(context.rowType(), headMap, context.headerAliases());
        }

        @Override
        public void invoke(Map<Integer, ReadCellData<?>> row, AnalysisContext analysisContext) {
            if (stopped) {
                return;
            }
            if (mapper == null) {
                throw new BanyanException(ErrorCode.PARSE_FAILED,
                    new IllegalStateException("未读取到表头，无法建立列映射"));
            }
            // 表头存在但没有任何列匹配到字段时拒绝，避免返回一堆空对象（双表头会在多次回调后才有映射）
            if (!mapper.hasColumns()) {
                throw new BanyanException(ErrorCode.PARSE_FAILED,
                    new IllegalStateException("表头没有任何列匹配到字段"));
            }
            int rowIndex = rowIndex(analysisContext);
            T mapped;
            try {
                mapped = mapper.mapCells(row);
            } catch (RuntimeException e) {
                handleConvertError(rowIndex, e);
                return;
            }
            if (buffer.isEmpty()) {
                bufferFirstRowIndex = rowIndex;
            }
            buffer.add(mapped);
            emittedRows++;
            if (buffer.size() >= context.batchSize()) {
                flush();
            }
            if (context.maxRows() > 0 && emittedRows >= context.maxRows()) {
                stop();
            }
        }

        @Override
        public void doAfterAllAnalysed(AnalysisContext analysisContext) {
            flush();
        }

        /**
         * 先推完剩余行再置停止位；早停路径不会触发 doAfterAllAnalysed，必须在此兜底 flush。
         */
        private void stop() {
            flush();
            stopped = true;
        }

        private void flush() {
            if (buffer.isEmpty()) {
                return;
            }
            List<T> batch = List.copyOf(buffer);
            buffer.clear();
            if (!sink.accept(batch, bufferFirstRowIndex)) {
                stopped = true;
            }
        }

        @Override
        public boolean hasNext(AnalysisContext analysisContext) {
            return !stopped;
        }

        @Override
        public void onException(Exception exception, AnalysisContext analysisContext) {
            if (context.onConvertError() == null) {
                throw new BanyanException(ErrorCode.PARSE_FAILED, exception);
            }
            context.onConvertError().accept(
                new RowError(rowIndex(analysisContext), exception.getMessage(), exception));
        }

        private void handleConvertError(int rowIndex, RuntimeException e) {
            if (context.onConvertError() == null) {
                throw new BanyanException(ErrorCode.PARSE_FAILED, e);
            }
            context.onConvertError().accept(new RowError(rowIndex, e.getMessage(), e));
        }

        private static int rowIndex(AnalysisContext analysisContext) {
            ReadRowHolder holder = analysisContext.readRowHolder();
            return holder == null || holder.getRowIndex() == null ? 0 : holder.getRowIndex() + 1;
        }
    }

    /**
     * 按列号读取的监听器：把单元格转成「大写列名 → 原生值」的行，按批次推送，支持真早停。
     */
    private static final class RawRowListener<T> implements ReadListener<Map<Integer, ReadCellData<?>>> {

        private final ReaderContext<T> context;

        private RowSink<T> sink;

        private final List<T> buffer = new ArrayList<>();

        private int bufferFirstRowIndex;

        private int emittedRows;

        private int emptyStreak;

        private volatile boolean stopped;

        RawRowListener(ReaderContext<T> context) {
            this.context = context;
        }

        void bindSink(RowSink<T> sink) {
            this.sink = sink;
        }

        @Override
        public void invoke(Map<Integer, ReadCellData<?>> row, AnalysisContext analysisContext) {
            if (stopped) {
                return;
            }
            Map<String, Object> mapped = toRow(row);
            if (mapped.isEmpty()) {
                onEmptyRow();
                return;
            }
            emptyStreak = 0;
            int rowIndex = rowIndex(analysisContext);
            if (buffer.isEmpty()) {
                bufferFirstRowIndex = rowIndex;
            }
            buffer.add(castRow(mapped));
            emittedRows++;
            if (buffer.size() >= context.batchSize()) {
                flush();
            }
            if (reachedMaxRows()) {
                stop();
            }
        }

        @Override
        public void doAfterAllAnalysed(AnalysisContext analysisContext) {
            flush();
        }

        @Override
        public boolean hasNext(AnalysisContext analysisContext) {
            return !stopped;
        }

        @Override
        public void onException(Exception exception, AnalysisContext analysisContext) {
            throw new BanyanException(ErrorCode.PARSE_FAILED, exception);
        }

        private void onEmptyRow() {
            int limit = context.maxConsecutiveEmptyRows();
            if (limit <= 0) {
                return;
            }
            emptyStreak++;
            if (emptyStreak >= limit) {
                stop();
            }
        }

        private boolean reachedMaxRows() {
            return context.maxRows() > 0 && emittedRows >= context.maxRows();
        }

        /**
         * 先推完剩余行再置停止位；早停路径不会触发 doAfterAllAnalysed，必须在此兜底 flush。
         */
        private void stop() {
            flush();
            stopped = true;
        }

        private void flush() {
            if (buffer.isEmpty()) {
                return;
            }
            List<T> batch = List.copyOf(buffer);
            buffer.clear();
            if (!sink.accept(batch, bufferFirstRowIndex)) {
                stopped = true;
            }
        }

        private Map<String, Object> toRow(Map<Integer, ReadCellData<?>> row) {
            Map<String, Object> mapped = new LinkedHashMap<>();
            for (Map.Entry<Integer, ReadCellData<?>> entry : row.entrySet()) {
                Object value = CellValues.toValue(entry.getValue());
                if (value != null) {
                    mapped.put(ExcelCells.indexToColumn(entry.getKey()), value);
                }
            }
            return mapped;
        }

        @SuppressWarnings("unchecked")
        private T castRow(Map<String, Object> mapped) {
            return (T) mapped;
        }

        private static int rowIndex(AnalysisContext analysisContext) {
            ReadRowHolder holder = analysisContext.readRowHolder();
            return holder == null || holder.getRowIndex() == null ? 0 : holder.getRowIndex() + 1;
        }
    }
}
