package com.messalas.omniapi.api.soap;

import bookshelf.generated.BorrowBookRequest;
import bookshelf.generated.BorrowBookResponse;
import com.messalas.omniapi.exceptions.BookNotAvailableException;
import com.messalas.omniapi.exceptions.BookServiceException;
import com.messalas.omniapi.exceptions.BookValidationException;
import com.messalas.omniapi.exceptions.DuplicateRequestException;
import com.messalas.omniapi.model.dto.BookDTO;
import com.messalas.omniapi.model.dto.UserDetails;
import com.messalas.omniapi.service.BorrowService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;

@Endpoint
public class BorrowSOAPController {

    private static final String NAMESPACE_URI = "http://spring.io/guides/gs-producing-web-service";

    private static final Logger log = LoggerFactory.getLogger(BorrowSOAPController.class);

    private final BorrowService borrowService;

    @Autowired
    public BorrowSOAPController(BorrowService borrowService) {
        this.borrowService = borrowService;
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "BorrowBookRequest")
    @ResponsePayload
    public BorrowBookResponse borrowBook(@RequestPayload BorrowBookRequest request) {
        try {
            UserDetails user = currentUser();
            BookDTO book = BookDTO.builder().id(request.getBookId()).build();
            borrowService.borrowBook(user, book, request.getIdempotencyKey());

            BorrowBookResponse response = new BorrowBookResponse();
            response.setSuccess(true);
            response.setMessage("SUCCESS");
            return response;
        } catch (BookNotAvailableException | DuplicateRequestException | BookValidationException e) {
            throw e;
        } catch (IllegalArgumentException e) {
            throw new BookValidationException("Validation failed: " + e.getMessage());
        } catch (Exception e) {
            log.error("Failed to borrow book", e);
            throw new BookServiceException("Internal server error");
        }
    }

    private UserDetails currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw new BookValidationException("Authenticated user is required");
        }
        return UserDetails.builder().username(jwt.getSubject()).build();
    }

}
