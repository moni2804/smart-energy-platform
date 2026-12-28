package ro.tuc.ds.monitoring;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HourlyConsumptionRepository extends JpaRepository<HourlyConsumption, Long> {

    Optional<HourlyConsumption> findByDeviceIdAndHourStart(UUID deviceId, LocalDateTime hourStart);

    /**
     * Resolve ownership from the latest replicated device_owners row when one exists.
     * This makes the full history follow a device when an administrator reassigns it.
     * For devices created before monitoring synchronization was enabled, fall back to
     * the owner captured with each measurement.
     */
    @Query(value = "SELECT h.* FROM hourly_consumption h " +
            "LEFT JOIN device_owners o ON o.device_id = h.device_id " +
            "WHERE (CASE WHEN o.device_id IS NOT NULL THEN o.user_id ELSE h.user_id END) = :userId " +
            "AND h.hour_start >= :from AND h.hour_start < :to " +
            "ORDER BY h.hour_start", nativeQuery = true)
    List<HourlyConsumption> findHistoryForUserAndRange(
            @Param("userId") String userId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);

    @Query(value = "SELECT h.* FROM hourly_consumption h " +
            "LEFT JOIN device_owners o ON o.device_id = h.device_id " +
            "WHERE (CASE WHEN o.device_id IS NOT NULL THEN o.user_id ELSE h.user_id END) = :userId " +
            "AND h.device_id = :deviceId AND h.hour_start >= :from AND h.hour_start < :to " +
            "ORDER BY h.hour_start", nativeQuery = true)
    List<HourlyConsumption> findHistoryForUserDeviceAndRange(
            @Param("userId") String userId, @Param("deviceId") String deviceId,
            @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

}
