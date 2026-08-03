package com.messalas.omniapi.api.soap;

import bookshelf.generated.*;
import com.messalas.omniapi.exceptions.BookServiceException;
import com.messalas.omniapi.exceptions.BookValidationException;
import com.messalas.omniapi.exceptions.OptimisticLockConflictException;
import com.messalas.omniapi.model.dto.BookAuthorDTO;
import com.messalas.omniapi.model.dto.BookDTO;
import com.messalas.omniapi.service.BookService;
import com.messalas.omniapi.service.IdempotencyService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;

import java.util.List;
import java.util.stream.Collectors;

@Endpoint
public class BookSOAPController {

    private static final String NAMESPACE_URI = "http://spring.io/guides/gs-producing-web-service";

    private static final Logger log = LoggerFactory.getLogger(BookSOAPController.class);

    private final BookService bookService;
    private final IdempotencyService idempotencyService;

    @Autowired
    public BookSOAPController(BookService bookService, IdempotencyService idempotencyService) {
        this.bookService = bookService;
        this.idempotencyService = idempotencyService;
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "CreateBookAuthorRequest")
    @ResponsePayload
    public CreateBookAuthorResponse createBookAuthor(@RequestPayload CreateBookAuthorRequest request) {
        String key = request.getIdempotencyKey();
        if (key == null || key.isBlank()) {
            throw new BookValidationException("Idempotency-Key is required");
        }
        idempotencyService.registerKey(key);
        CreateBookAuthorResponse response = new CreateBookAuthorResponse();
        try {
            bookshelf.generated.BookAuthorDTO requestBookAuthorDTO = request.getBookAuthorDTO();
            BookAuthorDTO newBookAuthor = new BookAuthorDTO(
                    requestBookAuthorDTO.getBookName(), requestBookAuthorDTO.getDateOfBirth(),
                    requestBookAuthorDTO.getCountryOfOrigin(), requestBookAuthorDTO.getAuthorName(),
                    requestBookAuthorDTO.getPublicationYear(), requestBookAuthorDTO.getRemainingBooks()
            );
            bookService.saveBookAuthor(newBookAuthor);
            response.setSuccess(true);
        } catch (Exception e) {
            System.err.println("Error saving book and author information:" + e.getMessage());
            idempotencyService.deleteKey(key);
            response.setSuccess(false);
        }
        return response;
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "CreateBookRequest")
    @ResponsePayload
    public CreateBookResponse createBook(@RequestPayload CreateBookRequest request) {
        String key = request.getIdempotencyKey();
        if (key == null || key.isBlank()) {
            throw new BookValidationException("Idempotency-Key is required");
        }
        idempotencyService.registerKey(key);
        try {
            bookshelf.generated.Book requestBook = request.getBook();
            com.messalas.omniapi.model.dto.AuthorDTO authorDTO = com.messalas.omniapi.model.dto.AuthorDTO.builder()
                    .authorName(requestBook.getAuthorName())
                    .build();

            BookDTO newBook = BookDTO.builder()
                    .bookName(requestBook.getName())
                    .publicationYear(requestBook.getPublicationYear())
                    .authorDTO(authorDTO)
                    .remainingBooks(requestBook.getRemainingBooks())
                    .build();

            Long bookId = bookService.saveBook(newBook);
            CreateBookResponse response = new CreateBookResponse();
            response.setBookId(bookId);
            response.setMessage("SUCCESS");
            return response;
        } catch (IllegalArgumentException e) {
            idempotencyService.deleteKey(key);
            throw new BookValidationException("Validation failed: " + e.getMessage());
        } catch (Exception e) {
            log.error("Failed to create book", e);
            idempotencyService.deleteKey(key);
            throw new BookServiceException("Internal server error");
        }
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "UpdateBookRequest")
    @ResponsePayload
    public UpdateBookResponse updateBook(@RequestPayload UpdateBookRequest request) {
        try {
            bookshelf.generated.Book requestBook = request.getBook();
            com.messalas.omniapi.model.dto.AuthorDTO authorDTO = com.messalas.omniapi.model.dto.AuthorDTO.builder()
                    .authorName(requestBook.getAuthorName())
                    .build();
            BookDTO bookDTO = BookDTO.builder()
                    .version(requestBook.getVersion())
                    .bookName(requestBook.getName())
                    .publicationYear(requestBook.getPublicationYear())
                    .authorDTO(authorDTO)
                    .remainingBooks(requestBook.getRemainingBooks())
                    .build();
            BookDTO updated = bookService.updateBook(requestBook.getId(), bookDTO);
            UpdateBookResponse response = new UpdateBookResponse();
            response.setBook(mapBookDTOToRequestDTO(updated));
            return response;
        } catch (OptimisticLockConflictException e) {
            throw e;
        } catch (IllegalArgumentException e) {
            throw new BookValidationException("Validation failed: " + e.getMessage());
        } catch (Exception e) {
            log.error("Failed to update book", e);
            throw new BookServiceException("Internal server error");
        }
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "DeleteBookRequest")
    @ResponsePayload
    public DeleteBookResponse deleteBook(@RequestPayload DeleteBookRequest request){
        DeleteBookResponse response = new DeleteBookResponse();
        try{
            Long bookId = request.getBookId();
            bookService.deleteBook(bookId);
            response.setStatus(true);
        } catch (Exception e){
            System.err.println("Error deleting book :" + e.getMessage());
            response.setStatus(false);
        }
        return response;
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "GetBooksRequest")
    @ResponsePayload
    public GetBooksResponse getBooks(@RequestPayload GetBooksRequest request) {
        GetBooksResponse response = new GetBooksResponse();

        try {
            List<BookDTO> books = bookService.getAllBooks();

            response.getBooks().addAll(mapBookDTOsToRequestDTOs(books));

        } catch (Exception e) {
            log.error("Error fetching books", e);
        }

        return response;
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "GetBookRequest")
    @ResponsePayload
    public GetBookResponse getBook(@RequestPayload GetBookRequest request) {
        GetBookResponse response = new GetBookResponse();

        try{
            BookDTO bookDTO = bookService.findBookByName(request.getName());
            ResponseEntity.ok(mapBookDTOToRequestDTO(bookDTO));
        } catch (Exception e) {
            log.error("Error fetching book", e);
        }

        return response;
    }

    public Book mapBookDTOToRequestDTO(com.messalas.omniapi.model.dto.BookDTO bookDTO){
        Book soapBook = new Book();
        soapBook.setId(bookDTO.getId());
        soapBook.setVersion(bookDTO.getVersion());
        soapBook.setName(bookDTO.getBookName());
        soapBook.setPublicationYear(bookDTO.getPublicationYear());
        soapBook.setAuthorName(bookDTO.getAuthorDTO().getAuthorName());
        soapBook.setRemainingBooks(bookDTO.getRemainingBooks());
        return soapBook;
    }

    public List<Book> mapBookDTOsToRequestDTOs(List<BookDTO> bookDTOs) {
        return bookDTOs.stream()
                .map(bookDTO -> {
                    Book soapBook = new Book();
                    soapBook.setId(bookDTO.getId());
                    soapBook.setVersion(bookDTO.getVersion());
                    soapBook.setName(bookDTO.getBookName());
                    soapBook.setPublicationYear(bookDTO.getPublicationYear());
                    soapBook.setAuthorName(bookDTO.getAuthorDTO().getAuthorName());
                    soapBook.setRemainingBooks(bookDTO.getRemainingBooks());
                    return soapBook;
                })
                .collect(Collectors.toList());
    }
}
