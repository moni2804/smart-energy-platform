package ro.tuc.ds.device;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import ro.tuc.ds.device.Dtos.DeviceRequest;
import ro.tuc.ds.device.Dtos.DeviceResponse;

@RestController
@RequestMapping("/api/devices")
@Tag(name = "Devices")
public class DeviceController {

    private final DeviceService deviceService;

    public DeviceController(DeviceService deviceService) {
        this.deviceService = deviceService;
    }

    @Operation(summary = "[CLIENT] List the devices assigned to the logged-in user. "
            + "Input: X-User-Id header (set by the gateway from the JWT). Response: 200 + array of devices")
    @GetMapping("/my")
    public List<DeviceResponse> myDevices(@RequestHeader("X-User-Id") UUID userId) {
        return deviceService.findByUser(userId);
    }

    @Operation(summary = "[ADMIN] List all devices. Response: 200 + array of devices")
    @GetMapping
    public List<DeviceResponse> getAll() {
        return deviceService.findAll();
    }

    @Operation(summary = "[ADMIN] Get a device by id. Params: id (path). Response: 200 device | 404")
    @GetMapping("/{id}")
    public DeviceResponse getById(@PathVariable UUID id) {
        return deviceService.findById(id);
    }

    @Operation(summary = "[ADMIN] List the devices of a user. Params: userId (path). Response: 200 + array")
    @GetMapping("/user/{userId}")
    public List<DeviceResponse> getByUser(@PathVariable UUID userId) {
        return deviceService.findByUser(userId);
    }

    @Operation(summary = "[ADMIN] Create a device. Body: name, maxConsumption, [description, manufacturer, userId]. "
            + "Response: 201 device | 400 | 404 unknown user")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DeviceResponse create(@Valid @RequestBody DeviceRequest request) {
        return deviceService.create(request);
    }

    @Operation(summary = "[ADMIN] Update a device. Params: id (path). Body: same as create. "
            + "Response: 200 device | 400 | 404")
    @PutMapping("/{id}")
    public DeviceResponse update(@PathVariable UUID id, @Valid @RequestBody DeviceRequest request) {
        return deviceService.update(id, request);
    }

    @Operation(summary = "[ADMIN] Delete a device. Params: id (path). Response: 204 | 404")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        deviceService.delete(id);
    }

    @Operation(summary = "[ADMIN] Assign a device to a user. Params: id (device), userId (path). "
            + "Response: 200 device | 404 device or user")
    @PutMapping("/{id}/assign/{userId}")
    public DeviceResponse assign(@PathVariable UUID id, @PathVariable UUID userId) {
        return deviceService.assign(id, userId);
    }

    @Operation(summary = "[ADMIN] Remove the user assignment of a device. Params: id (path). Response: 200 | 404")
    @PutMapping("/{id}/unassign")
    public DeviceResponse unassign(@PathVariable UUID id) {
        return deviceService.unassign(id);
    }
}
