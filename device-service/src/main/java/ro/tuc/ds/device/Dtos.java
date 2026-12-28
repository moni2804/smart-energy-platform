package ro.tuc.ds.device;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public final class Dtos {

    private Dtos() {
    }

    public record DeviceRequest(
            @NotBlank @Size(max = 100) String name,
            String description,
            String manufacturer,
            @NotNull @Positive Double maxConsumption,
            UUID userId) {
    }

    public record DeviceResponse(UUID id, String name, String description, String manufacturer,
                                 Double maxConsumption, UUID userId) {
        public static DeviceResponse of(Device d) {
            return new DeviceResponse(d.getId(), d.getName(), d.getDescription(), d.getManufacturer(),
                    d.getMaxConsumption(), d.getUserId());
        }
    }
}
