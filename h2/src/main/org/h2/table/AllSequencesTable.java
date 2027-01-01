/*
 * Copyright 2004-2026 H2 Group. Multiple-Licensed under the MPL 2.0,
 * and the EPL 1.0 (https://h2database.com/html/license.html).
 * Initial Developer: H2 Group
 */
package org.h2.table;

import org.h2.engine.Database;
import org.h2.engine.SessionLocal;
import org.h2.result.ResultInterface;
import org.h2.result.SimpleResult;
import org.h2.schema.Schema;
import org.h2.schema.Sequence;
import org.h2.value.TypeInfo;
import org.h2.value.Value;
import org.h2.value.ValueBigint;
import org.h2.value.ValueNumeric;
import org.h2.value.ValueVarchar;

/**
 * The implicit Oracle ALL_SEQUENCES view. It is available in Oracle
 * compatibility mode and is used, for example, by Hibernate ORM.
 */
public class AllSequencesTable extends VirtualConstructedTable {

    /**
     * The name of the view.
     */
    public static final String NAME = "ALL_SEQUENCES";

    /**
     * Create a new instance of the view.
     *
     * @param database
     *            the database
     */
    public AllSequencesTable(Database database) {
        super(database.getMainSchema(), 0, database.sysIdentifier(NAME));
        setColumns(new Column[] { //
                column(database, "SEQUENCE_OWNER", TypeInfo.TYPE_VARCHAR), //
                column(database, "SEQUENCE_NAME", TypeInfo.TYPE_VARCHAR), //
                column(database, "MIN_VALUE", TypeInfo.TYPE_NUMERIC_BIGINT), //
                column(database, "MAX_VALUE", TypeInfo.TYPE_NUMERIC_BIGINT), //
                column(database, "INCREMENT_BY", TypeInfo.TYPE_NUMERIC_BIGINT), //
                column(database, "CYCLE_FLAG", TypeInfo.TYPE_VARCHAR), //
                column(database, "ORDER_FLAG", TypeInfo.TYPE_VARCHAR), //
                column(database, "CACHE_SIZE", TypeInfo.TYPE_NUMERIC_BIGINT), //
                column(database, "LAST_NUMBER", TypeInfo.TYPE_NUMERIC_BIGINT), //
        });
    }

    private static Column column(Database database, String name, TypeInfo type) {
        return new Column(database.sysIdentifier(name), type);
    }

    @Override
    public ResultInterface getResult(SessionLocal session) {
        SimpleResult result = new SimpleResult();
        for (Column c : columns) {
            result.addColumn(c.getName(), c.getType());
        }
        for (Schema schema : session.getDatabase().getAllSchemas()) {
            for (Sequence sequence : schema.getAllSequences()) {
                // identity columns are hidden, as in INFORMATION_SCHEMA
                if (sequence.getBelongsToTable()) {
                    continue;
                }
                // ALTER SEQUENCE changes several properties at once
                synchronized (sequence) {
                    // null if dropped concurrently, DROP takes no monitor
                    String owner = schema.getName(), name = sequence.getName();
                    if (owner == null || name == null) {
                        continue;
                    }
                    result.addRow(new Value[] { //
                            ValueVarchar.get(owner, session), //
                            ValueVarchar.get(name, session), //
                            number(sequence.getMinValue()), //
                            number(sequence.getMaxValue()), //
                            number(sequence.getIncrement()), //
                            ValueVarchar.get(sequence.getCycle().isCycle() ? "Y" : "N", session), //
                            ValueVarchar.get("N", session), //
                            // H2 uses 1 for NOCACHE, Oracle shows 0
                            number(sequence.getCacheSize() > 1 ? sequence.getCacheSize() : 0), //
                            // the reserved high-water mark, like in Oracle
                            number(sequence.getPersistedValue()), //
                    });
                }
            }
        }
        return result;
    }

    private static Value number(long value) {
        return ValueNumeric.get(ValueBigint.get(value).getBigDecimal());
    }

    @Override
    public StringBuilder getSQL(StringBuilder builder, int sqlFlags) {
        // Qualified, so that views are not captured by a user object
        return builder.append("SYS.").append(NAME);
    }

    @Override
    public boolean canGetRowCount(SessionLocal session) {
        return false;
    }

    @Override
    public long getRowCount(SessionLocal session) {
        return getRowCountApproximation(session);
    }

    @Override
    public long getRowCountApproximation(SessionLocal session) {
        return database.getSettings().estimatedFunctionTableRows;
    }

    @Override
    public TableType getTableType() {
        return TableType.SYSTEM_TABLE;
    }

    @Override
    public boolean isDeterministic() {
        return false;
    }

}
