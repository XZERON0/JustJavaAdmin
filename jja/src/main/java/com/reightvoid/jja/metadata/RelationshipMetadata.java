package com.reightvoid.jja.metadata;

public record RelationshipMetadata(
        String type,
        String targetEntity,
        String targetJavaType,
        boolean collection,
        boolean inverse,
        String targetPath
) {
    public RelationshipMetadata withTargetPath(String path) {
        return new RelationshipMetadata(type, targetEntity, targetJavaType, collection, inverse, path);
    }
}
