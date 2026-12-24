package com.frostcoregames.shiftpay.voice

import java.text.Normalizer
import java.util.Locale

enum class VoiceCommandType {
    START_DRIVING, START_BREAK, END_BREAK, START_REST, END_REST, END_TRIP,
    ADD_FUEL, TIME_LEFT, WEEK_TOTAL, UNKNOWN
}

data class VoiceCommand(val type: VoiceCommandType, val amount: Double? = null)

/**
 * Pure-Kotlin parser for hands-free commands in the 8 app languages
 * (en, pt, fr, es, ar, de, pl, ro). No Android dependencies, so it is unit-testable.
 *
 * Strategy: normalise the text (lowercase, strip Latin accents and Arabic diacritics,
 * unify Arabic letter shapes), then score each command by the keyword phrases it contains.
 * Questions ("how much ... left") are checked before actions so "break" inside a question
 * does not start a break.
 */
object VoiceCommandParser {

    private val TIME_LEFT = listOf(
        // en
        "driving time left", "time left", "how much driving", "how long can i drive", "driving left", "hours left", "time remaining", "remaining driving",
        // pt
        "tempo de conducao", "quanto tempo", "tempo resta", "tempo restante", "quanto posso conduzir", "horas restantes",
        // fr
        "temps de conduite", "combien de temps", "temps restant", "combien puis je conduire",
        // es
        "tiempo de conduccion", "cuanto tiempo", "tiempo restante", "cuanto puedo conducir", "tiempo que queda",
        // ar
        "وقت القياده", "كم تبقى", "الوقت المتبقي", "كم بقي", "مده القياده", "الوقت الباقي",
        // de
        "lenkzeit", "wie viel zeit", "wie lange darf ich", "fahrzeit", "verbleibende zeit", "zeit ubrig",
        // pl
        "czas jazdy", "ile czasu", "pozostaly czas", "ile moge jechac", "czas pozostaly",
        // ro
        "timp de conducere", "cat timp", "timp ramas", "cat pot conduce"
    )

    private val WEEK_TOTAL = listOf(
        "this week", "week total", "weekly", "earned this week", "made this week",
        "esta semana", "semana",
        "cette semaine", "semaine",
        "هذا الاسبوع", "الاسبوع",
        "diese woche", "woche",
        "w tym tygodniu", "tydzien", "tygodniu",
        "saptamana aceasta", "saptamana"
    )

    private val FUEL = listOf(
        "fuel", "diesel", "gas",
        "combustivel", "gasoleo", "gasolina", "abastec",
        "carburant", "gazole", "essence", "plein",
        "وقود", "ديزل", "بنزين", "سولار",
        "kraftstoff", "tanken", "getankt", "sprit",
        "paliwo", "tankow", "zatankow", "olej napedowy",
        "motorina", "aliment"
    )

    private val BREAK = listOf(
        "break", "pause", "pausa",
        "استراح", "استراحه",
        "استراحة",
        "przerw",
        "pauza", "pauz"
    )

    private val REST = listOf(
        "rest", "sleep", "bed",
        "descanso", "descansar", "dormir",
        "repos", "dormir",
        "راحه", "نوم", "ارتاح",
        "ruhe", "ruhezeit", "schlaf",
        "odpoczynek", "odpoczyw", "spanie",
        "odihna", "odihn"
    )

    private val DRIVE = listOf(
        "driv", "drive",
        "conduz", "conduc", "dirig",
        "condui", "roule",
        "قياده", "قود", "انطلق", "سير",
        "fahr",
        "jazd", "jedz", "jechac",
        "conducere", "condus", "porneste"
    )

    private val TRIP = listOf(
        "trip", "duty", "shift", "load",
        "viagem", "servico", "turno", "jornada",
        "trajet", "voyage", "service", "tournee",
        "viaje",
        "رحله", "الرحلة", "دوام", "مشوار",
        "tour", "schicht", "fahrt beenden", "dienst",
        "trase", "kurs", "sluzb", "zmian",
        "cursa", "tura", "program"
    )

    private val START_WORDS = listOf(
        "start", "begin", "take", "go",
        "comec", "inici", "peg", "fazer",
        "commenc", "demarr", "prend",
        "empez", "comenz", "inici", "tom",
        "ابدا", "بدء", "بدايه", "خذ",
        "start", "beginn", "mach",
        "zaczn", "rozpoczn", "zaczyn",
        "incep", "porn"
    )

