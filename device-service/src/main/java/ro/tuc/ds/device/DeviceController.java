package ro.tuc.ds.device;

import java.util.List;
import java.util.UUID;
import java.util.Map;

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
    private final DeviceCommandPublisher commands;
    private final CommandTracker tracker;

    public DeviceController(DeviceService deviceService, DeviceCommandPublisher commands, CommandTracker tracker) {
        this.deviceService = deviceService; this.commands = commands; this.tracker = tracker;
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
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String,Object> create(@Valid @RequestBody DeviceRequest request) {
        UUID commandId=commands.publish("CREATE_DEVICE", null, null, request);
        return Map.of("commandId",commandId,"status","PENDING");
    }

    @Operation(summary = "[ADMIN] Update a device. Params: id (path). Body: same as create. "
            + "Response: 200 device | 400 | 404")
    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String,Object> update(@PathVariable UUID id, @Valid @RequestBody DeviceRequest request) {
        UUID commandId=commands.publish("UPDATE_DEVICE", id, null, request);
        return Map.of("commandId",commandId,"status","PENDING");
    }

    @Operation(summary = "[ADMIN] Delete a device. Params: id (path). Response: 204 | 404")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String,Object> delete(@PathVariable UUID id) {
        UUID commandId=commands.publish("DELETE_DEVICE", id, null, null);
        return Map.of("commandId",commandId,"status","PENDING");
    }

    @Operation(summary = "[ADMIN] Assign a device to a user. Params: id (device), userId (path). "
            + "Response: 200 device | 404 device or user")
    @PutMapping("/{id}/assign/{userId}")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String,Object> assign(@PathVariable UUID id, @PathVariable UUID userId) {
        UUID commandId=commands.publish("ASSIGN_DEVICE", id, userId, null);
        return Map.of("commandId",commandId,"status","PENDING");
    }

    @Operation(summary = "[ADMIN] Remove the user assignment of a device. Params: id (path). Response: 200 | 404")
    @PutMapping("/{id}/unassign")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String,Object> unassign(@PathVariable UUID id) {
        UUID commandId=commands.publish("UNASSIGN_DEVICE", id, null, null);
        return Map.of("commandId",commandId,"status","PENDING");
    }

    @GetMapping("/commands/{commandId}")
    public Map<String,Object> commandStatus(@PathVariable UUID commandId) {
        Map<String,Object> status=tracker.get(commandId);
        if(status==null) throw new ApiException(HttpStatus.NOT_FOUND,"Command not found or expired");
        return status;
    }
}
