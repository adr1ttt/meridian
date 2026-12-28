package dev.meridian.product;

public record ProductQuery(String search, String category, Boolean featured, Sort sort, int page, int size) {

    public enum Sort {
        NEWEST("created_at DESC"),
        PRICE_ASC("price_cents"),
        PRICE_DESC("price_cents DESC"),
        NAME("name");

        private final String sql;

        Sort(String sql) {
            this.sql = sql;
        }

        String sql() {
            return sql;
        }
    }
}
