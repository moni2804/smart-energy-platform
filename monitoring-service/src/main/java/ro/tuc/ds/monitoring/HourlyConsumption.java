package ro.tuc.ds.monitoring;
import java.time.LocalDateTime; import java.util.UUID; import jakarta.persistence.*; import org.hibernate.annotations.JdbcTypeCode; import org.hibernate.type.SqlTypes;
@Entity @Table(name="hourly_consumption", uniqueConstraints=@UniqueConstraint(columnNames={"device_id","hour_start"}))
public class HourlyConsumption {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @JdbcTypeCode(SqlTypes.CHAR) @Column(name="device_id",columnDefinition="CHAR(36)",nullable=false) private UUID deviceId;
 @JdbcTypeCode(SqlTypes.CHAR) @Column(name="user_id",columnDefinition="CHAR(36)") private UUID userId;
 @Column(name="hour_start",nullable=false) private LocalDateTime hourStart;
 @Column(nullable=false) private double energyKwh;
 protected HourlyConsumption(){}
 public HourlyConsumption(UUID deviceId,UUID userId,LocalDateTime hourStart,double energyKwh){this.deviceId=deviceId;this.userId=userId;this.hourStart=hourStart;this.energyKwh=energyKwh;}
 public void add(double value){this.energyKwh+=value;} public UUID getDeviceId(){return deviceId;} public UUID getUserId(){return userId;} public LocalDateTime getHourStart(){return hourStart;} public double getEnergyKwh(){return energyKwh;}
}
