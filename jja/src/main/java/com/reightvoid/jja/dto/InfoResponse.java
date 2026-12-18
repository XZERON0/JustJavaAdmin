package com.reightvoid.jja.dto;

/** mode is the lower-case security mode: external, local or disabled. */
public record InfoResponse(String title, String user, String mode) {

    public InfoResponse(String title, String user) {
        this(title, user, null);
    }
}
