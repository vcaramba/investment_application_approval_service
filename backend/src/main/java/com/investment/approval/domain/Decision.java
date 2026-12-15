package com.investment.approval.domain;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(
    name = "decisions",
    uniqueConstraints = @UniqueConstraint(
        columnNames = {"application_id", "approver"}
    )
)
public class Decision {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private InvestmentApplication application;

    @Column(nullable = false, length = 120)
    private String approver;

    @Enumerated(EnumType.STRING)
    @Column(name = "decision_type", nullable = false, length = 16)
    private DecisionType decisionType;

    @Column(columnDefinition = "TEXT")
    private String comment;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Decision() {
    }

    public Decision(
            InvestmentApplication application,
            String approver,
            DecisionType decisionType,
            String comment
    ) {
        this.application = application;
        this.approver = approver;
        this.decisionType = decisionType;
        this.comment = comment;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public InvestmentApplication getApplication() {
        return application;
    }

    public String getApprover() {
        return approver;
    }

    public DecisionType getDecisionType() {
        return decisionType;
    }

    public String getComment() {
        return comment;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}