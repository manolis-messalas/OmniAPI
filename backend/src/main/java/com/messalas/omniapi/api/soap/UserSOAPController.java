package com.messalas.omniapi.api.soap;

import bookshelf.generated.*;
import com.messalas.omniapi.exceptions.UserServiceException;
import com.messalas.omniapi.exceptions.UserValidationException;
import com.messalas.omniapi.model.dto.UserDetails;
import com.messalas.omniapi.service.IdempotencyService;
import com.messalas.omniapi.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;

import java.util.List;
import java.util.stream.Collectors;

@Endpoint
public class UserSOAPController {

    private static final String NAMESPACE_URI = "http://spring.io/guides/gs-producing-web-service";

    private static final Logger log = LoggerFactory.getLogger(UserSOAPController.class);

    private final UserService userService;
    private final IdempotencyService idempotencyService;

    @Autowired
    public UserSOAPController(UserService userService, IdempotencyService idempotencyService) {
        this.userService = userService;
        this.idempotencyService = idempotencyService;
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "CreateUserRequest")
    @ResponsePayload
    public CreateUserResponse createUser(@RequestPayload CreateUserRequest request) {
        String key = request.getIdempotencyKey();
        if (key == null || key.isBlank()) {
            throw new UserValidationException("Idempotency-Key is required");
        }
        idempotencyService.registerKey(key);
        try {
            bookshelf.generated.User requestUser = request.getUser();
            UserDetails newUser = UserDetails.builder()
                    .username(requestUser.getUsername())
                    .password(requestUser.getPassword())
                    .role(requestUser.getRole())
                    .build();
            Long userId = userService.saveUser(newUser);
            CreateUserResponse response = new CreateUserResponse();
            response.setUserId(userId);
            response.setMessage("SUCCESS");
            return response;
        } catch (IllegalArgumentException e) {
            idempotencyService.deleteKey(key);
            throw new UserValidationException("Validation failed: " + e.getMessage());
        } catch (Exception e) {
            log.error("Failed to create user", e);
            idempotencyService.deleteKey(key);
            throw new UserServiceException("Internal server error");
        }
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "DeleteUserRequest")
    @ResponsePayload
    public DeleteUserResponse deleteUser(@RequestPayload DeleteUserRequest request) {
        DeleteUserResponse response = new DeleteUserResponse();
        try {
            userService.deleteUser(request.getUserId());
            response.setStatus(true);
        } catch (Exception e) {
            response.setStatus(false);
        }
        return response;
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "GetUserRequest")
    @ResponsePayload
    public GetUserResponse getUser(@RequestPayload GetUserRequest request) {
        log.info("SOAP: Get user with username: {}", request.getUsername());

        GetUserResponse response = new GetUserResponse();

        try {
            UserDetails userDetails = userService.loadUserByUsername(request.getUsername());
            response.setUser(mapUserDetailsToRequestDTO(userDetails));

        } catch (org.springframework.security.core.userdetails.UsernameNotFoundException e) {
            log.warn("User not found: {}", e.getMessage());
            response.setUser(null);

        } catch (Exception e) {
            log.error("Error fetching user", e);
            response.setUser(null);
        }

        return response;
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "GetUsersRequest")
    @ResponsePayload
    public GetUsersResponse getUsers(@RequestPayload GetUsersRequest request) {
        log.info("SOAP: Get all users");

        GetUsersResponse response = new GetUsersResponse();

        try {
            List<UserDetails> userDetailsList = userService.getAllUsers();
            response.getUsers().addAll(mapUserDetailsListToRequestDTOs(userDetailsList));

        } catch (Exception e) {
            log.error("Error fetching users", e);
        }

        return response;
    }

    public User mapUserDetailsToRequestDTO(UserDetails userDetails) {
        User soapUser = new User();
        soapUser.setId(userDetails.getId());
        soapUser.setUsername(userDetails.getUsername());
        soapUser.setRole(userDetails.getRole());
        // password intentionally never populated on a response object
        return soapUser;
    }

    public List<User> mapUserDetailsListToRequestDTOs(List<UserDetails> userDetailsList) {
        return userDetailsList.stream()
                .map(this::mapUserDetailsToRequestDTO)
                .collect(Collectors.toList());
    }
}
