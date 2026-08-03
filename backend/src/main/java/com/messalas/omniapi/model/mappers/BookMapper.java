package com.messalas.omniapi.model.mappers;

import com.messalas.omniapi.model.dto.BookDTO;
import com.messalas.omniapi.model.entities.BookEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.factory.Mappers;

@Mapper(uses = {AuthorMapper.class})
public interface BookMapper {

    BookMapper INSTANCE = Mappers.getMapper(BookMapper.class);

    @Mapping(source = "id", target = "id")
    @Mapping(source = "version", target = "version")
    @Mapping(source = "name", target = "bookName")
    @Mapping(source = "publicationYear", target = "publicationYear")
    @Mapping(source = "authorEntity", target = "authorDTO")
    @Mapping(source = "remainingBooks", target = "remainingBooks")
    BookDTO bookEntityToBookDTO(BookEntity bookEntity);

    @Mapping(source = "id", target = "id")
    @Mapping(source = "version", target = "version")
    @Mapping(source = "bookName", target = "name")
    @Mapping(source = "publicationYear", target = "publicationYear")
    @Mapping(source = "authorDTO", target = "authorEntity")
    @Mapping(source = "remainingBooks", target = "remainingBooks")
    BookEntity bookDTOtoBookEntity(BookDTO bookDTO);

}
