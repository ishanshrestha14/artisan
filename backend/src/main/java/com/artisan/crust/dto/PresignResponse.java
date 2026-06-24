package com.artisan.crust.dto;

public record PresignResponse(String objectKey, String uploadUrl, String publicUrl, long expiresInSeconds) {}
