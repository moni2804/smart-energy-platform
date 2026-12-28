package ro.tuc.ds.monitoring;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/monitoring")
public class MonitoringController {

    private final HourlyConsumptionRepository repository;

    public MonitoringController(HourlyConsumptionRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/history")
    public List<Map<String, Object>> history(
            @RequestHeader("X-User-Id") UUID userId,
            @RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(value = "deviceId", required = false) UUID deviceId) {

        LocalDateTime from = date.atStartOfDay();
        LocalDateTime to = from.plusDays(1);
        Map<Integer, Double> hourlyTotals = new TreeMap<>();
        for (int hour = 0; hour < 24; hour++) {
            hourlyTotals.put(hour, 0.0);
        }

        List<HourlyConsumption> rows = deviceId == null
                ? repository.findHistoryForUserAndRange(userId.toString(), from, to)
                : repository.findHistoryForUserDeviceAndRange(userId.toString(), deviceId.toString(), from, to);
        rows.forEach(row -> hourlyTotals.merge(row.getHourStart().getHour(), row.getEnergyKwh(), Double::sum));

        List<Map<String, Object>> result = new ArrayList<>();
        for (int hour = 0; hour < 24; hour++) {
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("hour", String.format("%02d:00", hour));
            point.put("hourNumber", hour);
            point.put("energyKwh", hourlyTotals.get(hour));
            result.add(point);
        }
        return result;
    }
}
