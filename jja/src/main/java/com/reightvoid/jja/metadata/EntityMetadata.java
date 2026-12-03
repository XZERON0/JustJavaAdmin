package com.reightvoid.jja.metadata;

import java.util.List;

public record EntityMetadata(
        String entityName,
        String javaType,
        String idField,
        List<FieldMetadata> fields
) {}
