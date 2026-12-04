package com.uncamporojo.hipatia.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.PropertyName
import com.uncamporojo.hipatia.domain.library.BookRatingKey
import com.uncamporojo.hipatia.ui.model.BookListVisibility
import com.uncamporojo.hipatia.ui.model.BookUiModel
import com.uncamporojo.hipatia.ui.model.ClubRole
import com.uncamporojo.hipatia.ui.model.ClubUiActions
import com.uncamporojo.hipatia.ui.model.ShowcaseBookUiModel
import com.uncamporojo.hipatia.ui.model.UserBookListUiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth
import java.util.Date

class FirestoreModelsClubTest {

    @Test
    fun clubDocument_hasArchivedFlagWithFirestorePropertyNameAndLastRemovedUid() {
        val defaultClub = ClubDocument(id = "club_1", name = "Club Hipatia")
        assertFalse(defaultClub.isArchived)
        assertNull(defaultClub.lastRemovedMemberUid)

        val archivedClub = ClubDocument(
            id = "club_2",
            name = "Club Archivo",
            isArchived = true,
            lastRemovedMemberUid = "uid_removed"
        )
        assertTrue(archivedClub.isArchived)
        assertEquals("uid_removed", archivedClub.lastRemovedMemberUid)

        val getter = ClubDocument::class.java.getMethod("isArchived")
        val propertyName = getter.getAnnotation(PropertyName::class.java)
        assertNotNull(propertyName)
        assertEquals("isArchived", propertyName?.value)
    }

    @Test
    fun clubBookDocument_toUiModel_propagatesClubStatusRatingsAndProgressMaps() {
        val doc = ClubBookDocument(
            id = "book_1",
            title = "Ficciones",
            author = "Jorge Luis Borges",
            status = "CURRENT",
            progressByUser = mapOf("uid_1" to 0.75f, "uid_2" to 0.25f),
            ratingsByUser = mapOf("uid_1" to 4.5f, "uid_2" to 5.0f)
        )

        val uiForUser1 = doc.toUiModel(currentUid = "uid_1")
        assertEquals("CURRENT", uiForUser1.clubStatus)
        assertEquals(4.5f, uiForUser1.userRating!!, 0.001f)
        assertEquals(2, uiForUser1.ratingsCount)
        assertEquals(mapOf("uid_1" to 4.5f, "uid_2" to 5.0f), uiForUser1.ratingsByUser)
        assertEquals(mapOf("uid_1" to 0.75f, "uid_2" to 0.25f), uiForUser1.progressByUser)
        assertEquals(4.8f, uiForUser1.clubRating!!, 0.05f)

        val uiForGuest = doc.toUiModel(currentUid = null)
        assertNull(uiForGuest.userRating)
        assertEquals(2, uiForGuest.ratingsCount)

        val defaultBook = BookUiModel(
            id = "b0",
            title = "Título",
            author = "Autor",
            genre = "Ensayo",
            synopsis = "Sinopsis",
            pages = 100
        )
        assertNull(defaultBook.clubStatus)
        assertNull(defaultBook.userRating)
        assertEquals(0, defaultBook.ratingsCount)
        assertTrue(defaultBook.ratingsByUser.isEmpty())
        assertTrue(defaultBook.progressByUser.isEmpty())
    }

    @Test
    fun pollDocument_toUiModel_propagatesIsOpenProposalsAndOptionMetadata() {
        val expectedRatingKey = BookRatingKey.from("", "Piranesi", "Susanna Clarke")
        val pollDoc = PollDocument(
            id = "poll_1",
            title = "Lectura de Diciembre",
            deadlineLabel = "Cierra el domingo",
            isOpen = false,
            options = listOf(
                PollOptionEmbedded(
                    id = "opt_1",
                    bookId = "book_piranesi",
                    title = "Piranesi",
                    author = "Susanna Clarke",
                    pages = 272,
                    proposedByUid = "uid_1",
                    coverUrl = "https://example.com/piranesi.jpg",
                    ratingKey = ""
                ),
                PollOptionEmbedded(
                    id = "opt_2",
                    bookId = "book_babel",
                    title = "Babel",
                    author = "R. F. Kuang",
                    pages = 544,
                    proposedByUid = "uid_2",
                    coverUrl = null,
                    ratingKey = "custom_key_babel"
                )
            ),
            votesByUser = mapOf("uid_2" to "opt_1"),
            proposalsByUser = mapOf("uid_1" to 1, "uid_2" to 2)
        )

        val uiModel = pollDoc.toUiModel(currentUid = "uid_2")
        assertFalse(uiModel.isOpen)
        assertEquals(2, uiModel.proposalsUsedByCurrentUser)
        assertEquals("opt_1", uiModel.selectedOptionId)

        val opt1 = uiModel.options.first { it.id == "opt_1" }
        assertEquals("uid_1", opt1.proposedByUid)
        assertEquals("https://example.com/piranesi.jpg", opt1.coverUrl)
        assertEquals("https://example.com/piranesi.jpg", opt1.book.coverUrl)
        assertEquals(expectedRatingKey, opt1.ratingKey)

        val opt2 = uiModel.options.first { it.id == "opt_2" }
        assertEquals("uid_2", opt2.proposedByUid)
        assertNull(opt2.coverUrl)
        assertEquals("custom_key_babel", opt2.ratingKey)

        val uiNoUser = pollDoc.toUiModel(currentUid = null)
        assertEquals(0, uiNoUser.proposalsUsedByCurrentUser)
    }

