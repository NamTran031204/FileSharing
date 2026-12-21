package org.example.filesharing.entities.dtos.transfer;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TransferResponseDto {
    private List<TransferResultDto> results;
}
