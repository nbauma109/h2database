/*
 * Copyright 2004-2026 H2 Group. Multiple-Licensed under the MPL 2.0,
 * and the EPL 1.0 (https://h2database.com/html/license.html).
 * Initial Developer: H2 Group
 */
package org.h2.test.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Locale;

import org.h2.api.ErrorCode;
import org.h2.test.TestBase;
import org.h2.test.TestDb;
import org.h2.tools.SimpleResultSet;

/**
 * Test Oracle compatibility mode.
 */
public class TestCompatibilityOracle extends TestDb {

    /**
     * Run just this test.
     *
     * @param s ignored
     */
    public static void main(String... s) throws Exception {
        TestBase test = TestBase.createCaller().init();
        test.testFromMain();
    }

    @Override
    public void test() throws Exception {
        testNotNullSyntax();
        testTreatEmptyStringsAsNull();
        testDecimalScale();
        testPoundSymbolInColumnName();
        testToDate();
        testSpecialTypes();
        testDate();
        testSequenceNextval();
        testVarchar();
        testAllSequences();
        testAllSequencesQualifiedColumns();
        testNumberTypeName();
        deleteDb("oracle");
    }

    private void testAllSequences() throws SQLException {
        deleteDb("oracle");
        Connection conn = getConnection("oracle;MODE=Oracle");
        Statement stat = conn.createStatement();
        stat.execute("create sequence seq_a start with 5 increment by 50 minvalue 1 maxvalue 1000 nocache");
        stat.execute("create schema other");
        stat.execute("create sequence other.seq_b cycle");
        stat.execute("create table t(id int generated always as identity)");
        String query = "select sequence_owner, sequence_name, min_value, max_value, increment_by, "
                + "cycle_flag, last_number from all_sequences order by sequence_name";
        ResultSet rs = stat.executeQuery(query);
        assertTrue(rs.next());
        assertEquals("PUBLIC", rs.getString("sequence_owner"));
        assertEquals("SEQ_A", rs.getString("sequence_name"));
        assertEquals(1, rs.getBigDecimal("min_value").intValueExact());
        assertEquals(1000, rs.getBigDecimal("max_value").intValueExact());
        assertEquals(50, rs.getBigDecimal("increment_by").intValueExact());
        assertEquals("N", rs.getString("cycle_flag"));
        assertEquals(5, rs.getLong("last_number"));
        assertTrue(rs.next());
        assertEquals("OTHER", rs.getString("sequence_owner"));
        assertEquals("SEQ_B", rs.getString("sequence_name"));
        assertEquals("Y", rs.getString("cycle_flag"));
        assertFalse(rs.next());
        assertSingleValue(stat, "select count(*) from sys.all_sequences where sequence_owner = 'OTHER'", 1);

        // cached and not cached sequences
        stat.execute("create sequence seq_c cache 20");
        stat.executeQuery("select seq_c.nextval from dual").next();
        assertSingleValue(stat, "select cache_size from all_sequences where sequence_name = 'SEQ_C'", 20);
        assertSingleValue(stat, "select last_number from all_sequences where sequence_name = 'SEQ_C'", 21);
        assertSingleValue(stat, "select cache_size from all_sequences where sequence_name = 'SEQ_A'", 0);
        stat.execute("drop sequence seq_c");

        // stored view
        stat.execute("create view v as select sequence_name from all_sequences");
        if (!config.memory) {
            conn.close();
            conn = getConnection("oracle;MODE=Oracle");
            stat = conn.createStatement();
        }
        assertSingleValue(stat, "select count(*) from v", 2);

        // available to users without rights
        stat.execute("create user test password 'test'");
        try (Connection userConn = getConnection("oracle;MODE=Oracle", "TEST", getPassword("test"))) {
            assertSingleValue(userConn.createStatement(), "select count(*) from all_sequences", 2);
        }
        stat.execute("drop user test");

        // user objects take precedence
        stat.execute("create table all_sequences(x int)");
        assertFalse(stat.executeQuery("select * from all_sequences").next());
        assertSingleValue(stat, "select count(*) from sys.all_sequences", 2);
        assertSingleValue(stat, "select count(*) from v", 2);
        stat.execute("drop table all_sequences");

        // not available in other modes
        stat.execute("set mode regular");
        assertThrows(ErrorCode.TABLE_OR_VIEW_NOT_FOUND_1, stat).executeQuery("select * from all_sequences");
        assertSingleValue(stat, "select count(*) from sys.all_sequences", 2);
        conn.close();

        // stored views survive reopening when the mode is set with SET MODE
        if (!config.memory) {
            deleteDb("oracle");
            conn = getConnection("oracle");
            stat = conn.createStatement();
            stat.execute("set mode oracle");
            stat.execute("create sequence s");
            stat.execute("create view v as select sequence_name from all_sequences");
            stat.execute("create view w as table all_sequences");
            conn.close();
            conn = getConnection("oracle");
            stat = conn.createStatement();
            assertSingleValue(stat, "select count(*) from v", 1);
            assertSingleValue(stat, "select count(*) from w", 1);
            conn.close();
        }
    }