    @Test
    fun thoughtDocument_toUiModel_computesRelativeTimeLikedAndEditedFlags() {
        val twoHoursAgo = Timestamp(Date(System.currentTimeMillis() - 2L * 60L * 60L * 1000L))
        val editedTimestamp = Timestamp(Date(System.currentTimeMillis() - 10L * 60L * 1000L))

        val docWithTimestamp = ThoughtDocument(
            id = "th_1",
            authorUid = "uid_author",
            authorName = "Elena",
            authorInitials = "EL",
            authorRole = ClubRole.SUPERVISOR.name,
            timeLabel = "Etiqueta antigua",
            bookTitle = "Piranesi",
            chapterLabel = "Cap. 3",
            thoughtText = "Gran atmósfera",
            likedByUids = listOf("uid_author", "uid_reader"),
            commentsCount = 4,
            lastCommentId = "cmt_4",
            createdAt = twoHoursAgo,
            editedAt = editedTimestamp
        )

        val uiLiked = docWithTimestamp.toUiModel(currentUid = "uid_reader")
        assertEquals("uid_author", uiLiked.authorUid)
        assertTrue(uiLiked.isLikedByCurrentUser)
        assertTrue(uiLiked.isEdited)
        assertEquals("Hace 2 h", uiLiked.timeAgo)
        assertEquals(ClubRole.SUPERVISOR, uiLiked.authorRole)
        assertEquals("cmt_4", docWithTimestamp.lastCommentId)

        val uiDefault = docWithTimestamp.toUiModel()
        assertFalse(uiDefault.isLikedByCurrentUser)

        val now = System.currentTimeMillis()
        val justNowThought = docWithTimestamp.copy(createdAt = Timestamp(Date(now - 10_000L)))
        assertEquals("Ahora mismo", justNowThought.toUiModel().timeAgo)

        val oneDayAgoThought = docWithTimestamp.copy(createdAt = Timestamp(Date(now - 26L * 60L * 60L * 1000L)))
        assertEquals("Hace 1 día", oneDayAgoThought.toUiModel().timeAgo)

        val tenDaysAgoThought = docWithTimestamp.copy(createdAt = Timestamp(Date(now - 10L * 24L * 60L * 60L * 1000L)))
        assertFalse(tenDaysAgoThought.toUiModel().timeAgo.startsWith("Hace"))

        val docWithoutTimestamp = ThoughtDocument(
            id = "th_2",
            authorUid = "uid_author",
            authorName = "Marco",
            authorInitials = "MA",
            timeLabel = "Ayer",
            thoughtText = "Sin timestamp aún",
            createdAt = null,
            editedAt = null
        )
        val uiFallback = docWithoutTimestamp.toUiModel(currentUid = "uid_reader")
        assertEquals("Ayer", uiFallback.timeAgo)
        assertFalse(uiFallback.isLikedByCurrentUser)
        assertFalse(uiFallback.isEdited)
    }

    @Test
    fun clubEventDocument_toUiModel_preservesOrInfersYearMonth() {
        val explicit = ClubEventDocument(
            id = "evt_1",
            yearMonth = "2027-02",
            dayOfMonth = 14,
            monthLabel = "Febrero",
            title = "Tertulia"
        ).toUiModel()
        assertEquals("2027-02", explicit.yearMonth)

        val inferredFromDefaultNull = ClubEventDocument(
            id = "evt_2",
            dayOfMonth = 20,
            monthLabel = "Noviembre",
            title = "Meta de lectura"
        ).toUiModel()
        val expectedYear = YearMonth.now().year
        assertEquals("$expectedYear-11", inferredFromDefaultNull.yearMonth)

        val inferredFromBlank = ClubEventDocument(
            id = "evt_3",
            yearMonth = "",
            dayOfMonth = 5,
            monthLabel = "Marzo",
            title = "Lectura inicial"
        ).toUiModel()
        assertEquals("$expectedYear-03", inferredFromBlank.yearMonth)
    }

