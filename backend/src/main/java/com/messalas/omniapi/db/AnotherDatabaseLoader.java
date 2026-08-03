package com.messalas.omniapi.db;

import com.messalas.omniapi.model.dto.BookAuthorDTO;
import com.messalas.omniapi.repository.BookRepository;
import com.messalas.omniapi.service.BookService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(value = 1)
public class AnotherDatabaseLoader implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AnotherDatabaseLoader.class);

    private static final String BOOK_NAME = "The Art of Thinking Clearly";

    @Autowired
    private BookService bookService;
    @Autowired
    private BookRepository bookRepository;

    @Override
    public void run(String... args) throws Exception {
        if (bookRepository.findByName(BOOK_NAME).isPresent()) {
            log.info("'{}' already present, skipping Another Database Loader.", BOOK_NAME);
            return;
        }

        log.info("Populating data from Another Database Loader...");
        bookService.saveBookAuthor(
                new BookAuthorDTO(
                        BOOK_NAME,
                        "15 June 1966",
                        "Switzerland",
                        "Rolf Debolli",
                        "2014",
                        3
                ));
    }

}