package com.reightvoid.jja.dto;

import java.util.Map;

public record ListRequest(
        int page,
        int size,
        String sort,
        boolean desc,
        String q,
        Map<String, String> filters
) {}
