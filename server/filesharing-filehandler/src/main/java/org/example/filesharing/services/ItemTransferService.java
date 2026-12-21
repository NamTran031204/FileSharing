package org.example.filesharing.services;

import org.example.filesharing.entities.dtos.transfer.TransferRequestDto;
import org.example.filesharing.entities.dtos.transfer.TransferResponseDto;

/** Di chuyen, sao chep nhieu asset/folder trong mot project, ket qua tung muc. */
public interface ItemTransferService {
    TransferResponseDto move(String projectId, TransferRequestDto request);

    TransferResponseDto copy(String projectId, TransferRequestDto request);
}
