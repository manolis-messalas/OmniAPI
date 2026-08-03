package com.messalas.omniapi.service;

import com.messalas.omniapi.exceptions.BookNotAvailableException;
import com.messalas.omniapi.model.dto.BookDTO;
import com.messalas.omniapi.model.dto.UserDetails;
import com.messalas.omniapi.model.entities.BookEntity;
import com.messalas.omniapi.repository.BookRepository;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class BorrowService {

    private static final Logger log = LoggerFactory.getLogger(BorrowService.class);

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private IdempotencyService idempotencyService;

    /**
     * Borrows a book for a user, decrementing its remaining stock by one.
     * Idempotent via the same Idempotency-Key mechanism used by the create endpoints:
     * registering the key fails fast on a retry, so a repeated call with the same
     * key never decrements the stock twice. If the borrow fails for any other reason
     * the key is released so the caller can retry with the same key.
     */
    @Transactional
    public void borrowBook(UserDetails user, BookDTO book, String idempotencyKey) {
        if (user == null) {
            throw new IllegalArgumentException("user is required");
        }
        if (book == null || book.getId() == null) {
            throw new IllegalArgumentException("book id is required");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency-Key is required");
        }

        idempotencyService.registerKey(idempotencyKey);
        try {
            BookEntity bookEntity = bookRepository.findById(book.getId())
                    .orElseThrow(() -> new EntityNotFoundException("Book not found with ID: " + book.getId()));

            if (bookEntity.getRemainingBooks() == null || bookEntity.getRemainingBooks() <= 0) {
                throw new BookNotAvailableException(
                        "Book '" + bookEntity.getName() + "' has no remaining copies available");
            }

            bookEntity.setRemainingBooks(bookEntity.getRemainingBooks() - 1);
            bookRepository.save(bookEntity);
            log.info("User {} borrowed book '{}', {} copies remaining",
                    user.getUsername(), bookEntity.getName(), bookEntity.getRemainingBooks());
        } catch (Exception e) {
            idempotencyService.deleteKey(idempotencyKey);
            throw e;
        }
    }

}
