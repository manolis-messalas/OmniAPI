-- Insert authors
INSERT INTO author (NAME, DATE_OF_BIRTH, COUNTRY_OF_ORIGIN, VERSION)
VALUES
    ('Erich Fromm', '23 March 1900', 'German', 0),
    ('Bill Bryson', '8 December 1951', 'USA', 0),
    ('Fyodor Dostoevsky', '11 November 1821', 'Russia', 0),
    ('Konstantinos Kavafis', '29 April 1863', 'Greece', 0),
    ('Tim Marshall', '1 May 1959', 'UK', 0),
    ('Yuval Noah Harari', '24 February 1976', 'Israel', 0);

-- Insert books
INSERT INTO book (NAME, PUBLICATION_YEAR, AUTHOR_ID, REMAINING_BOOKS, VERSION)
VALUES
    ('The Fear of Freedom', '1941', 1, 3, 0),
    ('The Body', '2021', 2, 3, 0),
    ('Crime and Punishment', '1865', 3, 3, 0),
    ('The Poems', '1963', 4, 3, 0),
    ('Prisoners of Geography', '2015', 5, 3, 0),
    ('Sapiens: A Brief History of Humankind', '2015', 6, 3, 0);