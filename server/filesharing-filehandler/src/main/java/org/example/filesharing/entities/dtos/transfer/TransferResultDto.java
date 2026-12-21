package org.example.filesharing.entities.dtos.transfer;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransferResultDto {
    private ItemType type;
    private String id;
    private TransferStatus status;
    private String errorCode;
    private String message;
    private String newId;
    /** so muc ben trong folder bi bo qua khi sao chep */
    private Integer skippedCount;
}