    private void testAllSequencesQualifiedColumns() throws SQLException {
        for (String url : new String[] { "oracle;MODE=Oracle", "oracle;MODE=Oracle;DATABASE_TO_LOWER=TRUE" }) {
            deleteDb("oracle");
            Connection conn = getConnection(url);
            Statement stat = conn.createStatement();
            stat.execute("create sequence s");
            String query = "select count(all_sequences.sequence_name) from all_sequences";
            assertSingleValue(stat, query, 1);
            assertSingleValue(stat, "select count(ALL_SEQUENCES.SEQUENCE_NAME) from SYS.ALL_SEQUENCES", 1);
            stat.execute("create view v as " + query.replace(" from ", " c from "));
            if (!config.memory) {
                conn.close();
                conn = getConnection(url);
                stat = conn.createStatement();
            }
            assertSingleValue(stat, "select * from v", 1);
            assertSingleValue(stat, "select count(sys.all_sequences.sequence_name) from sys.all_sequences", 1);
            assertSingleValue(stat, "select count(sys.all_sequences.sequence_name) from all_sequences", 1);
            assertTrue(stat.executeQuery("select sys.all_sequences.* from sys.all_sequences").next());
            stat.execute("create view w as select sys.all_sequences.* from sys.all_sequences");
            if (!config.memory) {
                conn.close();
                conn = getConnection(url);
                stat = conn.createStatement();
            }
            assertTrue(stat.executeQuery("select * from w").next());
            assertTrue(stat.executeQuery("table sys.all_sequences").next());
            stat.execute("create view x as table all_sequences");
            assertTrue(stat.executeQuery("select * from x").next());
            conn.close();
        }
    }

    private void testNumberTypeName() throws SQLException {
        testNumberTypeName("oracle;MODE=Oracle");
        testNumberTypeName("oracle;MODE=Oracle;OLD_INFORMATION_SCHEMA=TRUE");

        // lower case metadata
        deleteDb("oracle");
        try (Connection conn = getConnection(
                "oracle;MODE=Oracle;OLD_INFORMATION_SCHEMA=TRUE;DATABASE_TO_LOWER=TRUE")) {
            conn.createStatement().execute("create table t(a number(19, 0), b decimal(10, 2))");
            ResultSet rs = conn.getMetaData().getColumns(null, null, "t", null);
            assertTrue(rs.next());
            assertEquals("NUMBER", rs.getString("TYPE_NAME"));
            assertTrue(rs.next());
            assertEquals("NUMBER", rs.getString("TYPE_NAME"));
        }
    }

    private void testNumberTypeName(String url) throws SQLException {
        deleteDb("oracle");
        Connection conn = getConnection(url);
        Statement stat = conn.createStatement();
        stat.execute("create table t(a number(19, 0), b decimal(10, 2), c int, d varchar2(10))");
        assertColumnTypeNames(conn, "NUMBER", "NUMBER", "INTEGER", "CHARACTER VARYING");
        stat.execute("set mode regular");
        assertColumnTypeNames(conn, "NUMERIC", "DECIMAL", "INTEGER", "CHARACTER VARYING");
        conn.close();
    }

    private void assertColumnTypeNames(Connection conn, String... typeNames) throws SQLException {
        ResultSet rs = conn.getMetaData().getColumns(null, null, "T", null);
        for (String typeName : typeNames) {
            assertTrue(rs.next());
            assertEquals(typeName, rs.getString("TYPE_NAME"));
        }
        assertFalse(rs.next());
    }