    @Test
    fun newMultiClubRatingAndCommentDocuments_mapToUiModels() {
        val membershipDoc = UserClubMembershipDocument(
            clubId = "club_alpha",
            clubName = "Lectores Nocturnos",
            inviteCode = "NOCT-1234",
            role = "ADMIN"
        )
        val membershipUi = membershipDoc.toUiModel()
        assertEquals("club_alpha", membershipUi.clubId)
        assertEquals("Lectores Nocturnos", membershipUi.clubName)
        assertEquals("NOCT-1234", membershipUi.inviteCode)
        assertEquals(ClubRole.ADMIN, membershipUi.role)

        val updatedDate = Date(1_730_000_000_000L)
        val ratingDoc = UserBookRatingDocument(
            ratingKey = "md5_8f9c2e1b4a7d6e5f3c2b1a0987654321",
            bookId = "book_123",
            title = "Pedro Páramo",
            author = "Juan Rulfo",
            coverUrl = "https://example.com/paramo.jpg",
            rating = 4.6f,
            updatedAt = Timestamp(updatedDate)
        )
        val ratingUi = ratingDoc.toUiModel()
        assertEquals("md5_8f9c2e1b4a7d6e5f3c2b1a0987654321", ratingUi.ratingKey)
        assertEquals("book_123", ratingUi.bookId)
        assertEquals("Pedro Páramo", ratingUi.title)
        assertEquals("Juan Rulfo", ratingUi.author)
        assertEquals("https://example.com/paramo.jpg", ratingUi.coverUrl)
        assertEquals(4.5f, ratingUi.rating, 0.001f)
        assertEquals(updatedDate.time, ratingUi.updatedAtMs)

        val fiveMinutesAgo = Timestamp(Date(System.currentTimeMillis() - 5L * 60L * 1000L))
        val commentDoc = ThoughtCommentDocument(
            id = "cmt_1",
            authorUid = "uid_2",
            authorName = "Sofía",
            authorInitials = "SO",
            authorRole = "SUPERVISOR",
            text = "Totalmente de acuerdo con ese capítulo.",
            createdAt = fiveMinutesAgo
        )
        val commentUi = commentDoc.toUiModel()
        assertEquals("cmt_1", commentUi.id)
        assertEquals("uid_2", commentUi.authorUid)
        assertEquals("Sofía", commentUi.authorName)
        assertEquals("SO", commentUi.authorInitials)
        assertEquals(ClubRole.SUPERVISOR, commentUi.authorRole)
        assertEquals("Totalmente de acuerdo con ese capítulo.", commentUi.text)
        assertEquals("Hace 5 min", commentUi.timeAgo)
    }

    @Test
    fun clubUiActions_providesDefaultNoOpCallbacksAndAcceptsCustomHandlers() {
        var switchedClubId: String? = null
        var ratedScore: Float? = null
        var ratedNote: String? = null
        var deletedBookId: String? = null
        var createdListName: String? = null
        var toggledListId: String? = null
        val actions = ClubUiActions(
            onSwitchClub = { switchedClubId = it },
            onRateBook = { _, rating, reviewNote ->
                ratedScore = rating
                ratedNote = reviewNote
            },
            onDeleteBookRating = { deletedBookId = it.id },
            onCreateBookList = { name, _, _, _ -> createdListName = name },
            onToggleBookInList = { listId, _ -> toggledListId = listId }
        )
        val sampleBook = BookUiModel(
            id = "b1",
            title = "Dune",
            author = "Frank Herbert",
            genre = "Ciencia ficción",
            synopsis = "Arrakis",
            pages = 600
        )
        actions.onSwitchClub("club_99")
        actions.onRateBook(sampleBook, 4.5f, "Obra maestra")
        actions.onDeleteBookRating(sampleBook)
        actions.onCreateBookList("Pendientes", "", BookListVisibility.PRIVATE, null)
        actions.onUpdateBookList("list_1", "Pendientes", "Desc", BookListVisibility.CLUB, "club_99")
        actions.onDeleteBookList("list_1")
        actions.onToggleBookInList("list_future_reads", sampleBook)
        actions.onLeaveClub()
        assertEquals("club_99", switchedClubId)
        assertEquals(4.5f, ratedScore!!, 0.001f)
        assertEquals("Obra maestra", ratedNote)
        assertEquals("b1", deletedBookId)
        assertEquals("Pendientes", createdListName)
        assertEquals("list_future_reads", toggledListId)
    }

