package com.architect.orm.lab10;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.mongodb.repository.Aggregation;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.data.mongodb.repository.Update;

public interface OrderRepository extends MongoRepository<OrderDocument, String> {

    record SkuRevenue(String sku, BigDecimal revenue) {
    }

    /** Atomic on the server: no read, so no lost update. It must bump the version itself. */
    @Query("{ '_id': ?0 }")
    @Update("{ '$push': { 'lines': ?1 }, '$inc': { 'version': 1 } }")
    long pushLine(String orderId, OrderDocument.Line line);

    /** The document equivalent of JOIN + GROUP BY over order lines. */
    @Aggregation({
            "{ '$unwind': '$lines' }",
            "{ '$group': { '_id': '$lines.sku', 'revenue': { '$sum': { '$multiply': ['$lines.quantity', '$lines.unitPrice'] } } } }",
            "{ '$project': { '_id': 0, 'sku': '$_id', 'revenue': 1 } }",
            "{ '$sort': { 'revenue': -1 } }"
    })
    List<SkuRevenue> revenueBySku();
}
