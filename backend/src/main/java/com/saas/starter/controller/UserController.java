package com.saas.starter.controller;

import com.saas.starter.security.TenantContext;
import com.saas.starter.dto.UserDto;
import com.saas.starter.security.CurrentUser;
import com.saas.starter.security.UserPrincipal;
import com.saas.starter.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    public ResponseEntity<UserDto> getCurrentUser(@CurrentUser UserPrincipal currentUser) {
        UserDto user = userService.getCurrentUser(currentUser.getId());
        return ResponseEntity.ok(user);
    }

    @GetMapping("/{id}")
    public ResponseEntity<UserDto> getUserById(@PathVariable Long id, @CurrentUser UserPrincipal actor) {
        UserDto user = userService.getUserById(id,actor.getId(),TenantContext.getOrganizationId());
        return ResponseEntity.ok(user);
    }
}
