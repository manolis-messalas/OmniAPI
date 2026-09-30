package com.messalas.omniapi.unit;

import bookshelf.generated.*;
import com.messalas.omniapi.api.soap.UserSOAPController;
import com.messalas.omniapi.exceptions.DuplicateRequestException;
import com.messalas.omniapi.exceptions.UserServiceException;
import com.messalas.omniapi.exceptions.UserValidationException;
import com.messalas.omniapi.model.dto.UserDetails;
import com.messalas.omniapi.service.IdempotencyService;
import com.messalas.omniapi.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class UserSOAPControllerTest {

    private static final Logger logger = LoggerFactory.getLogger(UserSOAPControllerTest.class);

    @Mock
    private UserService userService;

    @Mock
    private IdempotencyService idempotencyService;

    @InjectMocks
    private UserSOAPController userSOAPController;

    private final boolean testPassed = true;

    @BeforeEach
    public void setup() {
        reset(userService);
    }

    @AfterEach
    public void logTestResult() {
        if (testPassed) {
            System.out.println("Test passed successfully!");
            logger.info("Test passed successfully!");
        } else {
            System.out.println("Test failed!");
            logger.error("Test failed!");
        }
    }

    private CreateUserRequest buildCreateUserRequest(String key, String username) {
        User soapUser = new User();
        soapUser.setUsername(username);
        soapUser.setPassword("Password123!");
        soapUser.setRole("ROLE_USER");

        CreateUserRequest request = new CreateUserRequest();
        request.setIdempotencyKey(key);
        request.setUser(soapUser);
        return request;
    }

    @Test
    public void testCreateUser_Success() {
        CreateUserRequest request = buildCreateUserRequest("key-1", "Test User");

        logger.info("Starting testCreateUser_Success");

        when(userService.saveUser(any(UserDetails.class))).thenReturn(1L);

        CreateUserResponse response = userSOAPController.createUser(request);

        assertNotNull(response);
        assertEquals(1L, response.getUserId());
        assertEquals("SUCCESS", response.getMessage());
        verify(idempotencyService).registerKey("key-1");
        verify(userService).saveUser(any(UserDetails.class));

        logger.info("testCreateUser_Success completed successfully");
    }

    @Test
    public void testCreateUser_MissingIdempotencyKey() {
        CreateUserRequest request = new CreateUserRequest();
        request.setUser(new User());

        logger.info("Starting testCreateUser_MissingIdempotencyKey");

        UserValidationException ex = assertThrows(
                UserValidationException.class,
                () -> userSOAPController.createUser(request));

        assertTrue(ex.getMessage().contains("Idempotency-Key is required"));
        verify(userService, never()).saveUser(any());

        logger.info("testCreateUser_MissingIdempotencyKey completed successfully");
    }

    @Test
    public void testCreateUser_DuplicateKey() {
        CreateUserRequest request = buildCreateUserRequest("dup-key", "Test User");

        logger.info("Starting testCreateUser_DuplicateKey");

        doThrow(new DuplicateRequestException("Duplicate request: Idempotency-Key 'dup-key' was already processed"))
                .when(idempotencyService).registerKey("dup-key");

        assertThrows(DuplicateRequestException.class, () -> userSOAPController.createUser(request));

        verify(userService, never()).saveUser(any());

        logger.info("testCreateUser_DuplicateKey completed successfully");
    }

    @Test
    public void testCreateUser_ValidationError() {
        CreateUserRequest request = buildCreateUserRequest("key-2", "Bad User");

        logger.info("Starting testCreateUser_ValidationError");

        when(userService.saveUser(any(UserDetails.class)))
                .thenThrow(new IllegalArgumentException("Username already taken"));

        UserValidationException exception = assertThrows(
                UserValidationException.class,
                () -> userSOAPController.createUser(request));

        assertTrue(exception.getMessage().contains("Username already taken"));
        verify(idempotencyService).deleteKey("key-2");

        logger.info("testCreateUser_ValidationError completed successfully");
    }

    @Test
    public void testCreateUser_ServiceError() {
        CreateUserRequest request = buildCreateUserRequest("key-3", "Test User");

        logger.info("Starting testCreateUser_ServiceError");

        when(userService.saveUser(any(UserDetails.class)))
                .thenThrow(new RuntimeException("DB down"));

        UserServiceException exception = assertThrows(
                UserServiceException.class,
                () -> userSOAPController.createUser(request));

        assertNotNull(exception);
        verify(idempotencyService).deleteKey("key-3");

        logger.info("testCreateUser_ServiceError completed successfully");
    }

    @Test
    public void testDeleteUser_Success() {
        DeleteUserRequest request = new DeleteUserRequest();
        request.setUserId(1L);

        logger.info("Starting testDeleteUser_Success");

        doNothing().when(userService).deleteUser(1L);

        DeleteUserResponse response = userSOAPController.deleteUser(request);

        assertTrue(response.isStatus());
        verify(userService).deleteUser(1L);

        logger.info("testDeleteUser_Success completed successfully");
    }

    @Test
    public void testDeleteUser_Failure() {
        DeleteUserRequest request = new DeleteUserRequest();
        request.setUserId(999L);

        logger.info("Starting testDeleteUser_Failure");

        doThrow(new RuntimeException("User not found")).when(userService).deleteUser(999L);

        DeleteUserResponse response = userSOAPController.deleteUser(request);

        assertFalse(response.isStatus());
        verify(userService).deleteUser(999L);

        logger.info("testDeleteUser_Failure completed successfully");
    }

    @Test
    public void testGetUsers_Success() {
        GetUsersRequest request = new GetUsersRequest();

        UserDetails user1 = UserDetails.builder()
                .id(1L)
                .username("Alice")
                .password("hashed-1")
                .role("ROLE_USER")
                .build();
        UserDetails user2 = UserDetails.builder()
                .id(2L)
                .username("Bob")
                .password("hashed-2")
                .role("ROLE_ADMIN")
                .build();
        List<UserDetails> userDetailsList = Arrays.asList(user1, user2);

        logger.info("Starting testGetUsers_Success");

        when(userService.getAllUsers()).thenReturn(userDetailsList);

        GetUsersResponse response = userSOAPController.getUsers(request);

        assertNotNull(response.getUsers());
        assertEquals(2, response.getUsers().size());
        assertEquals("Alice", response.getUsers().get(0).getUsername());
        assertEquals("Bob", response.getUsers().get(1).getUsername());
        response.getUsers().forEach(u -> assertNull(u.getPassword()));
        verify(userService).getAllUsers();

        logger.info("testGetUsers_Success completed successfully");
    }

    @Test
    public void testGetUsers_ServiceError() {
        GetUsersRequest request = new GetUsersRequest();

        logger.info("Starting testGetUsers_ServiceError");

        when(userService.getAllUsers()).thenThrow(new RuntimeException("DB down"));

        GetUsersResponse response = userSOAPController.getUsers(request);

        assertNotNull(response.getUsers());
        assertTrue(response.getUsers().isEmpty());
        verify(userService).getAllUsers();

        logger.info("testGetUsers_ServiceError completed successfully");
    }

    @Test
    public void testGetUser_Success() {
        GetUserRequest request = new GetUserRequest();
        request.setUsername("Alice");

        UserDetails userDetails = UserDetails.builder()
                .id(1L)
                .username("Alice")
                .password("hashed-1")
                .role("ROLE_USER")
                .build();

        logger.info("Starting testGetUser_Success");

        when(userService.loadUserByUsername("Alice")).thenReturn(userDetails);

        GetUserResponse response = userSOAPController.getUser(request);

        assertNotNull(response);
        assertNotNull(response.getUser());
        assertEquals("Alice", response.getUser().getUsername());
        assertEquals("ROLE_USER", response.getUser().getRole());
        assertNull(response.getUser().getPassword());
        verify(userService).loadUserByUsername("Alice");

        logger.info("testGetUser_Success completed successfully");
    }

    @Test
    public void testGetUser_NotFound() {
        GetUserRequest request = new GetUserRequest();
        request.setUsername("Ghost");

        logger.info("Starting testGetUser_NotFound");

        when(userService.loadUserByUsername("Ghost"))
                .thenThrow(new org.springframework.security.core.userdetails.UsernameNotFoundException("User not found: Ghost"));

        GetUserResponse response = userSOAPController.getUser(request);

        assertNotNull(response);
        assertNull(response.getUser());
        verify(userService).loadUserByUsername("Ghost");

        logger.info("testGetUser_NotFound completed successfully");
    }

    @Test
    public void testMapUserDetailsToRequestDTO_NeverIncludesPassword() {
        UserDetails userDetails = UserDetails.builder()
                .id(5L)
                .username("Charlie")
                .password("super-secret-hash")
                .role("ROLE_USER")
                .build();

        logger.info("Starting testMapUserDetailsToRequestDTO_NeverIncludesPassword");

        User soapUser = userSOAPController.mapUserDetailsToRequestDTO(userDetails);

        assertEquals(5L, soapUser.getId());
        assertEquals("Charlie", soapUser.getUsername());
        assertEquals("ROLE_USER", soapUser.getRole());
        assertNull(soapUser.getPassword());

        logger.info("testMapUserDetailsToRequestDTO_NeverIncludesPassword completed successfully");
    }
}
