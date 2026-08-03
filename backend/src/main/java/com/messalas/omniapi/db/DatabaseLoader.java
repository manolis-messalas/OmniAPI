package com.messalas.omniapi.db;

import com.messalas.omniapi.model.dto.BookAuthorDTO;
import com.messalas.omniapi.repository.BookRepository;
import com.messalas.omniapi.service.BookService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

@Configuration(proxyBeanMethods=false)
@Order(value = 2)
public class DatabaseLoader {

    private static final Logger log = LoggerFactory.getLogger(DatabaseLoader.class);

    /* We are using a functional interface because the CommandLineRunner
    has only one method that we have to override ( run() )
    so we can do that we the lambda expression*/
    private static final String BOOK_NAME = "On the Genealogy of Morals and Ecce Homo";

    @Bean
    CommandLineRunner initDatabase(BookService bookService, BookRepository bookRepository) {
        return args -> {
            if (bookRepository.findByName(BOOK_NAME).isPresent()) {
                log.info("'{}' already present, skipping Database Loader.", BOOK_NAME);
                return;
            }

            log.info("Populating data from Database Loader...");
            bookService.saveBookAuthor(
                    new BookAuthorDTO(
                            BOOK_NAME,
                            "1 July 1921",
                            "Germany",
                            "Walter Kaufmann",
                            "1989",
                            3
                    ));
        };
    }

}
