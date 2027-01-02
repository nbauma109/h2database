package demo;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import org.hibernate.MappingException;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;
import org.hibernate.cfg.Configuration;
import org.hibernate.tool.schema.spi.SchemaManagementException;
import org.junit.jupiter.api.Test;

/**
 * Hibernate with its Oracle dialect on H2 in Oracle mode. Schema validation and
 * update read the existing sequences with "select * from all_sequences".
 */
class OracleSequenceTest {

    private final String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=Oracle;DB_CLOSE_DELAY=-1";

    @Test
    void validatesTheSchemaItCreated() {
        save("create");
        save("validate");
    }

    @Test
    void updateKeepsTheExistingSequence() {
        Long first = save("create");
        // fails on "create sequence" if the existing one is not found
        Long second = save("update");
        assertNotEquals(first, second);
    }

    @Test
    void validationReportsAMissingSequence() throws SQLException {
        save("create");
        execute("drop sequence item_seq");
        SchemaManagementException e = assertThrows(SchemaManagementException.class,
                () -> sessionFactory("validate").close());
        assertTrue(e.getMessage().contains("missing sequence"), e.getMessage());
    }

    @Test
    void startupReportsAWrongIncrement() throws SQLException {
        save("create");
        execute("alter sequence item_seq increment by 10");
        // the id generator already compares the increment during startup
        MappingException e = assertThrows(MappingException.class, () -> sessionFactory("validate").close());
        assertTrue(e.getCause().getMessage().contains("increment size"), e.getCause().getMessage());
    }

    private Long save(String schemaAction) {
        try (SessionFactory factory = sessionFactory(schemaAction); Session session = factory.openSession()) {
            Transaction transaction = session.beginTransaction();
            Item item = new Item(schemaAction);
            session.persist(item);
            transaction.commit();
            return item.getId();
        }
    }

    private SessionFactory sessionFactory(String schemaAction) {
        return new Configuration() //
                .addAnnotatedClass(Item.class) //
                .setProperty("hibernate.connection.url", url) //
                .setProperty("hibernate.connection.username", "sa") //
                .setProperty("hibernate.connection.password", "") //
                .setProperty("hibernate.dialect", "org.hibernate.dialect.Oracle12cDialect") //
                .setProperty("hibernate.hbm2ddl.auto", schemaAction) //
                // not for "create", which first drops objects that do not exist yet
                .setProperty("hibernate.hbm2ddl.halt_on_error", Boolean.toString("update".equals(schemaAction))) //
                .buildSessionFactory();
    }

    private void execute(String sql) throws SQLException {
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
                Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
