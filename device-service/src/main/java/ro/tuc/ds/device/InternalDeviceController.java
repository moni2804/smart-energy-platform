package ro.tuc.ds.device;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Hidden;

/** Internal API (docker network only - NOT routed by the reverse proxy). */
@Hidden
@RestController
@RequestMapping("/internal/devices")
public class InternalDeviceController {

    private final DeviceService deviceService;

    public InternalDeviceController(DeviceService deviceService) {
        this.deviceService = deviceService;
    }

    @DeleteMapping("/user/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unassignUser(@PathVariable UUID userId) {
        deviceService.unassignAllFromUser(userId);
    }
}