    private void testNotNullSyntax() throws SQLException {
        deleteDb("oracle");
        Connection conn = getConnection("oracle;MODE=Oracle");
        Statement stat = conn.createStatement();
        // Some other variation (oracle syntax)
        stat.execute("create table T (C int not null enable)");
        stat.execute("insert into T values(1)");
        stat.execute("drop table T");
        stat.execute("create table T (C int not null enable validate)");
        stat.execute("insert into T values(1)");
        stat.execute("drop table T");
        // can set NULL
        // can set NULL even with 'not null syntax' (oracle)
        stat.execute("create table T (C int not null disable)");
        stat.execute("insert into T values(null)");
        stat.execute("drop table T");
        // can set NULL even with 'not null syntax' (oracle)
        stat.execute("create table T (C int not null enable novalidate)");
        stat.execute("insert into T values(null)");
        stat.execute("drop table T");

        // Some other variation with oracle syntax
        stat.execute("create table T (C int not null)");
        stat.execute("insert into T values(1)");
        stat.execute("alter table T modify C not null");
        stat.execute("insert into T values(1)");
        stat.execute("alter table T modify C not null enable");
        stat.execute("insert into T values(1)");
        stat.execute("alter table T modify C not null enable validate");
        stat.execute("insert into T values(1)");
        stat.execute("drop table T");
        // can set NULL
        stat.execute("create table T (C int null)");
        stat.execute("insert into T values(null)");
        stat.execute("alter table T modify C null enable");
        stat.execute("alter table T modify C null enable validate");
        stat.execute("insert into T values(null)");
        // can set NULL even with 'not null syntax' (oracle)
        stat.execute("alter table T modify C not null disable");
        stat.execute("insert into T values(null)");
        // can set NULL even with 'not null syntax' (oracle)
        stat.execute("alter table T modify C not null enable novalidate");
        stat.execute("insert into T values(null)");
        stat.execute("drop table T");

        conn.close();
    }

    private void testSpecialTypes() throws SQLException {
        // Test VARCHAR, VARCHAR2 with CHAR and BYTE
        deleteDb("oracle");
        Connection conn = getConnection("oracle;MODE=Oracle");
        Statement stat = conn.createStatement();
        stat.execute("create table T (ID NUMBER)");
        stat.execute("alter table T add A_1 VARCHAR(1)");
        stat.execute("alter table T add A_2 VARCHAR2(1)");
        stat.execute("alter table T add B_1 VARCHAR(1 byte)"); // with BYTE
        stat.execute("alter table T add B_2 VARCHAR2(1 byte)");
        stat.execute("alter table T add C_1 VARCHAR(1 char)"); // with CHAR
        stat.execute("alter table T add C_2 VARCHAR2(1 char)");
        stat.execute("alter table T add B_255 VARCHAR(255 byte)");
        stat.execute("alter table T add C_255 VARCHAR(255 char)");
        stat.execute("drop table T");
        conn.close();
    }

