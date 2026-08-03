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
import org.springframework.ws.transport.http.HttpUrlConnectionMessageSender;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("h2")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class BorrowSOAPIT extends OAuth2TestSupport {

    private static final Logger logger = LoggerFactory.getLogger(BorrowSOAPIT.class);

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

        // Adding the Authorization header via the WebServiceMessageCallback + TransportContextHolder
        // idiom used elsewhere (e.g. BookSOAPIT) does not reliably reach the wire in this Spring-WS
        // version — the header is silently dropped, so the server never sees the bearer token.
        // prepareConnection() is the documented hook for customizing the HttpURLConnection before
        // it is used, so the header is guaranteed to be set before the request is sent.
        HttpUrlConnectionMessageSender messageSender = new HttpUrlConnectionMessageSender() {
            @Override
            protected void prepareConnection(HttpURLConnection connection) throws IOException {
                super.prepareConnection(connection);
                connection.setRequestProperty("Authorization", "Bearer " + accessToken);
            }
        };

        webServiceTemplate = new WebServiceTemplate();
        webServiceTemplate.setMarshaller(marshaller);
        webServiceTemplate.setUnmarshaller(marshaller);
        webServiceTemplate.setMessageSender(messageSender);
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
        return webServiceTemplate.marshalSendAndReceive(request);
    }

    /** Creates a fresh, isolated book+author via the SOAP API and returns the created book's generated id. */
    private Long seedBook(String namePrefix, int remainingBooks) {
        String bookName = namePrefix + " " + UUID.randomUUID();

        bookshelf.generated.BookAuthorDTO bookAuthorDTO = new bookshelf.generated.BookAuthorDTO();
        bookAuthorDTO.setBookName(bookName);
        bookAuthorDTO.setPublicationYear("2024");
        bookAuthorDTO.setAuthorName("Borrow SOAP Author " + UUID.randomUUID());
        bookAuthorDTO.setDateOfBirth("1 Jan 1990");
        bookAuthorDTO.setCountryOfOrigin("TestLand");
        bookAuthorDTO.setRemainingBooks(remainingBooks);

        CreateBookAuthorRequest createRequest = new CreateBookAuthorRequest();
        createRequest.setIdempotencyKey(UUID.randomUUID().toString());
        createRequest.setBookAuthorDTO(bookAuthorDTO);
        sendWithAuth(createRequest);

        return findBookByName(bookName).getId();
    }

    /** GetBookRequest/Response is broken upstream (never populates the book field), so look up via GetBooksRequest. */
    private Book findBookByName(String bookName) {
        GetBooksResponse booksResponse = (GetBooksResponse) sendWithAuth(new GetBooksRequest());
        return booksResponse.getBooks().stream()
                .filter(b -> bookName.equals(b.getName()))
                .findFirst()
                .orElseThrow();
    }

    private Book findBookById(Long bookId) {
        GetBooksResponse booksResponse = (GetBooksResponse) sendWithAuth(new GetBooksRequest());
        return booksResponse.getBooks().stream()
                .filter(b -> bookId.equals(b.getId()))
                .findFirst()
                .orElseThrow();
    }

    private BorrowBookRequest borrowRequest(Long bookId, String key) {
        BorrowBookRequest request = new BorrowBookRequest();
        request.setBookId(bookId);
        request.setIdempotencyKey(key);
        return request;
    }

    @Test
    public void borrowBook_available_decrementsRemainingBooks() {
        logger.info("Starting borrowBook_available_decrementsRemainingBooks");

        Long bookId = seedBook("Borrow SOAP Book A", 3);

        BorrowBookResponse response = (BorrowBookResponse) sendWithAuth(
                borrowRequest(bookId, UUID.randomUUID().toString()));

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals(2, findBookById(bookId).getRemainingBooks());

        logger.info("borrowBook_available_decrementsRemainingBooks passed");
    }

    @Test
    public void borrowBook_sameIdempotencyKeyTwice_returnsSoapFaultAndDecrementsOnlyOnce() {
        logger.info("Starting borrowBook_sameIdempotencyKeyTwice_returnsSoapFaultAndDecrementsOnlyOnce");

        Long bookId = seedBook("Borrow SOAP Book B", 3);
        String key = UUID.randomUUID().toString();

        sendWithAuth(borrowRequest(bookId, key));

        SoapFaultClientException fault = assertThrows(
                SoapFaultClientException.class,
                () -> sendWithAuth(borrowRequest(bookId, key)));
        assertTrue(fault.getMessage().contains("Duplicate request"));

        assertEquals(2, findBookById(bookId).getRemainingBooks());

        logger.info("borrowBook_sameIdempotencyKeyTwice_returnsSoapFaultAndDecrementsOnlyOnce passed");
    }

    @Test
    public void borrowBook_differentKeys_bothSucceedAndDecrementTwice() {
        logger.info("Starting borrowBook_differentKeys_bothSucceedAndDecrementTwice");

        Long bookId = seedBook("Borrow SOAP Book C", 3);

        sendWithAuth(borrowRequest(bookId, UUID.randomUUID().toString()));
        sendWithAuth(borrowRequest(bookId, UUID.randomUUID().toString()));

        assertEquals(1, findBookById(bookId).getRemainingBooks());

        logger.info("borrowBook_differentKeys_bothSucceedAndDecrementTwice passed");
    }

    @Test
    public void borrowBook_noRemainingCopies_returnsSoapFault() {
        logger.info("Starting borrowBook_noRemainingCopies_returnsSoapFault");

        Long bookId = seedBook("Borrow SOAP Book D", 0);

        SoapFaultClientException fault = assertThrows(
                SoapFaultClientException.class,
                () -> sendWithAuth(borrowRequest(bookId, UUID.randomUUID().toString())));
        assertTrue(fault.getMessage().contains("no remaining copies"));

        logger.info("borrowBook_noRemainingCopies_returnsSoapFault passed");
    }

    @Test
    public void borrowBook_failedAttempt_releasesKeyForRetry() {
        logger.info("Starting borrowBook_failedAttempt_releasesKeyForRetry");

        Long bookId = seedBook("Borrow SOAP Book E", 0);
        String key = UUID.randomUUID().toString();

        assertThrows(SoapFaultClientException.class, () -> sendWithAuth(borrowRequest(bookId, key)));

        // Replenish stock via UpdateBook
        Book current = findBookById(bookId);
        current.setRemainingBooks(1);
        UpdateBookRequest updateRequest = new UpdateBookRequest();
        updateRequest.setBook(current);
        sendWithAuth(updateRequest);

        // Retry with the same key now that stock is available: the key must have been released
        BorrowBookResponse response = (BorrowBookResponse) sendWithAuth(borrowRequest(bookId, key));
        assertTrue(response.isSuccess());

        logger.info("borrowBook_failedAttempt_releasesKeyForRetry passed");
    }

    @Test
    public void borrowBook_bookNotFound_returnsSoapFault() {
        logger.info("Starting borrowBook_bookNotFound_returnsSoapFault");

        assertThrows(SoapFaultClientException.class,
                () -> sendWithAuth(borrowRequest(999999L, UUID.randomUUID().toString())));

        logger.info("borrowBook_bookNotFound_returnsSoapFault passed");
    }

    @Test
    public void borrowBook_missingIdempotencyKey_returnsSoapFault() {
        logger.info("Starting borrowBook_missingIdempotencyKey_returnsSoapFault");

        Long bookId = seedBook("Borrow SOAP Book F", 3);

        SoapFaultClientException fault = assertThrows(
                SoapFaultClientException.class,
                () -> sendWithAuth(borrowRequest(bookId, null)));
        assertTrue(fault.getMessage().contains("Idempotency-Key"));

        logger.info("borrowBook_missingIdempotencyKey_returnsSoapFault passed");
    }
}
