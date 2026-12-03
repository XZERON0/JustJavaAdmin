package com.reightvoid.jja.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import com.reightvoid.jja.api.AdminModelConfig;
import com.reightvoid.jja.config.JjaProperties;
import com.reightvoid.jja.dto.ModelMeta;
import com.reightvoid.jja.dto.ModelSummary;
import com.reightvoid.jja.metadata.EntityMetadata;
import com.reightvoid.jja.metadata.EntityMetadataService;
import com.reightvoid.jja.metadata.FieldMetadata;
import com.reightvoid.jja.metadata.RelationshipMetadata;

import jakarta.persistence.EntityManagerFactory;

/**
 * Combines registry + JPA metadata + user config into ready-to-use {@link ModelContext}s.
 */
public class AdminModelService {

    private static final int DEFAULT_LIST_COLUMNS = 6;

    private final AdminRegistry registry;
    private final EntityMetadataService metadataService;
    private final EntityManagerFactory emf;
    private final JjaProperties properties;
    private final Map<String, ModelContext> cache = new ConcurrentHashMap<>();

    public AdminModelService(
            AdminRegistry registry,
            EntityMetadataService metadataService,
            EntityManagerFactory emf,
            JjaProperties properties) {
        this.registry = registry;
        this.metadataService = metadataService;
        this.emf = emf;
        this.properties = properties;
    }

    public ModelContext context(String path) {
        AdminModelDefinition definition = registry.get(path);
        return cache.computeIfAbsent(path, p -> build(definition));
    }

    /** Builds every model once so a bad config fails at startup instead of on first request. */
    public void validateAll() {
        for (AdminModelDefinition definition : registry.getAll()) {
            context(definition.path());
        }
    }

    public List<ModelSummary> summaries() {
        return registry.getAll().stream()
                .map(d -> new ModelSummary(d.path(), d.name(), d.entityClass().getSimpleName()))
                .toList();
    }

    public ModelMeta meta(ModelContext c) {
        return new ModelMeta(
                c.path(), c.name(), c.entityName(), c.idField(), c.fields(),
                c.listDisplay(), c.searchFields(), c.listFilters(), c.pageSize(),
                c.allowCreate(), c.allowUpdate(), c.allowDelete());
    }

    // ------------------------------------------------------------------

    private ModelContext build(AdminModelDefinition definition) {
        AdminModelConfig cfg = definition.config();
        EntityMetadata raw = metadataService.getMetadata(definition.entityClass());
        String model = definition.path();

        Set<String> known = raw.fields().stream().map(FieldMetadata::name)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        check(model, "listDisplay", cfg.getListDisplay(), known);
        check(model, "searchFields", cfg.getSearchFields(), known);
        check(model, "listFilters", cfg.getListFilters(), known);
        check(model, "hideFields", cfg.getHideFields(), known);
        check(model, "readOnlyFields", cfg.getReadOnlyFields(), known);

        if (raw.idField() == null) {
            throw new IllegalStateException("Model '" + model + "' has no single @Id attribute");
        }

        Set<String> hidden = new LinkedHashSet<>(cfg.getHideFields());
        hidden.remove(raw.idField());
        Set<String> readOnly = Set.copyOf(cfg.getReadOnlyFields());

        List<FieldMetadata> fields = new ArrayList<>();
        for (FieldMetadata f : raw.fields()) {
            if (hidden.contains(f.name())) {
                continue;
            }
            boolean ro = f.readOnly() || readOnly.contains(f.name());

            RelationshipMetadata rel = f.relationship();
            if (rel != null) {
                AdminModelDefinition target = registry.findByEntityClassName(rel.targetJavaType());
                if (target == null) {
                    ro = true; // nothing to pick from: target entity is not in the admin
                    f = f.withRelationship(rel.withTargetPath(null));
                } else {
                    f = f.withRelationship(rel.withTargetPath(target.path()));
                }
            }
            fields.add(f.withReadOnly(ro));
        }

        Set<String> visible = fields.stream().map(FieldMetadata::name)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        List<String> listDisplay = cfg.getListDisplay().stream().filter(visible::contains).toList();
        if (listDisplay.isEmpty()) {
            listDisplay = fields.stream()
                    .filter(f -> !f.fieldType().equals("text")
                            && !f.fieldType().equals("object")
                            && !f.collection())
                    .limit(DEFAULT_LIST_COLUMNS)
                    .map(FieldMetadata::name)
                    .toList();
        }

        List<String> searchFields = cfg.getSearchFields().stream().filter(visible::contains).toList();
        if (searchFields.isEmpty()) {
            searchFields = fields.stream()
                    .filter(f -> f.fieldType().equals("string") || f.fieldType().equals("text"))
                    .map(FieldMetadata::name)
                    .toList();
        }

        List<String> listFilters = cfg.getListFilters().stream().filter(visible::contains).toList();
        if (listFilters.isEmpty()) {
            listFilters = fields.stream()
                    .filter(f -> f.fieldType().equals("boolean")
                            || f.fieldType().equals("enum")
                            || (f.relationship() != null && !f.collection()
                                    && f.relationship().targetPath() != null))
                    .map(FieldMetadata::name)
                    .toList();
        }

        int pageSize = cfg.getPageSize() != null ? cfg.getPageSize() : properties.getDefaultPageSize();
        pageSize = Math.max(1, Math.min(pageSize, properties.getMaxPageSize()));

        return new ModelContext(
                definition,
                emf.getMetamodel().entity(definition.entityClass()),
                raw.entityName(),
                raw.idField(),
                fields,
                listDisplay,
                searchFields,
                listFilters,
                pageSize);
    }

    private void check(String model, String option, List<String> names, Set<String> known) {
        for (String n : names) {
            if (!known.contains(n)) {
                throw new IllegalArgumentException(
                        "Admin model '" + model + "': unknown field '" + n + "' in " + option
                                + ". Available fields: " + known);
            }
        }
    }
}
