package com.saas.starter.service;

import com.saas.starter.workflow.WorkspaceAccess;
import com.saas.starter.domain.User;
import com.saas.starter.dto.UserDto;
import com.saas.starter.exception.NotFoundException;
import com.saas.starter.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository userRepository;

    private final WorkspaceAccess access;

    public UserService(UserRepository userRepository, WorkspaceAccess access) {
        this.access = access;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public UserDto getCurrentUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found"));
        return UserDto.fromEntity(user);
    }

    @Transactional(readOnly = true)
    public UserDto getUserById(Long userId, Long actor, Long org) {
        if (org == null) throw new NotFoundException("Workspace not found");
        access.role(org,actor);
        access.role(org,userId);
        UserDto result = getCurrentUser(userId);
        result.setOrganizations(result.getOrganizations().stream().filter(m -> org.equals(m.getOrganizationId())).toList());
        return result;
    }
}
