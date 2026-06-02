package io.zkwebui.history;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** An audit record of a change made through the UI/API. */
@Entity
@Table(name = "histories")
public class History {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "change_user", length = 100)
    private String changeUser;

    @Column(name = "change_date")
    private Instant changeDate;

    @Column(name = "change_summary", length = 2000)
    private String changeSummary;

    @Column(name = "change_ip", length = 200)
    private String changeIp;

    protected History() {
    }

    public History(String changeUser, String changeIp, String changeSummary, Instant changeDate) {
        this.changeUser = changeUser;
        this.changeIp = changeIp;
        this.changeSummary = changeSummary;
        this.changeDate = changeDate;
    }

    public Long getId() { return id; }
    public String getChangeUser() { return changeUser; }
    public Instant getChangeDate() { return changeDate; }
    public String getChangeSummary() { return changeSummary; }
    public String getChangeIp() { return changeIp; }
}
