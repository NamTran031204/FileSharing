package org.example.filesharing.controllers;

import com.file.service.filesharing.core.entity.CommonResponse;
import lombok.RequiredArgsConstructor;
import org.example.filesharing.entities.dtos.transfer.TransferRequestDto;
import org.example.filesharing.entities.dtos.transfer.TransferResponseDto;
import org.example.filesharing.services.ItemTransferService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("api/project/{projectId}/items")
@RequiredArgsConstructor
public class ItemTransferController {

    private final ItemTransferService itemTransferService;

    @PostMapping("/move")
    public CommonResponse<TransferResponseDto> move(@PathVariable("projectId") String projectId,
                                                    @RequestBody TransferRequestDto request) {
        return CommonResponse.success(itemTransferService.move(projectId, request));
    }

    @PostMapping("/copy")
    public CommonResponse<TransferResponseDto> copy(@PathVariable("projectId") String projectId,
                                                    @RequestBody TransferRequestDto request) {
        return CommonResponse.success(itemTransferService.copy(projectId, request));
    }
}