    private val END_WORDS = listOf(
        "end", "finish", "stop", "over", "done", "resume", "back",
        "termin", "fim", "acaba", "parar", "pare", "encerr", "finaliz", "volta",
        "fini", "fin ", " fin", "arret", "arrete", "reprend", "retour",
        "termina", "finaliz", "deja", "reanud",
        "انه", "انهاء", "انتهى", "اوقف", "توقف", "خلص", "استانف",
        "ende", "beend", "stopp", "aufhor", "weiter", "fertig",
        "zakoncz", "koniec", "koncz", "zatrzymaj", "wznow",
        "termina", "incheie", "opreste", "gata", "reia", "sfarsit"
    )

    private val END_BREAK_PHRASES = listOf(
        "resume driving", "back to driving", "continue driving", "back on the road",
        "voltar a conduzir", "continuar a conduzir", "retomar a conducao",
        "reprendre la route", "reprendre la conduite", "continuer a conduire",
        "volver a conducir", "reanudar la conduccion", "continuar conduciendo",
        "استئناف القياده", "العوده للقياده", "متابعة القياده",
        "weiterfahren", "weiter fahren",
        "wznow jazde", "kontynuuj jazde", "jade dalej",
        "reia conducerea", "continua conducerea"
    )

    fun normalize(input: String): String {
        var s = input.lowercase(Locale.ROOT).trim()
        // Arabic-Indic digits -> ASCII
        s = s.map { c ->
            when (c) {
                in '٠'..'٩' -> '0' + (c - '٠')
                in '۰'..'۹' -> '0' + (c - '۰')
                else -> c
            }
        }.joinToString("")
        s = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        s = s.replace('ł', 'l')
        // Arabic letter unification
        s = s.replace(Regex("[أإآٱ]"), "ا").replace('ة', 'ه').replace('ى', 'ي').replace('ؤ', 'و').replace('ئ', 'ي')
        s = s.replace(Regex("[^\\p{L}\\p{N}.,:/ ]"), " ")
        return s.replace(Regex("\\s+"), " ").trim()
    }

    private fun has(text: String, words: List<String>): Boolean = words.any { text.contains(it) }

    /** Extracts the first amount in the text: digits (12, 12.5, 12,50) or number words. */
    fun extractAmount(normalized: String): Double? {
        val m = Regex("(\\d+(?:[.,]\\d+)?)").find(normalized)
        if (m != null) return m.groupValues[1].replace(',', '.').toDoubleOrNull()
        val tokens = normalized.split(' ', '-')
        var total = 0.0
        var found = false
        var current = 0.0
        for (tok in tokens) {
            val v = NUMBER_WORDS[tok]
            if (v != null) {
                found = true
                if (v == 100.0 || v == 1000.0) current = (if (current == 0.0) 1.0 else current) * v else current += v
            } else if (found && tok !in listOf("and", "e", "et", "y", "und", "i", "si", "و")) {
                total += current; current = 0.0
            }
        }
        total += current
        return if (found) total else null
    }

