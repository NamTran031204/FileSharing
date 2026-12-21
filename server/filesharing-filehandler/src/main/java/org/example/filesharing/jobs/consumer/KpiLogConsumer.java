package org.example.filesharing.jobs.consumer;

import com.file.service.filesharing.core.logging.KpiCodec;
import com.file.service.filesharing.core.logging.KpiPublisher;
import com.file.service.filesharing.core.logging.KpiRecord;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.BulkOperationException;
import org.springframework.data.mongodb.core.BulkOperations;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Luu KPI vao collection kpi_logs theo batch. Chong trung bang _id = eventId, ban ghi hong sang DLQ ngay,
 * moi document moi insert ghi them 1 dong JSON vao logger KPI_LOG.
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "filesharing.log-kpi", name = "enabled", matchIfMissing = true)
public class KpiLogConsumer {

    private static final Logger KPI_FILE = LoggerFactory.getLogger("KPI_LOG");
    private static final int DUPLICATE_KEY = 11000;

    private final MongoTemplate mongoTemplate;
    private final KafkaTemplate<String, String> dlqTemplate;
    private final String dlqTopic;

    public KpiLogConsumer(MongoTemplate mongoTemplate, KpiPublisher publisher) {
        this.mongoTemplate = mongoTemplate;
        this.dlqTemplate = publisher.template();
        this.dlqTopic = publisher.properties().getDlqTopic();
    }

    @KafkaListener(
            topics = "${filesharing.log-kpi.topic:log_kpi_topic}",
            groupId = "${filesharing.log-kpi.group-id:file-handler-kpi}",
            containerFactory = "kpiListenerContainerFactory"
    )
    public void consume(List<ConsumerRecord<String, String>> records, Acknowledgment ack) throws Exception {
        List<KpiRecord> valid = new ArrayList<>(records.size());
        List<String> jsons = new ArrayList<>(records.size());
        for (ConsumerRecord<String, String> r : records) {
            try {
                valid.add(KpiCodec.fromJson(r.value()));
                jsons.add(r.value());
            } catch (IllegalArgumentException | NullPointerException e) {
                // ban ghi hong khong retry; gui dong bo de ack chi sau khi DLQ nhan
                log.error("KPI hong, chuyen DLQ topic={} partition={} offset={} lydo={}", r.topic(), r.partition(), r.offset(), e.getMessage());
                dlqTemplate.send(dlqTopic, r.key(), r.value()).get(5, TimeUnit.SECONDS);
            }
        }
        if (!valid.isEmpty()) {
            insert(valid, jsons);
        }
        ack.acknowledge();
    }

    private void insert(List<KpiRecord> valid, List<String> jsons) {
        Set<Integer> duplicated = new HashSet<>();
        RuntimeException failure = null;
        try {
            mongoTemplate.bulkOps(BulkOperations.BulkMode.UNORDERED, KpiRecord.class).insert(valid).execute();
        } catch (BulkOperationException e) {
            for (var err : e.getErrors()) {
                if (err.getCode() == DUPLICATE_KEY) {
                    duplicated.add(err.getIndex());
                } else {
                    duplicated.add(err.getIndex());
                    failure = e;
                }
            }
            if (e.getErrors().isEmpty()) {
                failure = e;
            }
        }
        // chi ghi file cho document da insert that; loi khac 11000 thi ghi phan da insert roi nem lai de retry
        for (int i = 0; i < valid.size(); i++) {
            if (!duplicated.contains(i)) {
                KPI_FILE.info(jsons.get(i));
            }
        }
        if (failure != null) {
            throw failure;
        }
    }
}