    private void testTreatEmptyStringsAsNull() throws SQLException {
        deleteDb("oracle");
        Connection conn = getConnection("oracle;MODE=Oracle");
        Statement stat = conn.createStatement();
        stat.execute("CREATE TABLE A (ID NUMBER, X VARCHAR2(1))");
        stat.execute("INSERT INTO A VALUES (1, 'a')");
        stat.execute("INSERT INTO A VALUES (2, '')");
        stat.execute("INSERT INTO A VALUES (3, ' ')");
        assertResult("3", stat, "SELECT COUNT(*) FROM A");
        assertResult("1", stat, "SELECT COUNT(*) FROM A WHERE X IS NULL");
        assertResult("2", stat, "SELECT COUNT(*) FROM A WHERE TRIM(X) IS NULL");
        assertResult("0", stat, "SELECT COUNT(*) FROM A WHERE X = ''");
        assertResult(new Object[][] { { 1, "a" }, { 2, null }, { 3, " " } },
                stat, "SELECT * FROM A");
        assertResult(new Object[][] { { 1, "a" }, { 2, null }, { 3, null } },
                stat, "SELECT ID, TRIM(X) FROM A");

        stat.execute("CREATE TABLE B (ID NUMBER, X NUMBER)");
        stat.execute("INSERT INTO B VALUES (1, '5')");
        stat.execute("INSERT INTO B VALUES (2, '')");
        assertResult("2", stat, "SELECT COUNT(*) FROM B");
        assertResult("1", stat, "SELECT COUNT(*) FROM B WHERE X IS NULL");
        assertResult("0", stat, "SELECT COUNT(*) FROM B WHERE X = ''");
        assertResult(new Object[][] { { 1, 5 }, { 2, null } },
                stat, "SELECT * FROM B");

        stat.execute("CREATE TABLE C (ID NUMBER, X TIMESTAMP)");
        stat.execute("INSERT INTO C VALUES (1, '1979-11-12')");
        stat.execute("INSERT INTO C VALUES (2, '')");
        assertResult("2", stat, "SELECT COUNT(*) FROM C");
        assertResult("1", stat, "SELECT COUNT(*) FROM C WHERE X IS NULL");
        assertResult("0", stat, "SELECT COUNT(*) FROM C WHERE X = ''");
        assertResult(new Object[][] { { 1, "1979-11-12 00:00:00.0" }, { 2, null } },
                stat, "SELECT * FROM C");

        stat.execute("CREATE TABLE D (ID NUMBER, X VARCHAR2(1))");
        stat.execute("INSERT INTO D VALUES (1, 'a')");
        stat.execute("SET @FOO = ''");
        stat.execute("INSERT INTO D VALUES (2, @FOO)");
        assertResult("2", stat, "SELECT COUNT(*) FROM D");
        assertResult("1", stat, "SELECT COUNT(*) FROM D WHERE X IS NULL");
        assertResult("0", stat, "SELECT COUNT(*) FROM D WHERE X = ''");
        assertResult(new Object[][] { { 1, "a" }, { 2, null } },
                stat, "SELECT * FROM D");

        stat.execute("CREATE TABLE E (ID NUMBER, X RAW(1))");
        stat.execute("INSERT INTO E VALUES (1, HEXTORAW('0A'))");
        stat.execute("INSERT INTO E VALUES (2, '')");
        assertResult("2", stat, "SELECT COUNT(*) FROM E");
        assertResult("1", stat, "SELECT COUNT(*) FROM E WHERE X IS NULL");
        assertResult("0", stat, "SELECT COUNT(*) FROM E WHERE X = ''");
        assertResult(new Object[][] { { 1, new byte[] { 10 } }, { 2, null } },
                stat, "SELECT * FROM E");

        stat.execute("CREATE TABLE F (ID NUMBER, X VARCHAR2(1))");
        stat.execute("INSERT INTO F VALUES (1, 'a')");
        PreparedStatement prep = conn.prepareStatement(
                "INSERT INTO F VALUES (2, ?)");
        prep.setString(1, "");
        prep.execute();
        assertResult("2", stat, "SELECT COUNT(*) FROM F");
        assertResult("1", stat, "SELECT COUNT(*) FROM F WHERE X IS NULL");
        assertResult("0", stat, "SELECT COUNT(*) FROM F WHERE X = ''");
        assertResult(new Object[][]{{1, "a"}, {2, null}}, stat, "SELECT * FROM F");

        conn.close();
    }

    private void testDecimalScale() throws SQLException {
        deleteDb("oracle");
        Connection conn = getConnection("oracle;MODE=Oracle");
        Statement stat = conn.createStatement();

        stat.execute("CREATE TABLE A (ID NUMBER, X DECIMAL(9,5))");
        stat.execute("INSERT INTO A VALUES (1, 2)");
        stat.execute("INSERT INTO A VALUES (2, 4.3)");
        stat.execute("INSERT INTO A VALUES (3, '6.78')");
        assertResult("3", stat, "SELECT COUNT(*) FROM A");
        assertResult(new Object[][] { { 1, 2 }, { 2, 4.3 }, { 3, 6.78 } },
                stat, "SELECT * FROM A");

        conn.close();
    }

    /**
     * Test the # in a column name for oracle compatibility
     */
    private void testPoundSymbolInColumnName() throws SQLException {
        deleteDb("oracle");
        Connection conn = getConnection("oracle;MODE=Oracle");
        Statement stat = conn.createStatement();

        stat.execute(
                "CREATE TABLE TEST(ID INT PRIMARY KEY, U##NAME VARCHAR(255))");
        stat.execute(
                "INSERT INTO TEST VALUES(1, 'Hello'), (2, 'HelloWorld'), (3, 'HelloWorldWorld')");

        assertResult("1", stat, "SELECT ID FROM TEST where U##NAME ='Hello'");

        conn.close();
    }

