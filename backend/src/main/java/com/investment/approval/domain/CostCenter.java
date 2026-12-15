package com.investment.approval.domain;

import jakarta.persistence.*;

@Entity
@Table(
    name = "cost_centers",
    uniqueConstraints = @UniqueConstraint(
        columnNames = {"category_id", "name"}
    )
)
public class CostCenter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false, length = 120)
    private String name;

    protected CostCenter() {
    }

    public CostCenter(Category category, String name) {
        this.category = category;
        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public Category getCategory() {
        return category;
    }

    public String getName() {
        return name;
    }
}