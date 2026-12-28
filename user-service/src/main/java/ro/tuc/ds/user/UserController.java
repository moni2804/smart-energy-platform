package ro.tuc.ds.user;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import ro.tuc.ds.user.Dtos.UserRequest;
import ro.tuc.ds.user.Dtos.UserResponse;

/** Public API - reached through the gateway; only ADMIN tokens are accepted by the ForwardAuth check. */
@RestController
@RequestMapping("/api/users")
@Tag(name = "Users (ADMIN only)")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "List all users. Response: 200 + array of users")
    @GetMapping
    public List<UserResponse> getAll() {
        return userService.findAll();
    }

    @Operation(summary = "Get a user by id. Params: id (path, UUID). Response: 200 user | 404")
    @GetMapping("/{id}")
    public UserResponse getById(@PathVariable UUID id) {
        return userService.findById(id);
    }

    @Operation(summary = "Create a user (+ credentials). Body: username, name, password, [email, address, age, role]. "
            + "Response: 201 user | 400 | 409 username exists")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@Valid @RequestBody UserRequest request) {
        return userService.create(request);
    }

    @Operation(summary = "Update a user. Params: id (path). Body: same as create, password optional. "
            + "Response: 200 user | 400 | 404 | 409")
    @PutMapping("/{id}")
    public UserResponse update(@PathVariable UUID id, @Valid @RequestBody UserRequest request) {
        return userService.update(id, request);
    }

    @Operation(summary = "Delete a user (+ credentials, devices are un-assigned). Params: id (path). "
            + "Response: 204 | 404")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        userService.delete(id);
    }
}
