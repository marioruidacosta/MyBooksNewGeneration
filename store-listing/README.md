# Google Play store listing

Texts for Play Console › Store presence › Main store listing, and the images to upload with them. Paste the texts
from `paste/` (one file per field and language), not from this page: this page wraps lines, and Play keeps every line
break it is given. `node store-listing/check-listing.mjs` checks the limits and writes `paste/` again.
The app itself is in English; the Portuguese listing says so.

## Images

| File | Play Console field |
|---|---|
| `icon-512.png` | App icon (512 × 512) |
| `feature-graphic-1024x500.png` | Feature graphic (1024 × 500) |
| `screenshots/01-home.png` … `07-year.png` | Phone screenshots (1080 × 1920), in this order |

The screenshots show the sample library of the screen tests, not anyone's real books. To make them again after a
change to the app: run the screen tests (`./gradlew :androidApp:testDebugUnitTest`), then open each page in
`source/` in a browser at 1080 × 1920 (or 1024 × 500) and save a screenshot, for example with headless
Edge or Chrome: `msedge --headless=new --hide-scrollbars --window-size=1080,1920 --screenshot=01-home.png source/01-home.html`.
Give each Edge run its own `--user-data-dir`, or some runs write nothing.

`icon-512.png` is the 3D owl, drawn by `python scripts/draw-owl.py`. When it changes, upload it to Play Console by
hand: nothing sends it there.

The reader's picture (`source/reader-phone.png`) can't come from the screen tests, which can't draw it. It is a
capture of a phone (`adb exec-out screencap -p`) with a free public-domain book open from the app's Classics, here
Pessoa's *O Banqueiro Anarquista*, and nothing of the library on screen.

## English (en-GB)

**App name** (30 max)

> Libravio

**Short description** (80 max)

> Your personal library: track your reading, read ebooks, keep quotes, scan books.

**Full description** (4000 max)

> Libravio is a personal library for the books you read, want to read and want to buy, on paper or as ebooks. It has
> no ads and no tracking. Sign in with your email and your library is kept in your account, on all your devices.
>
> TRACK YOUR READING
> • Shelves for Reading, To read, Read and To buy, sorted and searched the way you like
> • Progress by page or percentage, reading dates, scores and private notes
> • Tags, series, and the books you've lent out
>
> READ EBOOKS
> • Read EPUB and PDF books in the app, with bookmarks and your place kept
> • Highlight a passage and it becomes a quote
> • Have a book read aloud
> • Free classics from Project Gutenberg, ready to read
>
> QUOTES
> • Type them, photograph the page and keep the passage, or highlight them while reading
> • All your quotes in one place, searchable by words, book or author
> • Share a quote as a picture, with the book's cover
>
> ADD BOOKS FAST
> • Scan a barcode, or a whole pile of books in one go
> • Details and covers from Google Books, Open Library and the National Library of Portugal
> • Import and export your Goodreads library
>
> YOUR PHYSICAL LIBRARY
> • Draw the bookcases in your home and put each paper book on its shelf
> • A book's page tells you where it is
>
> YOUR READING YEAR
> • A yearly reading challenge that shows your pace
> • Statistics: books and pages per month, top authors and publishers
> • Your year in review, ready to share as a picture
> • A home-screen widget with your current book and your challenge
>
> DISCOVER
> • Suggestions based on your shelves
> • New books in Portugal: every month, by genre, author or publisher, with a monthly notification when your
>   authors have something new
> • Where to buy, in Portuguese bookshops
>
> ON ALL YOUR DEVICES
> • Your library stays in step with the Libravio website, on a computer or an iPhone
> • No connection? The app keeps working on your phone and syncs when you're back online
> • Join the community to share your reading with friends and see their activity, scores and reviews
>
> Your library is included in your phone's backup, and you can export it whenever you like.

**What's new** (first release, 500 max)

