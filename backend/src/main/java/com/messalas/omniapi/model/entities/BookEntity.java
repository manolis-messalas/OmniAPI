package com.messalas.omniapi.model.entities;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "book")
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class BookEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    private Long version;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String publicationYear;

    @ManyToOne
    @JoinColumn(name = "author_id")
    private AuthorEntity authorEntity;

    private Integer remainingBooks;

    public BookEntity(String name, String publicationYear, AuthorEntity authorEntity) {
        this.name = name;
        this.publicationYear = publicationYear;
        this.authorEntity = authorEntity;
    }
}
