package demo;

import java.math.BigDecimal;

import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.SequenceGenerator;

@Entity(name = "Item")
public class Item {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "item")
    @SequenceGenerator(name = "item", sequenceName = "item_seq", allocationSize = 50)
    private Long id;

    private String name;

    // the Oracle dialect maps all of these to NUMBER
    private Integer quantity;

    private Short rating;

    private Byte level;

    private Boolean active;

    private BigDecimal price;

    protected Item() {
    }

    public Item(String name) {
        this.name = name;
    }

    public Long getId() {
        return id;
    }
}
