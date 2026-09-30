package com.messalas.omniapi.api.rest;

import com.messalas.omniapi.model.dto.UserDetails;
import com.messalas.omniapi.service.IdempotencyService;
import com.messalas.omniapi.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/rest")
public class UserRESTController {

    private final UserService userService;
    private final IdempotencyService idempotencyService;

    public UserRESTController(UserService userService, IdempotencyService idempotencyService) {
        this.userService = userService;
        this.idempotencyService = idempotencyService;
    }

    @PostMapping
    public ResponseEntity<Long> createUser(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody UserDetails userDetails) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency-Key header is required");
        }
        idempotencyService.registerKey(idempotencyKey);
        Long id;
        try {
            id = userService.saveUser(userDetails);
        } catch (Exception e) {
            idempotencyService.deleteKey(idempotencyKey);
            throw e;
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(id);
    }

    @GetMapping("/{username}")
    public ResponseEntity<UserDetails> getUser(@PathVariable String username) {
        return ResponseEntity.ok(userService.loadUserByUsername(username));
    }

    @GetMapping
    public ResponseEntity<List<UserDetails>> getUsers() {
        return ResponseEntity.ok(userService.getAllUsers());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable Long id) {
        userService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }
}