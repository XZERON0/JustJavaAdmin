package com.reightvoid.jja.data;

import java.util.List;
import java.util.Map;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.reightvoid.jja.core.ModelContext;
import com.reightvoid.jja.dto.ListRequest;
import com.reightvoid.jja.dto.OptionDto;
import com.reightvoid.jja.dto.PageResponse;

/**
 * Facade used by the controller: runs everything in a transaction and
 * returns JSON-ready maps.
 */
public class EntityDataService {

    private final EntityQueryService queries;
    private final EntityMutationService mutations;
    private final RecordMapper mapper;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;

    public EntityDataService(
            EntityQueryService queries,
            EntityMutationService mutations,
            RecordMapper mapper,
            PlatformTransactionManager txManager) {
        this.queries = queries;
        this.mutations = mutations;
        this.mapper = mapper;
        this.readTx = new TransactionTemplate(txManager);
        this.readTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(txManager);
    }

    public PageResponse<Map<String, Object>> list(ModelContext ctx, ListRequest req) {
        return readTx.execute(status -> {
            EntityQueryService.QueryResult result = queries.list(ctx, req);
            List<Map<String, Object>> rows = result.content().stream()
                    .map(e -> mapper.toRecord(ctx, e, false))
                    .toList();
            int totalPages = (int) Math.ceil(result.total() / (double) req.size());
            return new PageResponse<>(rows, req.page(), req.size(), result.total(), totalPages);
        });
    }

    public Map<String, Object> get(ModelContext ctx, String id) {
        return readTx.execute(status -> mapper.toRecord(ctx, queries.find(ctx, id), true));
    }

    public Map<String, Object> create(ModelContext ctx, Map<String, Object> body) {
        return writeTx.execute(status -> mapper.toRecord(ctx, mutations.create(ctx, body), true));
    }

    public Map<String, Object> update(ModelContext ctx, String id, Map<String, Object> body) {
        return writeTx.execute(status -> mapper.toRecord(ctx, mutations.update(ctx, id, body), true));
    }

    public void delete(ModelContext ctx, String id) {
        writeTx.executeWithoutResult(status -> mutations.delete(ctx, id));
    }

    public List<OptionDto> options(ModelContext ctx, String q, int limit) {
        return readTx.execute(status -> queries.options(ctx, q, limit).stream()
                .map(this::toOption)
                .toList());
    }

    private OptionDto toOption(Object entity) {
        Map<String, Object> ref = mapper.reference(entity);
        return new OptionDto(ref.get("id"), (String) ref.get("label"));
    }
}
