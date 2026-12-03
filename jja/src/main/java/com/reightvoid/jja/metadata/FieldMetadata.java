package com.reightvoid.jja.metadata;

import java.util.List;

/**
 * fieldType is one of: string, text, integer, number, boolean, date, time,
 * datetime, enum, relationship, collection, object.
 */
public record FieldMetadata(
        String name,
        String label,
        String javaType,
        String fieldType,
        boolean id,
        boolean version,
        boolean nullable,
        boolean generated,
        boolean collection,
        boolean readOnly,
        Integer length,
        Integer precision,
        Integer scale,
        List<String> enumValues,
        RelationshipMetadata relationship
) {
    public FieldMetadata withReadOnly(boolean value) {
        return new FieldMetadata(name, label, javaType, fieldType, id, version, nullable, generated,
                collection, value, length, precision, scale, enumValues, relationship);
    }

    public FieldMetadata withRelationship(RelationshipMetadata value) {
        return new FieldMetadata(name, label, javaType, fieldType, id, version, nullable, generated,
                collection, readOnly, length, precision, scale, enumValues, value);
    }
}
