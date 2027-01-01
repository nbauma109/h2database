package demo;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.SequenceGenerator;

@Entity(name = "Item")
public class Item {

    @Id
    // H2 reports this column as NUMERIC, while schema validation with the Oracle
    // dialect expects NUMBER for a Long, as a real Oracle database reports
    @Column(columnDefinition = "numeric(19,0)")
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "item")
    @SequenceGenerator(name = "item", sequenceName = "item_seq", allocationSize = 50)
    private Long id;

    private String name;

    protected Item() {
    }

    public Item(String name) {
        this.name = name;
    }

    public Long getId() {
        return id;
    }
}
