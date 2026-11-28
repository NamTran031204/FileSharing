package org.example.filesharing.services;

import com.file.service.filesharing.core.entity.PageRequestDto;
import com.file.service.filesharing.core.entity.PageResult;
import org.example.filesharing.entities.dtos.auth.UserLoginRequestDto;
import org.example.filesharing.entities.dtos.auth.UserRegisterRequestDto;
import org.example.filesharing.entities.dtos.auth.UserRegisterResponseDto;
import org.example.filesharing.entities.dtos.user.UpdateUserRequestDto;
import org.example.filesharing.entities.dtos.user.UserDto;
import org.example.filesharing.entities.dtos.user.UserSearchRequestDto;
import org.example.filesharing.entities.models.user.AuthProviderInfo;
import jakarta.servlet.http.HttpServletRequest;

public interface UserService {
    // Authentication methods
    UserRegisterResponseDto registerUser(UserRegisterRequestDto input, AuthProviderInfo authProviderInfo);

    AuthSessionService.IssuedSession loginUser(UserLoginRequestDto input, HttpServletRequest req);

    // CRUD methods
    UserDto getUserById(String userId);

    UserDto getUserByEmail(String email);

    UserDto updateUser(String userId, UpdateUserRequestDto input);

    void deleteUser(String userId);

    PageResult<UserDto> searchUsers(PageRequestDto<UserSearchRequestDto> pageRequest);
}
