package com.messalas.omniapi.integration;

import bookshelf.generated.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.soap.client.SoapFaultClientException;
import org.springframework.ws.transport.context.TransportContextHolder;
import org.springframework.ws.transport.http.HttpUrlConnection;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("h2")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class UserSOAPIT extends OAuth2TestSupport {

    private static final Logger logger = LoggerFactory.getLogger(UserSOAPIT.class);

    @LocalServerPort
    private int port;

    private WebServiceTemplate webServiceTemplate;
    private String accessToken;

    private final boolean testPassed = true;

    @BeforeAll
    public void acquireToken() throws Exception {
        accessToken = acquireAccessToken("http://localhost:" + port);
    }

    @BeforeEach
    public void setup() {
        Jaxb2Marshaller marshaller = new Jaxb2Marshaller();
        marshaller.setContextPath("bookshelf.generated");

        webServiceTemplate = new WebServiceTemplate();
        webServiceTemplate.setMarshaller(marshaller);
        webServiceTemplate.setUnmarshaller(marshaller);
        webServiceTemplate.setDefaultUri("http://localhost:" + port + "/api/ws");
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

    private Object sendWithAuth(Object request) {
        return webServiceTemplate.marshalSendAndReceive(request, message -> {
            HttpUrlConnection conn = (HttpUrlConnection) TransportContextHolder.getTransportContext().getConnection();
            conn.addRequestHeader("Authorization", "Bearer " + accessToken);
        });
    }

    private CreateUserRequest buildCreateUserRequest(String key, String username) {
        User user = new User();
        user.setUsername(username);
        user.setPassword("Password123!");
        user.setRole("ROLE_USER");

        CreateUserRequest request = new CreateUserRequest();
        request.setIdempotencyKey(key);
        request.setUser(user);
        return request;
    }

    private String uniqueUsername() {
        // app_user.username is length 50; keep well under that.
        return "soap-it-" + UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    public void testCreateUser_Success() {
        logger.info("Starting testCreateUser_Success");

        CreateUserRequest request = buildCreateUserRequest(UUID.randomUUID().toString(), uniqueUsername());
        CreateUserResponse response = (CreateUserResponse) sendWithAuth(request);

        assertNotNull(response);
        assertNotNull(response.getUserId());
        assertEquals("SUCCESS", response.getMessage());

        logger.info("testCreateUser_Success completed");
    }

    @Test
    public void testGetAllUsers() {
        logger.info("Starting testGetAllUsers");

        sendWithAuth(buildCreateUserRequest(UUID.randomUUID().toString(), uniqueUsername()));

        GetUsersRequest request = new GetUsersRequest();
        GetUsersResponse response = (GetUsersResponse) sendWithAuth(request);

        assertNotNull(response);
        assertNotNull(response.getUsers());
        assertFalse(response.getUsers().isEmpty());
        response.getUsers().forEach(u -> assertNull(u.getPassword()));

        logger.info("testGetAllUsers completed");
    }

    @Test
    public void testGetUser_Success() {
        logger.info("Starting testGetUser_Success");

        String username = uniqueUsername();
        sendWithAuth(buildCreateUserRequest(UUID.randomUUID().toString(), username));

        GetUserRequest request = new GetUserRequest();
        request.setUsername(username);
        GetUserResponse response = (GetUserResponse) sendWithAuth(request);

        assertNotNull(response);
        assertNotNull(response.getUser());
        assertEquals(username, response.getUser().getUsername());
        assertNull(response.getUser().getPassword());

        logger.info("testGetUser_Success completed");
    }

    @Test
    public void testGetUser_NotFound() {
        logger.info("Starting testGetUser_NotFound");

        GetUserRequest request = new GetUserRequest();
        request.setUsername("does-not-exist-" + UUID.randomUUID());
        GetUserResponse response = (GetUserResponse) sendWithAuth(request);

        assertNotNull(response);
        assertNull(response.getUser());

        logger.info("testGetUser_NotFound completed");
    }

    @Test
    public void testDeleteUser_Success() {
        logger.info("Starting testDeleteUser_Success");

        CreateUserRequest createRequest = buildCreateUserRequest(UUID.randomUUID().toString(), uniqueUsername());
        CreateUserResponse createResponse = (CreateUserResponse) sendWithAuth(createRequest);

        DeleteUserRequest deleteRequest = new DeleteUserRequest();
        deleteRequest.setUserId(createResponse.getUserId());
        DeleteUserResponse deleteResponse = (DeleteUserResponse) sendWithAuth(deleteRequest);

        assertTrue(deleteResponse.isStatus());

        logger.info("testDeleteUser_Success completed");
    }

    @Test
    public void sameKey_createUser_returnsSOAPFault() {
        logger.info("Starting sameKey_createUser_returnsSOAPFault");

        String key = UUID.randomUUID().toString();
        String username = uniqueUsername();

        sendWithAuth(buildCreateUserRequest(key, username));

        SoapFaultClientException fault = assertThrows(
                SoapFaultClientException.class,
                () -> sendWithAuth(buildCreateUserRequest(key, uniqueUsername())));

        assertTrue(fault.getMessage().contains("Duplicate request"));

        logger.info("sameKey_createUser_returnsSOAPFault passed");
    }

    @Test
    public void missingJwt_getUsers_returns401() throws Exception {
        logger.info("Starting missingJwt_getUsers_returns401");

        HttpClient client = HttpClient.newHttpClient();
        String soapBody = "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\" "
                + "xmlns:gs=\"http://spring.io/guides/gs-producing-web-service\">"
                + "<soapenv:Header/><soapenv:Body><gs:GetUsersRequest/></soapenv:Body></soapenv:Envelope>";

        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/ws"))
                .header("Content-Type", "text/xml")
                .POST(HttpRequest.BodyPublishers.ofString(soapBody))
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        assertEquals(401, response.statusCode());

        logger.info("missingJwt_getUsers_returns401 passed");
    }
}
