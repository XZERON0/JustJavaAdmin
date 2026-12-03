package com.reightvoid.jja.dto;

import java.util.List;

import com.reightvoid.jja.metadata.FieldMetadata;

/** Everything the UI needs to render one model. */
public record ModelMeta(
        String path,
        String name,
        String entityName,
        String idField,
        List<FieldMetadata> fields,
        List<String> listDisplay,
        List<String> searchFields,
        List<String> listFilters,
        int pageSize,
        boolean allowCreate,
        boolean allowUpdate,
        boolean allowDelete
) {}
