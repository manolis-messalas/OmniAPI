package com.messalas.omniapi.unit;

import com.messalas.omniapi.exceptions.BookNotAvailableException;
import com.messalas.omniapi.exceptions.DuplicateRequestException;
import com.messalas.omniapi.model.dto.BookDTO;
import com.messalas.omniapi.model.dto.UserDetails;
import com.messalas.omniapi.model.entities.BookEntity;
import com.messalas.omniapi.repository.BookRepository;
import com.messalas.omniapi.service.BorrowService;
import com.messalas.omniapi.service.IdempotencyService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class BorrowServiceTest {

    private static final Logger logger = LoggerFactory.getLogger(BorrowServiceTest.class);

    @Mock
    private BookRepository bookRepository;

    @Mock
    private IdempotencyService idempotencyService;

    @InjectMocks
    private BorrowService borrowService;

    private UserDetails testUser() {
        return UserDetails.builder().id(1L).username("test-borrower").role("USER").build();
    }

    private BookEntity availableBook() {
        BookEntity book = new BookEntity();
        book.setId(1L);
        book.setName("Test Book");
        book.setPublicationYear("2024");
        book.setRemainingBooks(3);
        return book;
    }

    @Test
    public void borrowBook_available_decrementsRemainingBooksAndSaves() {
        BookEntity book = availableBook();
        BookDTO bookDTO = BookDTO.builder().id(1L).build();

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));

        borrowService.borrowBook(testUser(), bookDTO, "key-1");

        ArgumentCaptor<BookEntity> savedCaptor = ArgumentCaptor.forClass(BookEntity.class);
        verify(bookRepository).save(savedCaptor.capture());
        assertEquals(2, savedCaptor.getValue().getRemainingBooks());
        verify(idempotencyService).registerKey("key-1");
        verify(idempotencyService, never()).deleteKey(any());

        logger.info("borrowBook_available_decrementsRemainingBooksAndSaves completed successfully");
    }

    @Test
    public void borrowBook_noRemainingBooks_throwsBookNotAvailableExceptionAndReleasesKey() {
        BookEntity book = availableBook();
        book.setRemainingBooks(0);
        BookDTO bookDTO = BookDTO.builder().id(1L).build();

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));

        BookNotAvailableException exception = assertThrows(
                BookNotAvailableException.class,
                () -> borrowService.borrowBook(testUser(), bookDTO, "key-2"));

        assertTrue(exception.getMessage().contains("Test Book"));
        verify(bookRepository, never()).save(any());
        verify(idempotencyService).registerKey("key-2");
        verify(idempotencyService).deleteKey("key-2");

        logger.info("borrowBook_noRemainingBooks_throwsBookNotAvailableExceptionAndReleasesKey completed successfully");
    }

    @Test
    public void borrowBook_nullRemainingBooks_throwsBookNotAvailableException() {
        BookEntity book = availableBook();
        book.setRemainingBooks(null);
        BookDTO bookDTO = BookDTO.builder().id(1L).build();

        when(bookRepository.findById(1L)).thenReturn(Optional.of(book));

        assertThrows(BookNotAvailableException.class,
                () -> borrowService.borrowBook(testUser(), bookDTO, "key-3"));

        verify(bookRepository, never()).save(any());
        verify(idempotencyService).deleteKey("key-3");

        logger.info("borrowBook_nullRemainingBooks_throwsBookNotAvailableException completed successfully");
    }

    @Test
    public void borrowBook_bookNotFound_throwsEntityNotFoundExceptionAndReleasesKey() {
        BookDTO bookDTO = BookDTO.builder().id(99L).build();

        when(bookRepository.findById(99L)).thenReturn(Optional.empty());

        EntityNotFoundException exception = assertThrows(
                EntityNotFoundException.class,
                () -> borrowService.borrowBook(testUser(), bookDTO, "key-4"));

        assertTrue(exception.getMessage().contains("99"));
        verify(idempotencyService).registerKey("key-4");
        verify(idempotencyService).deleteKey("key-4");

        logger.info("borrowBook_bookNotFound_throwsEntityNotFoundExceptionAndReleasesKey completed successfully");
    }

    @Test
    public void borrowBook_duplicateKey_throwsDuplicateRequestExceptionWithoutTouchingBook() {
        BookDTO bookDTO = BookDTO.builder().id(1L).build();

        doThrow(new DuplicateRequestException("Duplicate request: Idempotency-Key 'key-5' was already processed"))
                .when(idempotencyService).registerKey("key-5");

        assertThrows(DuplicateRequestException.class,
                () -> borrowService.borrowBook(testUser(), bookDTO, "key-5"));

        verify(bookRepository, never()).findById(any());
        verify(bookRepository, never()).save(any());
        // key was never actually registered by us, so it must not be deleted either
        verify(idempotencyService, never()).deleteKey(any());

        logger.info("borrowBook_duplicateKey_throwsDuplicateRequestExceptionWithoutTouchingBook completed successfully");
    }

    @Test
    public void borrowBook_missingIdempotencyKey_throwsIllegalArgumentExceptionBeforeRegistering() {
        BookDTO bookDTO = BookDTO.builder().id(1L).build();

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> borrowService.borrowBook(testUser(), bookDTO, " "));

        assertEquals("Idempotency-Key is required", exception.getMessage());
        verify(idempotencyService, never()).registerKey(any());
        verify(bookRepository, never()).findById(any());

        logger.info("borrowBook_missingIdempotencyKey_throwsIllegalArgumentExceptionBeforeRegistering completed successfully");
    }

    @Test
    public void borrowBook_nullUser_throwsIllegalArgumentException() {
        BookDTO bookDTO = BookDTO.builder().id(1L).build();

        assertThrows(IllegalArgumentException.class,
                () -> borrowService.borrowBook(null, bookDTO, "key-6"));

        verifyNoInteractions(idempotencyService);
        verifyNoInteractions(bookRepository);

        logger.info("borrowBook_nullUser_throwsIllegalArgumentException completed successfully");
    }

    @Test
    public void borrowBook_nullBookId_throwsIllegalArgumentException() {
        BookDTO bookDTO = BookDTO.builder().build();

        assertThrows(IllegalArgumentException.class,
                () -> borrowService.borrowBook(testUser(), bookDTO, "key-7"));

        verifyNoInteractions(idempotencyService);
        verifyNoInteractions(bookRepository);

        logger.info("borrowBook_nullBookId_throwsIllegalArgumentException completed successfully");
    }
}
