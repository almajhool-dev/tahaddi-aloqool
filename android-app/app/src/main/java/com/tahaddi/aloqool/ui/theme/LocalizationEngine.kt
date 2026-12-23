package com.tahaddi.aloqool.ui.theme

/**
 * Multi-language Localization Engine supporting 6 full languages:
 * Arabic (ar - RTL), English (en), French (fr), Spanish (es), Turkish (tr), German (de).
 */
object LocalizationEngine {

    fun isRtl(lang: String): Boolean = lang.equals("ar", ignoreCase = true)

    private val table: Map<String, Map<String, String>> = mapOf(
        "nav_home" to mapOf("ar" to "الرئيسية", "en" to "Home", "fr" to "Accueil", "es" to "Inicio", "tr" to "Ana Sayfa", "de" to "Start"),
        "nav_learn" to mapOf("ar" to "العب وتعلّم", "en" to "Play & Learn", "fr" to "Apprendre", "es" to "Aprender", "tr" to "Öğren", "de" to "Lernen"),
        "nav_friends" to mapOf("ar" to "الأصدقاء", "en" to "Friends", "fr" to "Amis", "es" to "Amigos", "tr" to "Arkadaşlar", "de" to "Freunde"),
        "nav_duels" to mapOf("ar" to "التحديات", "en" to "Duels", "fr" to "Défis", "es" to "Retos", "tr" to "Düello", "de" to "Duelle"),
        "nav_profile" to mapOf("ar" to "حسابي", "en" to "Profile", "fr" to "Profil", "es" to "Perfil", "tr" to "Profil", "de" to "Profil"),
        "quick_match" to mapOf(
            "ar" to "مباراة سريعة عادلة (حسب مستواك)",
            "en" to "Fair Quick Match (Skill Matched)",
            "fr" to "Match Rapide Équitable",
            "es" to "Partida Rápida Justa",
            "tr" to "Adil Hızlı Maç",
            "de" to "Faires Schnellspiel"
        ),
        "private_room" to mapOf("ar" to "إنشاء غرفة خاصة", "en" to "Private Room", "fr" to "Salle Privée", "es" to "Sala Privada", "tr" to "Özel Oda", "de" to "Privater Raum"),
        "join_room" to mapOf("ar" to "الانضمام إلى غرفة", "en" to "Join Room", "fr" to "Rejoindre", "es" to "Unirse", "tr" to "Odaya Katıl", "de" to "Beitreten"),
        "challenge_friend" to mapOf("ar" to "تحدّي صديق", "en" to "Challenge Friend", "fr" to "Défier un Ami", "es" to "Retar Amigo", "tr" to "Arkadaşa Meydan Oku", "de" to "Freund fordern"),
        "public_rooms" to mapOf("ar" to "الغرف العامة", "en" to "Public Rooms", "fr" to "Salles Publiques", "es" to "Salas Públicas", "tr" to "Açık Odalar", "de" to "Öffentliche Räume"),
        "leaderboard" to mapOf("ar" to "ترتيب اللاعبين", "en" to "Leaderboard", "fr" to "Classement", "es" to "Clasificación", "tr" to "Sıralama", "de" to "Rangliste"),
        "settings_title" to mapOf("ar" to "الإعدادات والأمان", "en" to "Settings & Security", "fr" to "Paramètres", "es" to "Ajustes", "tr" to "Ayarlar", "de" to "Einstellungen"),
        "country_label" to mapOf("ar" to "الدولة", "en" to "Country", "fr" to "Pays", "es" to "País", "tr" to "Ülke", "de" to "Land"),
        "language_label" to mapOf("ar" to "اللغة", "en" to "Language", "fr" to "Langue", "es" to "Idioma", "tr" to "Dil", "de" to "Sprache"),
        "dialect_voice" to mapOf("ar" to "صوت التعليقات واللهجة", "en" to "Voice & Dialect", "fr" to "Voix & Dialecte", "es" to "Voz y Dialecto", "tr" to "Ses ve Lehçe", "de" to "Stimme & Dialekt"),
        "play_learn_title" to mapOf("ar" to "العب وتعلّم", "en" to "Play & Learn", "fr" to "Jouer & Apprendre", "es" to "Juega y Aprende", "tr" to "Oyna ve Öğren", "de" to "Spielen & Lernen"),
        "private_chat" to mapOf("ar" to "محادثة خاصة", "en" to "Private Chat", "fr" to "Discussion Privée", "es" to "Chat Privado", "tr" to "Özel Sohbet", "de" to "Privater Chat"),
        "voice_call" to mapOf("ar" to "مكالمة صوتية", "en" to "Voice Call", "fr" to "Appel Vocal", "es" to "Llamada de Voz", "tr" to "Sesli Arama", "de" to "Sprachanruf"),
        "founder_credits" to mapOf("ar" to "المطورون ومعلومات اللعبة", "en" to "Founder & Game Info", "fr" to "Fondateur & Infos", "es" to "Fundador e Info", "tr" to "Kurucu ve Bilgi", "de" to "Gründer & Info"),
        "sign_out" to mapOf("ar" to "تسجيل الخروج", "en" to "Sign Out", "fr" to "Déconnexion", "es" to "Cerrar Sesión", "tr" to "Çıkış Yap", "de" to "Abmelden")
    )

    fun t(lang: String, key: String, fallbackAr: String = key): String {
        val clean = lang.lowercase().take(2)
        val row = table[key] ?: return fallbackAr
        return row[clean] ?: row["en"] ?: row["ar"] ?: fallbackAr
    }
}