    private void testToDate() throws SQLException {
        if (config.ci || Locale.getDefault() != Locale.ENGLISH) {
            return;
        }
        deleteDb("oracle");
        Connection conn = getConnection("oracle;MODE=Oracle");
        Statement stat = conn.createStatement();

        stat.execute("CREATE TABLE DATE_TABLE (ID NUMBER PRIMARY KEY, TEST_VAL TIMESTAMP)");
        stat.execute("INSERT INTO DATE_TABLE VALUES (1, " +
                "to_date('31-DEC-9999 23:59:59','DD-MON-RRRR HH24:MI:SS'))");
        stat.execute("INSERT INTO DATE_TABLE VALUES (2, " +
                "to_date('01-JAN-0001 00:00:00','DD-MON-RRRR HH24:MI:SS'))");

        assertResultDate("9999-12-31T23:59:59", stat,
                "SELECT TEST_VAL FROM DATE_TABLE WHERE ID=1");
        assertResultDate("0001-01-01T00:00:00", stat,
                "SELECT TEST_VAL FROM DATE_TABLE WHERE ID=2");

        conn.close();
    }

    private void testDate() throws SQLException {
        deleteDb("oracle");
        Connection conn = getConnection("oracle;MODE=Oracle");
        Statement stat = conn.createStatement();

        Timestamp t1 = Timestamp.valueOf("2011-02-03 12:11:10");
        Timestamp t2 = Timestamp.valueOf("1999-10-15 13:14:15");
        Timestamp t3 = Timestamp.valueOf("2030-11-22 11:22:33");
        Timestamp t4 = Timestamp.valueOf("2018-01-10 22:10:01");

        stat.execute("CREATE TABLE TEST (ID INT PRIMARY KEY, D DATE)");
        stat.executeUpdate("INSERT INTO TEST VALUES(1, TIMESTAMP '2011-02-03 12:11:10.1')");
        stat.executeUpdate("INSERT INTO TEST VALUES(2, CAST ('1999-10-15 13:14:15.1' AS DATE))");
        stat.executeUpdate("INSERT INTO TEST VALUES(3, '2030-11-22 11:22:33.1')");
        PreparedStatement ps = conn.prepareStatement("INSERT INTO TEST VALUES (?, ?)");
        ps.setInt(1, 4);
        ps.setTimestamp(2, Timestamp.valueOf("2018-01-10 22:10:01.1"));
        ps.executeUpdate();
        ResultSet rs = stat.executeQuery("SELECT D FROM TEST ORDER BY ID");
        rs.next();
        assertEquals(t1, rs.getTimestamp(1));
        rs.next();
        assertEquals(t2, rs.getTimestamp(1));
        rs.next();
        assertEquals(t3, rs.getTimestamp(1));
        rs.next();
        assertEquals(t4, rs.getTimestamp(1));
        assertFalse(rs.next());

        conn.close();
    }

    private void testSequenceNextval() throws SQLException {
        // Test NEXTVAL without Oracle MODE should return BIGINT
        checkSequenceTypeWithMode("REGULAR", Types.BIGINT, false);
        // Test NEXTVAL with Oracle MODE should return DECIMAL
        checkSequenceTypeWithMode("Oracle", Types.NUMERIC, true);
    }

    private void checkSequenceTypeWithMode(String mode, int expectedType, boolean usePseudoColumn)
            throws SQLException {
        deleteDb("oracle");
        Connection conn = getConnection("oracle;MODE=" + mode);
        Statement stat = conn.createStatement();

        stat.execute("CREATE SEQUENCE seq");
        ResultSet rs = stat.executeQuery(
                usePseudoColumn ? "SELECT seq.NEXTVAL FROM DUAL" : "VALUES NEXT VALUE FOR seq");
        // Check type:
        assertEquals(rs.getMetaData().getColumnType(1), expectedType);
        conn.close();
    }

