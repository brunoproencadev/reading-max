package br.com.readingmax.data

import br.com.readingmax.domain.Book
import br.com.readingmax.domain.Format

// Brazilian print records checked against BAU /v1/editions?isbn=… on 2027-01-01.
// The three unidentified records are controls. They must never borrow a title match.
internal val editionMatrix = listOf(
    Book(title = "O Sobrinho do Mago", isbn = "9786560050167", publisher = "HarperCollins Brasil"),
    Book(title = "O Leão, a Feiticeira e o Guarda-roupa", isbn = "9786555114744", publisher = "HarperCollins Brasil"),
    Book(title = "O Hobbit + pôster", isbn = "9788595084742", publisher = "HarperCollins Brasil"),
    Book(title = "O Hobbit – Capa Smaug", isbn = "9788595086081", publisher = "HarperCollins Brasil"),
    Book(title = "Dom Casmurro", isbn = "9788525406798", publisher = "L&PM"),
    Book(title = "A metamorfose", isbn = "9788571646858", publisher = "Companhia das Letras"),
    Book(title = "A ditadura envergonhada", isbn = "9788535902778", publisher = "Companhia das Letras"),
    Book(title = "1984", isbn = "9788535914849", publisher = "Companhia das Letras"),
    Book(title = "Leite derramado", isbn = "9788535914115", publisher = "Companhia das Letras"),
    Book(title = "Os cantos perdidos da Odisséia", isbn = "9788535919554", publisher = "Companhia das Letras"),
    Book(title = "Harry Potter e a Pedra Filosofal", isbn = "9788532511010", publisher = "Rocco"),
    Book(title = "Harry Potter e a Câmara Secreta", isbn = "9788532511669", publisher = "Rocco"),
    Book(title = "Harry Potter e a Câmara Secreta", isbn = "9788532530790", publisher = "Rocco"),
    Book(title = "A culpa é das estrelas", isbn = "9788580572261", publisher = "Intrínseca"),
    Book(title = "O sinal e o ruído", isbn = "9788580573466", publisher = "Intrínseca"),
    Book(title = "Cem anos de solidão", isbn = "9788501012074", publisher = "Record"),
    Book(title = "Os miseráveis", isbn = "9788544000007", publisher = "Martin Claret"),
    Book(title = "O morro dos ventos uivantes", isbn = "9788594318237", publisher = "Ciranda Cultural"),
    Book(title = "A mulher na janela", isbn = "9788580418323", publisher = "Arqueiro"),
    Book(title = "Ana Maria Machado – obra reunida", isbn = "9788520938683", publisher = "Nova Fronteira"),
    Book(title = "Pare de ganhar mal", isbn = "9788543107745", publisher = "Sextante"),
    Book(title = "Edição sem ISBN"),
    Book(title = "1984", author = "Autoria de teste"),
    Book(title = "O Hobbit", format = Format.DIGITAL),
)
