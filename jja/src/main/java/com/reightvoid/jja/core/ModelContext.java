package com.reightvoid.jja.core;

import java.util.List;
import java.util.Map;

import com.reightvoid.jja.metadata.FieldMetadata;

import jakarta.persistence.metamodel.Attribute;
import jakarta.persistence.metamodel.EntityType;

/**
 * Resolved view of one admin model: entity + metadata with config applied
 * (hidden fields removed, read-only flags merged, defaults filled in).
 */
public final class ModelContext {

    private final AdminModelDefinition definition;
    private final EntityType<?> entityType;
    private final String entityName;
    private final String idField;
    private final List<FieldMetadata> fields;
    private final Map<String, FieldMetadata> byName;
    private final List<String> listDisplay;
    private final List<String> searchFields;
    private final List<String> listFilters;
    private final int pageSize;

    public ModelContext(
            AdminModelDefinition definition,
            EntityType<?> entityType,
            String entityName,
            String idField,
            List<FieldMetadata> fields,
            List<String> listDisplay,
            List<String> searchFields,
            List<String> listFilters,
            int pageSize) {
        this.definition = definition;
        this.entityType = entityType;
        this.entityName = entityName;
        this.idField = idField;
        this.fields = List.copyOf(fields);
        this.byName = new java.util.LinkedHashMap<>();
        for (FieldMetadata f : fields) {
            byName.put(f.name(), f);
        }
        this.listDisplay = List.copyOf(listDisplay);
        this.searchFields = List.copyOf(searchFields);
        this.listFilters = List.copyOf(listFilters);
        this.pageSize = pageSize;
    }

    public AdminModelDefinition definition() { return definition; }
    public Class<?> entityClass() { return definition.entityClass(); }
    public String path() { return definition.path(); }
    public String name() { return definition.name(); }
    public String entityName() { return entityName; }
    public String idField() { return idField; }
    public List<FieldMetadata> fields() { return fields; }
    public List<String> listDisplay() { return listDisplay; }
    public List<String> searchFields() { return searchFields; }
    public List<String> listFilters() { return listFilters; }
    public int pageSize() { return pageSize; }
    public EntityType<?> entityType() { return entityType; }

    public FieldMetadata field(String name) {
        return byName.get(name);
    }

    public Attribute<?, ?> attribute(String name) {
        return entityType.getAttribute(name);
    }

    public Class<?> idType() {
        return entityType.getIdType().getJavaType();
    }

    public boolean allowCreate() { return definition.config().isAllowCreate(); }
    public boolean allowUpdate() { return definition.config().isAllowUpdate(); }
    public boolean allowDelete() { return definition.config().isAllowDelete(); }
}
