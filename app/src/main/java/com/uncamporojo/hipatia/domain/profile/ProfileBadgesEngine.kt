package com.uncamporojo.hipatia.domain.profile

enum class BadgeCategory(val label: String) {
    READING("Lectura"),
    CRITIC("Crítica"),
    CLUB("Club"),
    LISTS("Listas"),
    CONSTANCY("Constancia")
}

enum class HipatiaBadgeId {
    FIRST_BOOK,
    READER_5,
    READER_15,
    READER_30,
    FIRST_RATING,
    CRITIC_5,
    CRITIC_15,
    REVIEW_AUTHOR_5,
    CLUB_MEMBER,
    MULTI_CLUB,
    CLUB_FOUNDER,
    THOUGHT_SHARER,
    LIST_CURATOR,
    LIST_ARCHITECT_3,
    SHOWCASE_CURATOR,
    THOUGHT_CONVERSATIONALIST_5,
    PROFILE_COMPLETE,
    COLLECTOR_10_LISTED
}

data class ProfileBadgeSpec(
    val id: HipatiaBadgeId,
    val title: String,
    val description: String,
    val unlocked: Boolean,
    val category: BadgeCategory = BadgeCategory.READING
)

object ProfileBadgesEngine {
    fun evaluate(
        booksReadCount: Int,
        ratingsCount: Int,
        thoughtsSharedCount: Int,
        listsCount: Int,
        isClubAdminInAny: Boolean,
        writtenReviewsCount: Int = 0,
        clubsCount: Int = if (isClubAdminInAny) 1 else 0,
        showcaseCount: Int = 0,
        totalListedBooksCount: Int = 0,
        hasCustomProfile: Boolean = false
    ): List<ProfileBadgeSpec> = listOf(
        // Lectura
        ProfileBadgeSpec(
            id = HipatiaBadgeId.FIRST_BOOK,
            title = "Primer libro",
            description = "Completa la lectura de tu primer libro.",
            unlocked = booksReadCount >= 1,
            category = BadgeCategory.READING
        ),
        ProfileBadgeSpec(
            id = HipatiaBadgeId.READER_5,
            title = "Lector constante",
            description = "Termina al menos 5 libros en tu biblioteca.",
            unlocked = booksReadCount >= 5,
            category = BadgeCategory.READING
        ),
        ProfileBadgeSpec(
            id = HipatiaBadgeId.READER_15,
            title = "Lector voraz",
            description = "Completa 15 lecturas registradas en tu historial.",
            unlocked = booksReadCount >= 15,
            category = BadgeCategory.READING
        ),
        ProfileBadgeSpec(
            id = HipatiaBadgeId.READER_30,
            title = "Biblioteca viviente",
            description = "Alcanza 30 libros leídos en Hipatia.",
            unlocked = booksReadCount >= 30,
            category = BadgeCategory.READING
        ),

        // Crítica y Reseñas
        ProfileBadgeSpec(
            id = HipatiaBadgeId.FIRST_RATING,
            title = "Primera opinión",
            description = "Valora tu primer libro con estrellas.",
            unlocked = ratingsCount >= 1,
            category = BadgeCategory.CRITIC
        ),
        ProfileBadgeSpec(
            id = HipatiaBadgeId.CRITIC_5,
            title = "Voz crítica",
            description = "Valora o reseña 5 libros.",
            unlocked = ratingsCount >= 5,
            category = BadgeCategory.CRITIC
        ),
        ProfileBadgeSpec(
            id = HipatiaBadgeId.CRITIC_15,
            title = "Gran cronista",
            description = "Valora o reseña 15 libros.",
            unlocked = ratingsCount >= 15,
            category = BadgeCategory.CRITIC
        ),
        ProfileBadgeSpec(
            id = HipatiaBadgeId.REVIEW_AUTHOR_5,
            title = "Pluma afilada",
            description = "Escribe al menos 5 reseñas con nota personal.",
            unlocked = writtenReviewsCount >= 5,
            category = BadgeCategory.CRITIC
        ),

        // Club y Comunidad
        ProfileBadgeSpec(
            id = HipatiaBadgeId.CLUB_MEMBER,
            title = "Lectura compartida",
            description = "Únete o crea tu primer club de lectura.",
            unlocked = clubsCount >= 1,
            category = BadgeCategory.CLUB
        ),
        ProfileBadgeSpec(
            id = HipatiaBadgeId.MULTI_CLUB,
            title = "Lector viajero",
            description = "Participa en 2 o más clubes de lectura.",
            unlocked = clubsCount >= 2,
            category = BadgeCategory.CLUB
        ),
        ProfileBadgeSpec(
            id = HipatiaBadgeId.CLUB_FOUNDER,
            title = "Anfitrión del club",
            description = "Administra o funda un club de lectura.",
            unlocked = isClubAdminInAny,
            category = BadgeCategory.CLUB
        ),
        ProfileBadgeSpec(
            id = HipatiaBadgeId.THOUGHT_SHARER,
            title = "Pensador",
            description = "Comparte al menos un pensamiento con tu club de lectura.",
            unlocked = thoughtsSharedCount >= 1,
            category = BadgeCategory.CLUB
        ),

        // Listas y Colección
        ProfileBadgeSpec(
            id = HipatiaBadgeId.LIST_CURATOR,
            title = "Curador literario",
            description = "Crea tu primera lista personal de libros.",
            unlocked = listsCount >= 1,
            category = BadgeCategory.LISTS
        ),
        ProfileBadgeSpec(
            id = HipatiaBadgeId.LIST_ARCHITECT_3,
            title = "Archivero mayor",
            description = "Organiza 3 o más listas personalizadas.",
            unlocked = listsCount >= 3,
            category = BadgeCategory.LISTS
        ),
        ProfileBadgeSpec(
            id = HipatiaBadgeId.SHOWCASE_CURATOR,
            title = "Escaparate completo",
            description = "Destaca 4 libros favoritos en tu perfil público.",
            unlocked = showcaseCount >= 4,
            category = BadgeCategory.LISTS
        ),

        // Constancia e Identidad
        ProfileBadgeSpec(
            id = HipatiaBadgeId.THOUGHT_CONVERSATIONALIST_5,
            title = "Alma de tertulia",
            description = "Comparte 5 pensamientos literarios en tus clubes.",
            unlocked = thoughtsSharedCount >= 5,
            category = BadgeCategory.CONSTANCY
        ),
        ProfileBadgeSpec(
            id = HipatiaBadgeId.PROFILE_COMPLETE,
            title = "Identidad literaria",
            description = "Personaliza tu bio y foto de perfil.",
            unlocked = hasCustomProfile,
            category = BadgeCategory.CONSTANCY
        ),
        ProfileBadgeSpec(
            id = HipatiaBadgeId.COLLECTOR_10_LISTED,
            title = "Coleccionista",
            description = "Guarda 10 o más libros entre tus listas de lectura.",
            unlocked = totalListedBooksCount >= 10,
            category = BadgeCategory.CONSTANCY
        )
    )
}
