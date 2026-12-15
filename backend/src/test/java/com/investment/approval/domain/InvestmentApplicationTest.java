package com.investment.approval.domain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InvestmentApplicationTest {

    private InvestmentApplication application;

    @BeforeEach
    void setUp() {
        CostCenter costCenter = new CostCenter(
            new Category("IT"),
            "Hardware"
        );

        application = new InvestmentApplication(
            costCenter,
            "New laptops",
            "Equipment replacement",
            new BigDecimal("2500.00"),
            "EUR",
            "requester1",
            3
        );
    }

    @Test
    void newApplicationShouldHavePendingStatus() {
        assertThat(application.getStatus())
            .isEqualTo(ApplicationStatus.PENDING);

        assertThat(application.isPending()).isTrue();
    }

    @Test
    void pendingApplicationCanBeApproved() {
        application.approve();

        assertThat(application.getStatus())
            .isEqualTo(ApplicationStatus.APPROVED);

        assertThat(application.isPending()).isFalse();
    }

    @Test
    void pendingApplicationCanBeRejected() {
        application.reject();

        assertThat(application.getStatus())
            .isEqualTo(ApplicationStatus.REJECTED);

        assertThat(application.isPending()).isFalse();
    }

    @Test
    void approvedApplicationCannotBeRejected() {
        application.approve();

        assertThatThrownBy(application::reject)
            .isInstanceOf(IllegalStateException.class);

        assertThat(application.getStatus())
            .isEqualTo(ApplicationStatus.APPROVED);
    }

    @Test
    void rejectedApplicationCannotBeApproved() {
        application.reject();

        assertThatThrownBy(application::approve)
            .isInstanceOf(IllegalStateException.class);

        assertThat(application.getStatus())
            .isEqualTo(ApplicationStatus.REJECTED);
    }

    @Test
    void approvedApplicationCannotBeApprovedAgain() {
        application.approve();

        assertThatThrownBy(application::approve)
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectedApplicationCannotBeRejectedAgain() {
        application.reject();

        assertThatThrownBy(application::reject)
            .isInstanceOf(IllegalStateException.class);
    }
}