package cn.kennylee.banyan.mq.kafka.spring;

import cn.kennylee.banyan.commons.error.ErrorCode;
import cn.kennylee.banyan.commons.error.Messages;
import cn.kennylee.banyan.mq.core.MqCapability;
import cn.kennylee.banyan.mq.core.MqConsumeContext;
import cn.kennylee.banyan.mq.core.MqHeaders;
import cn.kennylee.banyan.mq.core.MqMessage;
import cn.kennylee.banyan.mq.core.MqMessageAttributes;
import cn.kennylee.banyan.mq.core.spi.MqBackend;
import cn.kennylee.banyan.mq.core.spi.MqConsumerDefinition;
import cn.kennylee.banyan.mq.core.spi.MqConsumerHandler;
import cn.kennylee.banyan.mq.core.spi.MqSendRequest;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;

/**
 * Kafka 后端：同步发送与编程式消费者容器注册。
 *
 * <p>Kafka 没有原生 tag 与延迟消息能力，二者在能力声明中不出现，
 * 使用时会由路由层在使用前拒绝。</p>
 *
 * @author kennylee
 * @since 0.1.0
 */
@Slf4j
public final class KafkaMqBackend implements MqBackend, DisposableBean {

    /** 后端类型标识。 */
    private static final String TYPE = "kafka";

    /** 未配置 maxRetryTimes 时的默认重试次数。 */
    private static final int DEFAULT_RETRY_TIMES = 3;

    /** 发送模板。 */
    private final KafkaTemplate<String, String> template;

    /** 消费者工厂。 */
    private final ConsumerFactory<String, String> consumerFactory;

    /** 已启动的消费者容器，销毁时统一停止。 */
    private final List<ConcurrentMessageListenerContainer<String, String>> containers = new ArrayList<>();

    /**
     * 构造 Kafka 后端。
     *
     * @param template        发送模板
     * @param consumerFactory 消费者工厂
     */
    public KafkaMqBackend(KafkaTemplate<String, String> template,
                          ConsumerFactory<String, String> consumerFactory) {
        this.template = template;
        this.consumerFactory = consumerFactory;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public Set<MqCapability> capabilities() {
        return Set.of();
    }

    @Override
    public void send(MqSendRequest request, MqMessage message) {
        log.debug(Messages.get(ErrorCode.MQ_KAFKA_SEND_DEBUG, request.getTopic(), message.getKey()));
        ProducerRecord<String, String> record = new ProducerRecord<>(
                request.getTopic(), null, message.getTimestamp(), message.getKey(), message.getBody());
        message.getHeaders().forEach((name, value) -> addHeader(record, name, value));
        message.getExtra().forEach((name, value) ->
                addHeader(record, MqHeaders.EXTRA_PREFIX + name, value));
        addHeader(record, MqHeaders.TIMESTAMP, String.valueOf(message.getTimestamp()));
        try {
            template.send(record).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(Messages.get(ErrorCode.MQ_SEND_FAILED,
                    "Kafka 发送被中断"), e);
        } catch (ExecutionException e) {
            throw new IllegalStateException(Messages.get(ErrorCode.MQ_SEND_FAILED,
                    String.valueOf(e.getCause())), e.getCause());
        }
    }

    @Override
    public void registerConsumer(MqConsumerDefinition definition, MqConsumerHandler handler) {
        ContainerProperties properties = new ContainerProperties(definition.getTopic());
        properties.setGroupId(definition.getGroup());
        properties.setMessageListener((org.springframework.kafka.listener.MessageListener<String, String>)
                record -> {
                    MqMessageAttributes attributes = attributesOf(record);
                    long timestamp = attributes.timestamp() == null
                            ? record.timestamp()
                            : attributes.timestamp();
                    MqMessage message = MqMessage.builder()
                            .body(record.value())
                            .key(record.key())
                            .headers(attributes.headers())
                            .extra(attributes.extra())
                            .timestamp(timestamp)
                            .build();
                    MqConsumeContext context = MqConsumeContext.builder()
                            .instance(definition.getInstance())
                            .topic(record.topic())
                            .messageId(messageIdOf(record))
                            .key(record.key())
                            .headers(attributes.headers())
                            .retryTimes(0)
                            .nativeMessage(record)
                            .build();
                    if (!handler.handle(message, context)) {
                        throw new IllegalStateException(Messages.get(ErrorCode.MQ_CONSUME_FAILED,
                                "Kafka " + messageIdOf(record)));
                    }
                });

        int concurrency = definition.getConcurrency() > 0 ? definition.getConcurrency() : 1;
        ConcurrentMessageListenerContainer<String, String> container =
                new ConcurrentMessageListenerContainer<>(consumerFactory, properties);
        container.setConcurrency(concurrency);
        // 有限重试后转发死信并提交原 offset：既不在分区上无限阻塞，也不静默丢消息
        int maxRetries = definition.getMaxRetryTimes() >= 0
                ? definition.getMaxRetryTimes() : DEFAULT_RETRY_TIMES;
        DeadLetterPublishingRecoverer publisher = new DeadLetterPublishingRecoverer(template);
        publisher.setFailIfSendResultIsError(true);
        publisher.setWaitForSendResultTimeout(Duration.ofSeconds(5));
        ConsumerRecordRecoverer recoverer = (record, ex) -> {
            // 死信尽力投递；目标 topic 不可用时跳过该消息，避免卡住分区
            try {
                publisher.accept(record, ex);
                log.error("Kafka 消费重试耗尽，已转发死信: topic={}, partition={}, offset={}",
                        record.topic(), record.partition(), record.offset());
            } catch (RuntimeException sendFailure) {
                log.error("Kafka 死信投递失败，跳过该消息: topic={}, partition={}, offset={}",
                        record.topic(), record.partition(), record.offset(), sendFailure);
            }
        };
        container.setCommonErrorHandler(new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, maxRetries)));
        container.start();
        containers.add(container);
        log.info(Messages.get(ErrorCode.MQ_KAFKA_CONSUMER_STARTED,
                definition.getTopic(), definition.getGroup(), definition.getConcurrency()));
    }

    @Override
    public void destroy() {
        containers.forEach(ConcurrentMessageListenerContainer::stop);
        containers.clear();
    }

    private static void addHeader(ProducerRecord<String, String> record, String name, String value) {
        if (value != null) {
            record.headers().add(name, value.getBytes(StandardCharsets.UTF_8));
        }
    }

    static MqMessageAttributes attributesOf(ConsumerRecord<String, String> record) {
        Map<String, String> headers = new LinkedHashMap<>();
        Map<String, String> extra = new LinkedHashMap<>();
        Long timestamp = null;
        for (org.apache.kafka.common.header.Header header : record.headers()) {
            String key = header.key();
            if (header.value() == null) {
                continue;
            }
            String value = new String(header.value(), StandardCharsets.UTF_8);
            if (MqHeaders.TIMESTAMP.equals(key)) {
                timestamp = MqHeaders.parseTimestamp(value);
            } else if (key.startsWith(MqHeaders.EXTRA_PREFIX)) {
                extra.put(key.substring(MqHeaders.EXTRA_PREFIX.length()), value);
            } else {
                headers.put(key, value);
            }
        }
        return new MqMessageAttributes(headers, extra, timestamp);
    }

    private static String messageIdOf(ConsumerRecord<String, String> record) {
        return record.topic() + "-" + record.partition() + "-" + record.offset();
    }
}
