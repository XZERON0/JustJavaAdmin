package com.reightvoid.jja.dto;

public record ChangePasswordRequest(String currentPassword, String newPassword) {
    @Override
    public String toString() {
        return "ChangePasswordRequest[***]";
    }
}
