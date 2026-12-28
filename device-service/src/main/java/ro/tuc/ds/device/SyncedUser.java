package ro.tuc.ds.device;

import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "synced_users")
public class SyncedUser {
    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", columnDefinition = "CHAR(36)")
    private UUID id;
    private String username;
    private String role;

    public SyncedUser() { }
    public SyncedUser(UUID id, String username, String role) {
        this.id = id; this.username = username; this.role = role;
    }
    public UUID getId() { return id; }
    public String getUsername() { return username; }
    public String getRole() { return role; }
    public void setUsername(String username) { this.username = username; }
    public void setRole(String role) { this.role = role; }
}
