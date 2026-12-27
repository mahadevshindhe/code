package com.architect.orm.lab10;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

/**
 * The whole aggregate is one document. Lines are embedded because they live and die with the order.
 * The customer is another aggregate, so only its id and a copy of the name at order time are stored.
 *
 * @param channel added in schema version 2; documents written before that have no such field
 */
@Document("orders")
public record OrderDocument(
        @Id String id,
        @Version Long version,
        CustomerSnapshot customer,
        List<Line> lines,
        String channel) {

    public static final String DEFAULT_CHANNEL = "WEB";

    public record CustomerSnapshot(String customerId, String nameAtOrderTime) {
    }

    public record Line(String sku, int quantity, @Field(targetType = FieldType.DECIMAL128) BigDecimal unitPrice) {
    }

    /** Tolerant reader: old documents are upgraded in memory and rewritten when next saved. */
    public OrderDocument {
        channel = channel == null ? DEFAULT_CHANNEL : channel;
    }

    public OrderDocument withLine(Line line) {
        return new OrderDocument(id, version, customer,
                Stream.concat(lines.stream(), Stream.of(line)).toList(), channel);
    }
}
