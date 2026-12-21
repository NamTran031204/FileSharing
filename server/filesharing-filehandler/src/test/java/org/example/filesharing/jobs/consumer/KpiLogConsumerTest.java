package org.example.filesharing.jobs.consumer;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.file.service.filesharing.core.logging.KpiCodec;
import com.file.service.filesharing.core.logging.KpiProperties;
import com.file.service.filesharing.core.logging.KpiPublisher;
import com.file.service.filesharing.core.logging.KpiRecord;
import com.mongodb.MongoBulkWriteException;
import com.mongodb.ServerAddress;
import com.mongodb.bulk.BulkWriteError;
import com.mongodb.bulk.BulkWriteResult;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.bson.BsonDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.BulkOperationException;
import org.springframework.data.mongodb.core.BulkOperations;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.Acknowledgment;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class KpiLogConsumerTest {

    private MongoTemplate mongo;
    private BulkOperations bulk;
    private KafkaTemplate<String, String> dlq;
    private Acknowledgment ack;
    private KpiLogConsumer consumer;
    private ListAppender<ILoggingEvent> fileLog;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        mongo = mock(MongoTemplate.class);
        bulk = mock(BulkOperations.class);
        when(mongo.bulkOps(any(BulkOperations.BulkMode.class), eq(KpiRecord.class))).thenReturn(bulk);
        when(bulk.insert(any(List.class))).thenReturn(bulk);
        dlq = mock(KafkaTemplate.class);
        when(dlq.send(anyString(), any(), any())).thenReturn(CompletableFuture.completedFuture(null));
        KpiPublisher publisher = mock(KpiPublisher.class);
        when(publisher.template()).thenReturn(dlq);
        when(publisher.properties()).thenReturn(new KpiProperties());
        ack = mock(Acknowledgment.class);
        consumer = new KpiLogConsumer(mongo, publisher);
        fileLog = new ListAppender<>();
        fileLog.start();
        ((Logger) LoggerFactory.getLogger("KPI_LOG")).addAppender(fileLog);
    }

    @AfterEach
    void tearDown() {
        ((Logger) LoggerFactory.getLogger("KPI_LOG")).detachAppender(fileLog);
    }

    private static String json(String eventId) {
        return KpiCodec.toJson(KpiRecord.builder().eventId(eventId).transactionType("HTTP")
                .startTime(Instant.parse("2026-12-17T10:00:00Z")).build());
    }

    private static ConsumerRecord<String, String> rec(long offset, String value) {
        return new ConsumerRecord<>("log_kpi_topic", 0, offset, "k", value);
    }

    private static BulkOperationException bulkError(int code, int index) {
        BulkWriteError err = new BulkWriteError(code, "loi", new BsonDocument(), index);
        return new BulkOperationException("bulk",
                new MongoBulkWriteException(BulkWriteResult.unacknowledged(), List.of(err), null, new ServerAddress(), Set.of()));
    }

    @Test
    void trungKhoa11000ChiGhiFileChoDocumentMoiVaVanAck() throws Exception {
        when(bulk.execute()).thenThrow(bulkError(11000, 1));
        consumer.consume(List.of(rec(0, json("e0")), rec(1, json("e1")), rec(2, json("e2"))), ack);
        verify(ack).acknowledge();
        assertEquals(2, fileLog.list.size());
        assertTrue(fileLog.list.get(0).getFormattedMessage().contains("\"eventId\":\"e0\""));
        assertTrue(fileLog.list.get(1).getFormattedMessage().contains("\"eventId\":\"e2\""));
        verifyNoInteractions(dlq);
    }

    @Test
    void banGhiHongSangDlqKhongRetryBanGhiHopLeVanLuu() throws Exception {
        consumer.consume(List.of(rec(0, "khong phai json"),
                rec(1, "{\"eventId\":\"e1\"}"),
                rec(2, json("e2"))), ack);
        verify(dlq, times(2)).send(eq("log_kpi_topic.dlq"), any(), any());
        verify(bulk).insert(argThat((List<?> l) -> l.size() == 1));
        verify(ack).acknowledge();
        assertEquals(1, fileLog.list.size());
    }

    @Test
    void loiMongoKhac11000NemRaVaKhongAck() {
        when(bulk.execute()).thenThrow(bulkError(13, 0));
        assertThrows(BulkOperationException.class,
                () -> consumer.consume(List.of(rec(0, json("e0")), rec(1, json("e1"))), ack));
        verify(ack, never()).acknowledge();
        // document loi (index 0) khong duoc ghi file, document con lai da insert thi duoc ghi
        assertEquals(1, fileLog.list.size());
        assertTrue(fileLog.list.get(0).getFormattedMessage().contains("\"eventId\":\"e1\""));
    }

    @Test
    void khongLoiThiGhiFileDuSoDongVaAck() throws Exception {
        consumer.consume(List.of(rec(0, json("e0")), rec(1, json("e1"))), ack);
        assertEquals(2, fileLog.list.size());
        verify(ack).acknowledge();
    }
}
