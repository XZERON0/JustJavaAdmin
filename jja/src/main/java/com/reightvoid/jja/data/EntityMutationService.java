package com.reightvoid.jja.data;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;

import com.reightvoid.jja.core.ModelContext;
import com.reightvoid.jja.exception.AdminBadRequestException;
import com.reightvoid.jja.metadata.FieldMetadata;

import jakarta.persistence.EntityManager;
import jakarta.persistence.metamodel.Attribute;
import jakarta.persistence.metamodel.EntityType;
import jakarta.persistence.metamodel.PluralAttribute;

/**
 * Write side: create / update / delete from JSON-like maps.
 */
public class EntityMutationService {

    private final EntityManager em;
    private final EntityQueryService queries;

    public EntityMutationService(EntityManager em, EntityQueryService queries) {
        this.em = em;
        this.queries = queries;
    }

    public Object create(ModelContext ctx, Map<String, Object> body) {
        Object entity = instantiate(ctx.entityClass());
        apply(ctx, entity, body, true);
        em.persist(entity);
        em.flush();
        return entity;
    }

    public Object update(ModelContext ctx, String id, Map<String, Object> body) {
        Object entity = queries.find(ctx, id);
        apply(ctx, entity, body, false);
        em.flush();
        return entity;
    }

    public void delete(ModelContext ctx, String id) {
        Object entity = queries.find(ctx, id);
        em.remove(entity);
        em.flush();
    }

    // ------------------------------------------------------------------

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void apply(ModelContext ctx, Object entity, Map<String, Object> body, boolean creating) {
        Map<String, String> errors = new LinkedHashMap<>();

        for (FieldMetadata f : ctx.fields()) {
            if (f.readOnly() || f.version()) {
                continue;
            }
            if (f.id() && (f.generated() || !creating)) {
                continue;
            }
            if (!body.containsKey(f.name())) {
                continue; // partial update
            }

            Attribute<?, ?> attribute = ctx.attribute(f.name());
            Object raw = body.get(f.name());
            if (raw instanceof String s && s.isEmpty()) {
                boolean textual = f.fieldType().equals("string") || f.fieldType().equals("text");
                if (!textual || f.nullable()) {
                    raw = null; // empty input means "no value"
                }
            }

            try {
                if (f.relationship() != null && f.collection()) {
                    setCollection(entity, attribute, (PluralAttribute) attribute, raw);
                } else if (f.relationship() != null) {
                    JpaAttributeAccess.set(entity, attribute, raw == null ? null : loadTarget(attribute.getJavaType(), raw));
                } else {
                    Object value = ValueConverter.convert(raw, attribute.getJavaType());
                    if (value == null && attribute.getJavaType().isPrimitive()) {
                        errors.put(f.name(), "Required");
                        continue;
                    }
                    JpaAttributeAccess.set(entity, attribute, value);
                }
            } catch (AdminBadRequestException e) {
                errors.put(f.name(), e.getMessage());
            } catch (IllegalArgumentException e) {
                errors.put(f.name(), "Invalid value");
            }
        }

        // required check after applying, so partial updates keep existing values
        for (FieldMetadata f : ctx.fields()) {
            if (f.readOnly() || f.nullable() || f.version() || f.collection() || errors.containsKey(f.name())) {
                continue;
            }
            if (f.id() && f.generated()) {
                continue;
            }
            Object current = JpaAttributeAccess.get(entity, ctx.attribute(f.name()));
            if (current == null) {
                errors.put(f.name(), "Required");
            }
        }

        if (!errors.isEmpty()) {
            throw new AdminBadRequestException("Validation failed", errors);
        }
    }

    private Object loadTarget(Class<?> targetClass, Object raw) {
        Object idValue = raw instanceof Map<?, ?> m ? m.get("id") : raw;
        if (idValue == null) {
            return null;
        }
        EntityType<?> target = em.getMetamodel().entity(targetClass);
        Object id;
        try {
            id = ValueConverter.convert(idValue, target.getIdType().getJavaType());
        } catch (IllegalArgumentException e) {
            throw new AdminBadRequestException("Invalid id: " + idValue);
        }
        Object found = em.find(targetClass, id);
        if (found == null) {
            throw new AdminBadRequestException("Not found: " + idValue);
        }
        return found;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void setCollection(Object entity, Attribute<?, ?> attribute, PluralAttribute plural, Object raw) {
        List<Object> items = new ArrayList<>();
        if (raw instanceof Collection<?> c) {
            Class<?> elementType = plural.getElementType().getJavaType();
            for (Object o : c) {
                items.add(loadTarget(elementType, o));
            }
        } else if (raw != null) {
            throw new AdminBadRequestException("Expected a list");
        }

        Object current = JpaAttributeAccess.get(entity, attribute);
        if (current instanceof Collection existing) {
            existing.clear();
            existing.addAll(items);
            return;
        }
        Class<?> type = attribute.getJavaType();
        Collection<Object> fresh;
        if (SortedSet.class.isAssignableFrom(type)) {
            fresh = new TreeSet<>();
        } else if (java.util.Set.class.isAssignableFrom(type)) {
            fresh = new LinkedHashSet<>();
        } else {
            fresh = new ArrayList<>();
        }
        fresh.addAll(items);
        JpaAttributeAccess.set(entity, attribute, fresh);
    }

    private Object instantiate(Class<?> type) {
        try {
            Constructor<?> ctor = type.getDeclaredConstructor();
            ctor.setAccessible(true);
            return ctor.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(type.getName() + " needs a no-arg constructor (JPA requires one)", e);
        }
    }
}
