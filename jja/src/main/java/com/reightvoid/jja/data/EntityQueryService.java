package com.reightvoid.jja.data;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.reightvoid.jja.core.ModelContext;
import com.reightvoid.jja.dto.ListRequest;
import com.reightvoid.jja.exception.AdminBadRequestException;
import com.reightvoid.jja.exception.AdminNotFoundException;
import com.reightvoid.jja.metadata.FieldMetadata;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.metamodel.EntityType;

/**
 * Read side: lists (search, filter, sort, paging), single rows and relation options.
 */
public class EntityQueryService {

    public record QueryResult(List<Object> content, long total) {}

    private final EntityManager em;
    private final LabelResolver labels;

    public EntityQueryService(EntityManager em, LabelResolver labels) {
        this.em = em;
        this.labels = labels;
    }

    @SuppressWarnings("unchecked")
    public QueryResult list(ModelContext ctx, ListRequest req) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        Class<Object> cls = (Class<Object>) ctx.entityClass();

        // rows
        CriteriaQuery<Object> cq = cb.createQuery(cls);
        Root<Object> root = cq.from(cls);
        cq.select(root).where(predicates(cb, root, ctx, req).toArray(new Predicate[0]));
        cq.orderBy(order(cb, root, ctx, req));

        TypedQuery<Object> query = em.createQuery(cq);
        query.setFirstResult(Math.max(0, req.page()) * req.size());
        query.setMaxResults(req.size());
        List<Object> rows = query.getResultList();

        // total
        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<Object> countRoot = countQuery.from(cls);
        countQuery.select(cb.count(countRoot))
                .where(predicates(cb, countRoot, ctx, req).toArray(new Predicate[0]));
        long total = em.createQuery(countQuery).getSingleResult();

        return new QueryResult(rows, total);
    }

    public Object find(ModelContext ctx, String rawId) {
        Object found = em.find(ctx.entityClass(), parseId(ctx, rawId));
        if (found == null) {
            throw new AdminNotFoundException(ctx.name() + " " + rawId + " not found");
        }
        return found;
    }

    @SuppressWarnings("unchecked")
    public List<Object> options(ModelContext ctx, String q, int limit) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        Class<Object> cls = (Class<Object>) ctx.entityClass();
        CriteriaQuery<Object> cq = cb.createQuery(cls);
        Root<Object> root = cq.from(cls);

        Optional<String> labelAttr = labels.labelAttributeName(cls);
        String sortBy = labelAttr.orElse(ctx.idField());

        if (q != null && !q.isBlank()) {
            String trimmed = q.trim();
            List<Predicate> any = new ArrayList<>();
            if (labelAttr.isPresent()) {
                Path<String> p = root.get(labelAttr.get());
                any.add(cb.like(cb.lower(p), like(trimmed), '\\'));
            }
            try {
                any.add(cb.equal(root.get(ctx.idField()), ValueConverter.convert(trimmed, ctx.idType())));
            } catch (RuntimeException ignored) {
                // q is not an id - fine
            }
            cq.where(cb.or(any.toArray(new Predicate[0])));
        }
        cq.select(root).orderBy(cb.asc(root.get(sortBy)));

        return em.createQuery(cq).setMaxResults(limit).getResultList();
    }

    public Object parseId(ModelContext ctx, String raw) {
        try {
            return ValueConverter.convert(raw, ctx.idType());
        } catch (IllegalArgumentException e) {
            throw new AdminNotFoundException(ctx.name() + " " + raw + " not found");
        }
    }

    // ------------------------------------------------------------------

    private List<Predicate> predicates(CriteriaBuilder cb, Root<Object> root, ModelContext ctx, ListRequest req) {
        List<Predicate> out = new ArrayList<>();

        if (req.q() != null && !req.q().isBlank()) {
            String q = req.q().trim();
            List<Predicate> any = new ArrayList<>();
            for (String name : ctx.searchFields()) {
                FieldMetadata f = ctx.field(name);
                switch (f.fieldType()) {
                    case "string", "text" -> {
                        Path<String> p = root.get(name);
                        any.add(cb.like(cb.lower(p), like(q), '\\'));
                    }
                    case "integer", "number" -> {
                        try {
                            Object n = ValueConverter.convert(q, ctx.attribute(name).getJavaType());
                            any.add(cb.equal(root.get(name), n));
                        } catch (RuntimeException ignored) {
                            // q is not a number - skip this field
                        }
                    }
                    default -> { }
                }
            }
            out.add(any.isEmpty() ? cb.disjunction() : cb.or(any.toArray(new Predicate[0])));
        }

        req.filters().forEach((name, raw) -> {
            if (raw == null || raw.isEmpty()) {
                return;
            }
            FieldMetadata f = ctx.field(name);
            if (f == null || f.collection() || f.fieldType().equals("object")) {
                throw new AdminBadRequestException("Cannot filter by '" + name + "'");
            }
            try {
                if (f.fieldType().equals("relationship")) {
                    EntityType<?> target = em.getMetamodel().entity(ctx.attribute(name).getJavaType());
                    if (!target.hasSingleIdAttribute()) {
                        throw new AdminBadRequestException("Cannot filter by '" + name + "'");
                    }
                    String idName = target.getId(target.getIdType().getJavaType()).getName();
                    Object id = ValueConverter.convert(raw, target.getIdType().getJavaType());
                    out.add(cb.equal(root.get(name).get(idName), id));
                } else {
                    Object value = ValueConverter.convert(raw, ctx.attribute(name).getJavaType());
                    out.add(cb.equal(root.get(name), value));
                }
            } catch (AdminBadRequestException e) {
                throw e;
            } catch (RuntimeException e) {
                throw new AdminBadRequestException("Invalid filter value for '" + name + "'");
            }
        });

        return out;
    }

    private List<Order> order(CriteriaBuilder cb, Root<Object> root, ModelContext ctx, ListRequest req) {
        String field = req.sort() == null || req.sort().isBlank() ? ctx.idField() : req.sort();
        boolean desc = req.sort() == null || req.sort().isBlank() || req.desc();

        FieldMetadata f = ctx.field(field);
        if (f == null || f.collection()
                || f.fieldType().equals("relationship") || f.fieldType().equals("object")) {
            throw new AdminBadRequestException("Cannot sort by '" + field + "'");
        }
        List<Order> orders = new ArrayList<>();
        orders.add(desc ? cb.desc(root.get(field)) : cb.asc(root.get(field)));
        if (!field.equals(ctx.idField())) {
            orders.add(cb.asc(root.get(ctx.idField()))); // stable paging
        }
        return orders;
    }

    private String like(String q) {
        String escaped = q.toLowerCase()
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
