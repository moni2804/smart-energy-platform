package ro.tuc.ds.monitoring;

import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "device_owners")
public class DeviceOwner {
    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "device_id", columnDefinition = "CHAR(36)")
    private UUID deviceId;
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", columnDefinition = "CHAR(36)")
    private UUID userId;

    protected DeviceOwner() { }
    public DeviceOwner(UUID deviceId, UUID userId) { this.deviceId = deviceId; this.userId = userId; }
    public UUID getDeviceId() { return deviceId; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID id) { userId = id; }
}
