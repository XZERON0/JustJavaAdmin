package com.reightvoid.jja.data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.hibernate.Hibernate;

import com.reightvoid.jja.core.ModelContext;
import com.reightvoid.jja.metadata.FieldMetadata;

import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.metamodel.Attribute;

/**
 * Entity -> JSON-friendly map. Must be called inside a transaction (lazy loading).
 */
public class RecordMapper {

    private final EntityManagerFactory emf;
    private final LabelResolver labels;

    public RecordMapper(EntityManagerFactory emf, LabelResolver labels) {
        this.emf = emf;
        this.labels = labels;
    }

    public Map<String, Object> toRecord(ModelContext ctx, Object entity, boolean detail) {
        Map<String, Object> out = new LinkedHashMap<>();

        for (FieldMetadata f : ctx.fields()) {
            Attribute<?, ?> attribute = ctx.attribute(f.name());
            boolean heavy = f.collection() || f.fieldType().equals("object");
            if (!detail && heavy && !ctx.listDisplay().contains(f.name())) {
                continue; // do not trigger lazy loads for columns nobody sees
            }
            Object value = JpaAttributeAccess.get(entity, attribute);
            out.put(f.name(), convert(f, value));
        }
        out.put("_label", labels.label(entity));
        return out;
    }

    private Object convert(FieldMetadata f, Object value) {
        if (value == null) {
            return f.collection() ? List.of() : null;
        }
        if (f.relationship() != null) {
            if (f.collection()) {
                Hibernate.initialize(value);
                List<Object> refs = new ArrayList<>();
                for (Object item : (Iterable<?>) value) {
                    refs.add(reference(item));
                }
                return refs;
            }
            return reference(value);
        }
        if (f.collection() && value instanceof Iterable<?> items) {
            Hibernate.initialize(value);
            List<Object> list = new ArrayList<>();
            for (Object item : items) {
                list.add(ValueConverter.toJson(item));
            }
            return list;
        }
        if (f.fieldType().equals("object")) {
            return value.toString();
        }
        return ValueConverter.toJson(value);
    }

    public Map<String, Object> reference(Object related) {
        Object real = Hibernate.unproxy(related);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", ValueConverter.toJson(emf.getPersistenceUnitUtil().getIdentifier(real)));
        m.put("label", labels.label(real));
        return m;
    }
}