    private val NUMBER_WORDS: Map<String, Double> = buildMap {
        fun put(v: Double, vararg w: String) = w.forEach { put(normalize(it), v) }
        put(1.0, "one", "a", "um", "uma", "un", "une", "uno", "una", "واحد", "eins", "ein", "jeden", "jedna", "unu", "o")
        put(2.0, "two", "dois", "duas", "deux", "dos", "اثنان", "اثنين", "zwei", "dwa", "dwie", "doi", "doua")
        put(3.0, "three", "três", "trois", "tres", "ثلاثة", "drei", "trzy", "trei")
        put(4.0, "four", "quatro", "quatre", "cuatro", "أربعة", "vier", "cztery", "patru")
        put(5.0, "five", "cinco", "cinq", "خمسة", "fünf", "pięć", "cinci")
        put(6.0, "six", "seis", "ستة", "sechs", "sześć", "șase", "sase")
        put(7.0, "seven", "sete", "sept", "siete", "سبعة", "sieben", "siedem", "șapte", "sapte")
        put(8.0, "eight", "oito", "huit", "ocho", "ثمانية", "acht", "osiem", "opt")
        put(9.0, "nine", "nove", "neuf", "nueve", "تسعة", "neun", "dziewięć", "nouă", "noua")
        put(10.0, "ten", "dez", "dix", "diez", "عشرة", "zehn", "dziesięć", "zece")
        put(11.0, "eleven", "onze", "once", "elf", "jedenaście", "unsprezece")
        put(12.0, "twelve", "doze", "douze", "doce", "zwölf", "dwanaście", "doisprezece")
        put(15.0, "fifteen", "quinze", "quince", "fünfzehn", "piętnaście", "cincisprezece")
        put(20.0, "twenty", "vinte", "vingt", "veinte", "عشرين", "zwanzig", "dwadzieścia", "douăzeci", "douazeci")
        put(30.0, "thirty", "trinta", "trente", "treinta", "ثلاثين", "dreißig", "dreissig", "trzydzieści", "treizeci")
        put(40.0, "forty", "quarenta", "quarante", "cuarenta", "أربعين", "vierzig", "czterdzieści", "patruzeci")
        put(50.0, "fifty", "cinquenta", "cinquante", "cincuenta", "خمسين", "fünfzig", "pięćdziesiąt", "cincizeci")
        put(60.0, "sixty", "sessenta", "soixante", "sesenta", "ستين", "sechzig", "sześćdziesiąt", "șaizeci", "saizeci")
        put(70.0, "seventy", "setenta", "soixante-dix", "siebzig", "siedemdziesiąt", "șaptezeci", "saptezeci")
        put(80.0, "eighty", "oitenta", "quatre-vingts", "ochenta", "ثمانين", "achtzig", "osiemdziesiąt", "optzeci")
        put(90.0, "ninety", "noventa", "quatre-vingt-dix", "neunzig", "dziewięćdziesiąt", "nouăzeci", "nouazeci")
        put(100.0, "hundred", "cem", "cento", "cent", "cien", "ciento", "مئة", "مائة", "hundert", "sto", "sută", "suta")
        put(1000.0, "thousand", "mil", "mille", "ألف", "tausend", "tysiąc", "mie")
    }

    fun parse(raw: String): VoiceCommand {
        val t = " " + normalize(raw) + " "
        if (t.isBlank()) return VoiceCommand(VoiceCommandType.UNKNOWN)

        val isQuestion = has(t, TIME_LEFT) || has(t, WEEK_TOTAL)
        if (has(t, WEEK_TOTAL) && !has(t, TIME_LEFT)) return VoiceCommand(VoiceCommandType.WEEK_TOTAL)
        if (has(t, TIME_LEFT)) return VoiceCommand(VoiceCommandType.TIME_LEFT)
        if (isQuestion) return VoiceCommand(VoiceCommandType.UNKNOWN)

        if (has(t, FUEL)) return VoiceCommand(VoiceCommandType.ADD_FUEL, extractAmount(t))

        val end = has(t, END_WORDS)
        val start = has(t, START_WORDS)

        if (has(t, END_BREAK_PHRASES)) return VoiceCommand(VoiceCommandType.END_BREAK)

        if (has(t, BREAK)) {
            return if (end && !start) VoiceCommand(VoiceCommandType.END_BREAK) else VoiceCommand(VoiceCommandType.START_BREAK)
        }
        if (has(t, REST)) {
            return if (end && !start) VoiceCommand(VoiceCommandType.END_REST) else VoiceCommand(VoiceCommandType.START_REST)
        }
        if (has(t, TRIP) && end) return VoiceCommand(VoiceCommandType.END_TRIP)
        if (has(t, DRIVE)) {
            if (end && !start) return VoiceCommand(VoiceCommandType.END_TRIP)
            return VoiceCommand(VoiceCommandType.START_DRIVING)
        }
        if (has(t, TRIP) && start) return VoiceCommand(VoiceCommandType.START_DRIVING)
        return VoiceCommand(VoiceCommandType.UNKNOWN)
    }

    /** Picks the first recognition hypothesis the parser understands. */
    fun parseBest(hypotheses: List<String>): VoiceCommand {
        for (h in hypotheses) {
            val c = parse(h)
            if (c.type != VoiceCommandType.UNKNOWN) return c
        }
        return VoiceCommand(VoiceCommandType.UNKNOWN)
    }
}
