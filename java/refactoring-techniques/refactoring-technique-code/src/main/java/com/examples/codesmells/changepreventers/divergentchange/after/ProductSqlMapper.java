package com.examples.codesmells.changepreventers.divergentchange.after;

/** Extract Class: persistence lives here and changes only when the table changes. */
public class ProductSqlMapper {
    public static final String INSERT = "INSERT INTO product (name, category, price) VALUES (?, ?, ?)";

    public Object[] insertParams(Product p) {
        return new Object[] {p.name(), p.category(), p.price()};
    }
}
