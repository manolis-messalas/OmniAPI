package com.messalas.omniapi.api.rest;

import com.messalas.omniapi.model.dto.BookDTO;
import com.messalas.omniapi.model.dto.UserDetails;
import com.messalas.omniapi.service.BorrowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rest")
public class BorrowRESTController {

    private final BorrowService borrowService;

    @Autowired
    public BorrowRESTController(BorrowService borrowService) {
        this.borrowService = borrowService;
    }

    @PostMapping("/books/{id}/borrow")
    public ResponseEntity<Void> borrowBook(
            @PathVariable Long id,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @AuthenticationPrincipal Jwt jwt) {
        UserDetails user = UserDetails.builder().username(jwt.getSubject()).build();
        BookDTO book = BookDTO.builder().id(id).build();
        borrowService.borrowBook(user, book, idempotencyKey);
        return ResponseEntity.ok().build();
    }

}
