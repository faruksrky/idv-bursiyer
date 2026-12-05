package org.idv.bursiyer.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Burs taahhüdü ve/veya aidatı olan bağışçı / üye. */
@Entity
@Table(name = "members")
public class Member {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(name = "pledged_scholarships", nullable = false)
    private int pledgedScholarships;

    @Column(name = "monthly_dues", nullable = false, precision = 12, scale = 2)
    private BigDecimal monthlyDues = BigDecimal.ZERO;

    @Column(name = "follow_up_by", length = 100)
    private String followUpBy;

    /** Tahakkukun başladığı ay; her zaman ayın 1'i. */
    @Column(name = "accrual_start", nullable = false)
    private LocalDate accrualStart;

    @Column(nullable = false)
    private boolean active = true;

    @Column(columnDefinition = "text")
    private String note;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public int getPledgedScholarships() {
        return pledgedScholarships;
    }

    public void setPledgedScholarships(int pledgedScholarships) {
        this.pledgedScholarships = pledgedScholarships;
    }

    public BigDecimal getMonthlyDues() {
        return monthlyDues;
    }

    public void setMonthlyDues(BigDecimal monthlyDues) {
        this.monthlyDues = monthlyDues;
    }

    public String getFollowUpBy() {
        return followUpBy;
    }

    public void setFollowUpBy(String followUpBy) {
        this.followUpBy = followUpBy;
    }

    public LocalDate getAccrualStart() {
        return accrualStart;
    }

    public void setAccrualStart(LocalDate accrualStart) {
        this.accrualStart = accrualStart;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