    private void testVarchar() throws SQLException {
        deleteDb("oracle");
        Connection conn = getConnection("oracle;MODE=Oracle");
        Statement stat = conn.createStatement();
        stat.execute("CREATE TABLE TEST(ID INT PRIMARY KEY, V VARCHAR) AS VALUES (1, 'a')");
        PreparedStatement prep = conn.prepareStatement("UPDATE TEST SET V = ? WHERE ID = ?");
        prep.setInt(2, 1);
        prep.setString(1, "");
        prep.executeUpdate();
        ResultSet rs = stat.executeQuery("SELECT V FROM TEST");
        assertTrue(rs.next());
        assertNull(rs.getString(1));
        assertFalse(rs.next());
        prep.setNString(1, "");
        prep.executeUpdate();
        Statement stat2 = conn.createStatement(ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_UPDATABLE);
        rs = stat2.executeQuery("SELECT ID, V FROM TEST");
        assertTrue(rs.next());
        assertNull(rs.getString(2));
        rs.updateString(2, "");
        rs.updateRow();
        assertFalse(rs.next());
        rs = stat2.executeQuery("SELECT ID, V FROM TEST");
        assertTrue(rs.next());
        assertNull(rs.getString(2));
        rs.updateString("V", "");
        rs.updateRow();
        assertFalse(rs.next());
        rs = stat2.executeQuery("SELECT ID, V FROM TEST");
        assertTrue(rs.next());
        assertNull(rs.getString(2));
        rs.updateNString(2, "");
        rs.updateRow();
        assertFalse(rs.next());
        rs = stat2.executeQuery("SELECT ID, V FROM TEST");
        assertTrue(rs.next());
        assertNull(rs.getString(2));
        rs.updateNString("V", "");
        rs.updateRow();
        assertFalse(rs.next());
        rs = stat2.executeQuery("SELECT ID, V FROM TEST");
        assertTrue(rs.next());
        assertNull(rs.getString(2));
        rs.updateObject(2, "");
        rs.updateRow();
        assertFalse(rs.next());
        rs = stat2.executeQuery("SELECT ID, V FROM TEST");
        assertTrue(rs.next());
        assertNull(rs.getString(2));
        rs.updateObject("V", "");
        rs.updateRow();
        assertFalse(rs.next());
        rs = stat.executeQuery("SELECT V FROM TEST");
        assertTrue(rs.next());
        assertNull(rs.getString(1));
        assertFalse(rs.next());
        conn.close();
    }

    private void assertResultDate(String expected, Statement stat, String sql)
            throws SQLException {
        ResultSet rs = stat.executeQuery(sql);
        if (rs.next()) {
            assertEquals(LocalDateTime.parse(expected), rs.getObject(1, LocalDateTime.class));
        } else {
            assertEquals(expected, null);
        }
    }

    private void assertResult(Object[][] expectedRowsOfValues, Statement stat,
            String sql) throws SQLException {
        assertResult(newSimpleResultSet(expectedRowsOfValues), stat, sql);
    }

    private void assertResult(ResultSet expected, Statement stat, String sql)
            throws SQLException {
        ResultSet actual = stat.executeQuery(sql);
        int expectedColumnCount = expected.getMetaData().getColumnCount();
        assertEquals(expectedColumnCount, actual.getMetaData().getColumnCount());
        while (true) {
            boolean expectedNext = expected.next();
            boolean actualNext = actual.next();
            if (!expectedNext && !actualNext) {
                return;
            }
            if (expectedNext != actualNext) {
                fail("number of rows in actual and expected results sets does not match");
            }
            for (int i = 0; i < expectedColumnCount; i++) {
                String expectedString = columnResultToString(expected.getObject(i + 1));
                String actualString = columnResultToString(actual.getObject(i + 1));
                assertEquals(expectedString, actualString);
            }
        }
    }

    private static String columnResultToString(Object object) {
        if (object == null) {
            return null;
        }
        if (object instanceof Object[]) {
            return Arrays.deepToString((Object[]) object);
        }
        if (object instanceof byte[]) {
            return Arrays.toString((byte[]) object);
        }
        return object.toString();
    }

    private static SimpleResultSet newSimpleResultSet(Object[][] rowsOfValues) {
        SimpleResultSet result = new SimpleResultSet();
        for (int i = 0; i < rowsOfValues[0].length; i++) {
            result.addColumn(i + "", Types.JAVA_OBJECT, 0, 0);
        }
        for (int i = 0; i < rowsOfValues.length; i++) {
            result.addRow(rowsOfValues[i]);
        }
        return result;
    }

}
