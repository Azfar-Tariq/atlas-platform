package com.saas.starter.dto;

public record AuthResponse(String accessToken, String tokenType, long expiresIn, long sessionId, UserDto user) {}