    @Test
    fun ratingAndClubBookDocuments_mapReviewNotesWithBackwardCompatibility() {
        val ratingDocWithNote = UserBookRatingDocument(
            ratingKey = "rk_1",
            bookId = "book_1",
            title = "Rayuela",
            author = "Julio Cortázar",
            rating = 5.0f,
            reviewNote = "Lectura imprescindible"
        )
        assertEquals("Lectura imprescindible", ratingDocWithNote.toUiModel().reviewNote)

        val legacyRatingDoc = UserBookRatingDocument(
            ratingKey = "rk_2",
            bookId = "book_2",
            title = "Bestiario",
            author = "Julio Cortázar",
            rating = 4.0f
        )
        assertEquals("", legacyRatingDoc.toUiModel().reviewNote)

        val clubBookDoc = ClubBookDocument(
            id = "book_1",
            title = "Rayuela",
            author = "Julio Cortázar",
            ratingsByUser = mapOf("uid_1" to 5.0f, "uid_2" to 4.0f),
            reviewNotesByUser = mapOf("uid_1" to "Inolvidable")
        )
        val uiUser1 = clubBookDoc.toUiModel(currentUid = "uid_1")
        assertEquals(mapOf("uid_1" to "Inolvidable"), uiUser1.reviewNotesByUser)
        assertEquals("Inolvidable", uiUser1.userReviewNote)

        val uiUser2 = clubBookDoc.toUiModel(currentUid = "uid_2")
        assertEquals("", uiUser2.userReviewNote)

        val uiGuest = clubBookDoc.toUiModel(currentUid = null)
        assertEquals("", uiGuest.userReviewNote)
    }

    @Test
    fun userBookListDocument_toUiModel_mapsVisibilityItemsAndDefaultFlag() {
        val doc = UserBookListDocument(
            id = "list_future_reads",
            ownerUid = "uid_1",
            name = "Futuras lecturas",
            description = "Libros por leer",
            visibility = "CLUB",
            sharedClubId = "club_1",
            isDefaultFutureReads = true,
            items = listOf(
                BookListItemEmbedded(
                    ratingKey = "rk_1",
                    bookId = "book_1",
                    title = "Piranesi",
                    author = "Susanna Clarke",
                    coverUrl = "https://example.com/piranesi.jpg",
                    addedAtMs = 1_730_000_000_000L
                )
            )
        )
        val ui = doc.toUiModel()
        assertEquals("list_future_reads", ui.id)
        assertEquals("uid_1", ui.ownerUid)
        assertEquals("Futuras lecturas", ui.name)
        assertEquals("Libros por leer", ui.description)
        assertEquals(BookListVisibility.CLUB, ui.visibility)
        assertEquals("club_1", ui.sharedClubId)
        assertTrue(ui.isDefaultFutureReads)
        assertEquals(1, ui.items.size)
        assertEquals("rk_1", ui.items.first().ratingKey)
        assertEquals("Piranesi", ui.items.first().title)
        assertEquals(1_730_000_000_000L, ui.items.first().addedAtMs)

        assertEquals(BookListVisibility.PRIVATE, BookListVisibility.fromWireName(null))
        assertEquals(BookListVisibility.PRIVATE, BookListVisibility.fromWireName("UNKNOWN"))
        assertEquals(BookListVisibility.PUBLIC, BookListVisibility.fromWireName("public"))

        val getter = UserBookListDocument::class.java.getMethod("isDefaultFutureReads")
        val propertyName = getter.getAnnotation(PropertyName::class.java)
        assertNotNull(propertyName)
        assertEquals("isDefaultFutureReads", propertyName?.value)
    }

