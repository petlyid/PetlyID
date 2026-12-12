package se.petly.petlyid.security;

import jakarta.persistence.*;

import java.time.Instant;

/** One login attempt for an email from one visitor address (see LoginAttemptService). */
@Entity
@Table(name = "login_attempt")
public class LoginAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false, length = 64)
    private String ip;

    @Column(nullable = false)
    private Instant attemptedAt;

    protected LoginAttempt() {
        // for JPA
    }

    public LoginAttempt(String email, String ip, Instant attemptedAt) {
        this.email = email;
        this.ip = ip;
        this.attemptedAt = attemptedAt;
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getIp() { return ip; }
    public Instant getAttemptedAt() { return attemptedAt; }
}
