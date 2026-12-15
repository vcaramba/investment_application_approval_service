package com.investment.approval.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "investment_applications")
public class InvestmentApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cost_center_id", nullable = false)
    private CostCenter costCenter;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, length = 120)
    private String requester;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ApplicationStatus status;

    @Column(name = "required_approvals", nullable = false)
    private int requiredApprovals;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected InvestmentApplication() {
    }

    public InvestmentApplication(
            CostCenter costCenter,
            String title,
            String description,
            BigDecimal amount,
            String currency,
            String requester,
            int requiredApprovals
    ) {
        this.costCenter = costCenter;
        this.title = title;
        this.description = description;
        this.amount = amount;
        this.currency = currency;
        this.requester = requester;
        this.requiredApprovals = requiredApprovals;
        this.status = ApplicationStatus.PENDING;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public CostCenter getCostCenter() {
        return costCenter;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getRequester() {
        return requester;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public int getRequiredApprovals() {
        return requiredApprovals;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public boolean isPending() {
        return status == ApplicationStatus.PENDING;
    }

    public void approve() {
        ensurePending();
        status = ApplicationStatus.APPROVED;
    }

    public void reject() {
        ensurePending();
        status = ApplicationStatus.REJECTED;
    }

    private void ensurePending() {
        if (!isPending()) {
            throw new IllegalStateException(
                "Application has already reached a final status"
            );
        }
    }
}