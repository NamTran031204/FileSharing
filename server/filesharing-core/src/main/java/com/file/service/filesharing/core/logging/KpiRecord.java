package com.file.service.filesharing.core.logging;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;

/** Mot ban ghi KPI: 1 HTTP request, 1 attempt job hoac 1 lan xu ly email. Cung la document cua collection kpi_logs. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "kpi_logs")
public class KpiRecord {

    public static final String TYPE_HTTP = "HTTP";
    public static final String TYPE_JOB = "JOB";
    public static final String TYPE_EMAIL = "EMAIL";

    /** UUID do producer sinh; la _id nen Kafka gui lai khong sinh ban ghi thu hai. */
    @Id
    private String eventId;
    private String applicationCode;
    private String serviceCode;
    private String transactionType;
    private String requestId;
    private String transactionId;
    private String sessionId;
    private String actionName;
    private String threadName;
    private String ipPortCurrentNode;
    private Instant startTime;
    private Instant endTime;
    /** mili giay */
    private Long duration;
    /** 0 thanh cong, 1 loi */
    private Integer transactionStatus;
    private String errorCode;
    private String errorDescription;
    private String exceptionDetail;

    // nhom HTTP
    private String httpMethod;
    private String url;
    private Integer httpStatusCode;
    private String clientIp;
    private String browserInfo;
    private String userId;
    private String userName;
    private String requestContent;

    private Map<String, Object> dataExtend;
}