> First public release: shelves, reading progress and challenges, barcode scanning (one book or many), an ebook
> reader with highlights and read aloud, all your quotes shared as pictures, your physical library, statistics, year
> in review, a home-screen widget, new books in Portugal, and your account to sync with the website and an iPhone.

## Português (pt-PT)

**Nome da app**

> Libravio

**Descrição breve** (80 no máximo)

> A sua biblioteca pessoal: leituras, ebooks, citações e livros digitalizados.

**Descrição completa**

> O Libravio é uma biblioteca pessoal para os livros que lê, quer ler e quer comprar, em papel ou em ebook. Não tem
> anúncios nem rastreio. Entre com o seu email e a sua biblioteca fica guardada na sua conta, em todos os seus
> dispositivos. A aplicação está em inglês.
>
> ACOMPANHE AS SUAS LEITURAS
> • Estantes A ler, Para ler, Lidos e Para comprar, ordenadas e pesquisadas como preferir
> • Progresso por página ou percentagem, datas de leitura, classificações e notas privadas
> • Etiquetas, séries e os livros que emprestou
>
> LEIA EBOOKS
> • Leia livros EPUB e PDF na aplicação, com marcadores e o sítio onde ficou
> • Sublinhe um excerto e ele fica guardado como citação
> • Ouça um livro em voz alta
> • Clássicos gratuitos do Projeto Gutenberg, prontos a ler
>
> CITAÇÕES
> • Escreva-as, fotografe a página e guarde o excerto, ou sublinhe-as enquanto lê
> • Todas as suas citações num só sítio, pesquisáveis por palavras, livro ou autor
> • Partilhe uma citação como imagem, com a capa do livro
>
> ADICIONE LIVROS DEPRESSA
> • Leia o código de barras de um livro, ou de uma pilha de livros de seguida
> • Dados e capas do Google Books, Open Library e Biblioteca Nacional de Portugal
> • Importe e exporte a sua biblioteca do Goodreads
>
> A SUA BIBLIOTECA FÍSICA
> • Desenhe as estantes da sua casa e ponha cada livro em papel na sua prateleira
> • A página de um livro diz-lhe onde ele está
>
> O SEU ANO DE LEITURAS
> • Um desafio de leitura anual que mostra o seu ritmo
> • Estatísticas: livros e páginas por mês, autores e editoras mais lidos
> • O resumo do seu ano, pronto a partilhar como imagem
> • Um widget no ecrã principal com o livro que está a ler e o seu desafio
>
> DESCUBRA
> • Sugestões com base nas suas estantes
> • Novidades em Portugal: os livros novos de cada mês, por género, autor ou editora, com uma notificação mensal
>   quando os seus autores têm livro novo
> • Onde comprar, em livrarias portuguesas
>
> EM TODOS OS SEUS DISPOSITIVOS
> • A biblioteca fica igual no site do Libravio, no computador ou num iPhone
> • Sem ligação? A aplicação continua a funcionar no telemóvel e sincroniza quando voltar a ter rede
> • Junte-se à comunidade para partilhar as suas leituras com amigos e ver a atividade, as classificações e as
>   críticas deles
>
> A sua biblioteca entra na cópia de segurança do telemóvel, e pode exportá-la sempre que quiser.

**Novidades**

> Primeira versão pública: estantes, progresso e desafios de leitura, leitura de códigos de barras (um livro ou
> vários), leitor de ebooks com sublinhados e leitura em voz alta, todas as suas citações partilhadas como imagem, a
> sua biblioteca física, estatísticas, resumo do ano, widget, Novidades em Portugal e a sua conta para sincronizar com
> o site e um iPhone.

## Other Play Console answers

- Category: Books & Reference. Tags: reading, books, library.
- Contact email: mario.rui.dacosta@gmail.com. Website: https://marioruidacosta.github.io/MyBooksNewGeneration/
- Privacy policy: https://marioruidacosta.github.io/MyBooksNewGeneration/privacy.html
- Data safety and account deletion: see [../docs/play-release.md](../docs/play-release.md).
