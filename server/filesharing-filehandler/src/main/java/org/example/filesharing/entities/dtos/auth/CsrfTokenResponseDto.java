package org.example.filesharing.entities.dtos.auth;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class CsrfTokenResponseDto {
    private String token;
    private String headerName;
}