    @Test
    fun userDocument_toUiModel_mapsPhotoUrlBioAndShowcaseBooks() {
        val doc = UserDocument(
            uid = "uid_1",
            email = "elena@hipatia.app",
            handle = "elena.lee",
            displayName = "Elena",
            initials = "EL",
            photoUrl = "https://example.com/avatar.jpg",
            bio = "Lectora de ciencia ficción y ensayo.",
            showcaseBooks = listOf(
                ShowcaseBookEmbedded(
                    ratingKey = "rk_1",
                    bookId = "book_1",
                    title = "Dune",
                    author = "Frank Herbert",
                    coverUrl = "https://example.com/dune.jpg"
                ),
                ShowcaseBookEmbedded(
                    ratingKey = "rk_2",
                    bookId = "book_2",
                    title = "Piranesi",
                    author = "Susanna Clarke",
                    coverUrl = "   "
                )
            )
        )

        val ui = doc.toUiModel()
        assertEquals("uid_1", ui.uid)
        assertEquals("Elena", ui.name)
        assertEquals("@elena.lee", ui.handle)
        assertEquals("https://example.com/avatar.jpg", ui.photoUrl)
        assertEquals("Lectora de ciencia ficción y ensayo.", ui.bio)
        assertEquals(2, ui.showcaseBooks.size)
        assertEquals("Dune", ui.showcaseBooks[0].title)
        assertEquals("https://example.com/dune.jpg", ui.showcaseBooks[0].coverUrl)
        assertNull(ui.showcaseBooks[1].coverUrl)

        val defaultUi = UserDocument(uid = "uid_2", photoUrl = " ").toUiModel()
        assertNull(defaultUi.photoUrl)
        assertEquals("", defaultUi.bio)
        assertTrue(defaultUi.showcaseBooks.isEmpty())
    }

    @Test
    fun publicProfileDocument_toUiModel_mapsFieldsAndSharedListsWithoutEmail() {
        val sharedList = UserBookListUiModel(
            id = "list_pub_1",
            ownerUid = "uid_1",
            name = "Favoritos",
            visibility = BookListVisibility.PUBLIC
        )
        val doc = PublicProfileDocument(
            uid = "uid_1",
            displayName = "Elena",
            handle = "elena.lee",
            initials = "EL",
            photoUrl = "https://example.com/avatar.jpg",
            bio = "Amante de los clásicos.",
            showcaseBooks = listOf(
                ShowcaseBookEmbedded(
                    ratingKey = "rk_1",
                    bookId = "book_1",
                    title = "Ficciones",
                    author = "Jorge Luis Borges",
                    coverUrl = "https://example.com/ficciones.jpg"
                )
            ),
            unlockedBadgeIds = listOf("FIRST_BOOK", "CLUB_FOUNDER")
        )

        val ui = doc.toUiModel(sharedLists = listOf(sharedList))
        assertEquals("uid_1", ui.uid)
        assertEquals("Elena", ui.displayName)
        assertEquals("@elena.lee", ui.handle)
        assertEquals("EL", ui.initials)
        assertEquals("https://example.com/avatar.jpg", ui.photoUrl)
        assertEquals("Amante de los clásicos.", ui.bio)
        assertEquals(1, ui.showcaseBooks.size)
        assertEquals("Ficciones", ui.showcaseBooks.first().title)
        assertEquals(listOf("FIRST_BOOK", "CLUB_FOUNDER"), ui.unlockedBadgeIds)
        assertEquals(1, ui.sharedLists.size)
        assertEquals("Favoritos", ui.sharedLists.first().name)

        val fieldNames = PublicProfileDocument::class.java.declaredFields.map { it.name }
        assertFalse(fieldNames.contains("email"))
        assertFalse(fieldNames.contains("activeClubInviteCode"))

        val defaultUi = PublicProfileDocument(uid = "uid_3", handle = "@marco", photoUrl = "").toUiModel()
        assertEquals("Lector de Hipatia", defaultUi.displayName)
        assertEquals("@marco", defaultUi.handle)
        assertNull(defaultUi.photoUrl)
        assertTrue(defaultUi.sharedLists.isEmpty())

        var updatedName: String? = null
        var openedUid: String? = null
        var showcaseCount = 0
        val profileActions = ClubUiActions(
            onUpdateProfile = { name, _, _ -> updatedName = name },
            onUpdateShowcaseBooks = { showcaseCount = it.size },
            onOpenPublicProfile = { openedUid = it }
        )
        profileActions.onUpdateProfile("Elena", "Bio", "elena")
        profileActions.onUpdateShowcaseBooks(
            listOf(ShowcaseBookUiModel("rk_1", "book_1", "Ficciones", "Borges"))
        )
        profileActions.onUploadAvatarUri("content://avatar")
        profileActions.onOpenPublicProfile("uid_1")
        profileActions.onClosePublicProfile()
        assertEquals("Elena", updatedName)
        assertEquals(1, showcaseCount)
        assertEquals("uid_1", openedUid)
    }
}
