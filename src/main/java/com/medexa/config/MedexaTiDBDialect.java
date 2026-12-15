package com.medexa.config;

import org.hibernate.dialect.MySQLDialect;
import org.hibernate.dialect.RowLockStrategy;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo;

/**
 * MySQL-compatible Hibernate dialect for TiDB Cloud.
 * TiDB rejects MySQL 8 {@code FOR UPDATE OF <alias>} table-alias clauses
 * with SQLState 42S02. Returning {@link RowLockStrategy#NONE} emits plain
 * {@code FOR UPDATE}, which works on both TiDB and MySQL 8.
 */
public class MedexaTiDBDialect extends MySQLDialect {

    public MedexaTiDBDialect() {
        super();
    }

    public MedexaTiDBDialect(DialectResolutionInfo info) {
        super(info);
    }

    @Override
    public RowLockStrategy getWriteRowLockStrategy() {
        return RowLockStrategy.NONE;
    }

    @Override
    public RowLockStrategy getReadRowLockStrategy() {
        return RowLockStrategy.NONE;
    }
}
