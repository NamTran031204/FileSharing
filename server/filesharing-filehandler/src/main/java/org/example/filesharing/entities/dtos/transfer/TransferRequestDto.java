package org.example.filesharing.entities.dtos.transfer;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TransferRequestDto {
    private List<Item> items;
    /** null = goc project */
    private String targetFolderId;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item {
        private ItemType type;
        private String id;
    }
}
