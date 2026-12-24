package com.frostcoregames.shiftpay.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceCommandParserTest {
    private fun t(text: String) = VoiceCommandParser.parse(text).type

    @Test fun englishCommands() {
        assertEquals(VoiceCommandType.START_DRIVING, t("Start driving"))
        assertEquals(VoiceCommandType.START_BREAK, t("start break"))
        assertEquals(VoiceCommandType.START_BREAK, t("take a break"))
        assertEquals(VoiceCommandType.END_BREAK, t("end break"))
        assertEquals(VoiceCommandType.END_BREAK, t("resume driving"))
        assertEquals(VoiceCommandType.START_REST, t("start rest"))
        assertEquals(VoiceCommandType.END_TRIP, t("end trip"))
        assertEquals(VoiceCommandType.END_TRIP, t("stop driving"))
        assertEquals(VoiceCommandType.TIME_LEFT, t("How much driving time left?"))
        assertEquals(VoiceCommandType.WEEK_TOTAL, t("How much this week?"))
    }

    @Test fun portugueseCommands() {
        assertEquals(VoiceCommandType.START_DRIVING, t("Começar a conduzir"))
        assertEquals(VoiceCommandType.START_BREAK, t("começar pausa"))
        assertEquals(VoiceCommandType.END_BREAK, t("terminar pausa"))
        assertEquals(VoiceCommandType.START_REST, t("iniciar descanso"))
        assertEquals(VoiceCommandType.END_TRIP, t("terminar viagem"))
        assertEquals(VoiceCommandType.TIME_LEFT, t("Quanto tempo de condução resta?"))
        assertEquals(VoiceCommandType.WEEK_TOTAL, t("Quanto ganhei esta semana?"))
        val fuel = VoiceCommandParser.parse("adicionar combustível 50,5")
        assertEquals(VoiceCommandType.ADD_FUEL, fuel.type)
        assertEquals(50.5, fuel.amount!!, 0.001)
    }

    @Test fun frenchAndSpanishCommands() {
        assertEquals(VoiceCommandType.START_DRIVING, t("Commencer à conduire"))
        assertEquals(VoiceCommandType.START_BREAK, t("commencer la pause"))
        assertEquals(VoiceCommandType.END_BREAK, t("fin de la pause"))
        assertEquals(VoiceCommandType.START_REST, t("commencer le repos"))
        assertEquals(VoiceCommandType.END_TRIP, t("terminer le trajet"))
        assertEquals(VoiceCommandType.TIME_LEFT, t("Combien de temps de conduite restant ?"))
        assertEquals(VoiceCommandType.WEEK_TOTAL, t("Combien cette semaine ?"))
        assertEquals(VoiceCommandType.START_DRIVING, t("Empezar a conducir"))
        assertEquals(VoiceCommandType.START_BREAK, t("empezar pausa"))
        assertEquals(VoiceCommandType.END_BREAK, t("terminar la pausa"))
        assertEquals(VoiceCommandType.START_REST, t("empezar descanso"))
        assertEquals(VoiceCommandType.END_TRIP, t("terminar viaje"))
        assertEquals(VoiceCommandType.TIME_LEFT, t("¿Cuánto tiempo de conducción me queda?"))
        assertEquals(VoiceCommandType.WEEK_TOTAL, t("¿Cuánto llevo esta semana?"))
    }

    @Test fun arabicCommands() {
        assertEquals(VoiceCommandType.START_DRIVING, t("ابدأ القيادة"))
        assertEquals(VoiceCommandType.START_BREAK, t("ابدأ الاستراحة"))
        assertEquals(VoiceCommandType.END_BREAK, t("أنهِ الاستراحة"))
        assertEquals(VoiceCommandType.START_REST, t("ابدأ الراحة"))
        assertEquals(VoiceCommandType.END_TRIP, t("أنهِ الرحلة"))
        assertEquals(VoiceCommandType.TIME_LEFT, t("كم تبقى من وقت القيادة؟"))
        assertEquals(VoiceCommandType.WEEK_TOTAL, t("كم ربحت هذا الأسبوع؟"))
        val fuel = VoiceCommandParser.parse("أضف وقود ٥٠")
        assertEquals(VoiceCommandType.ADD_FUEL, fuel.type)
        assertEquals(50.0, fuel.amount!!, 0.001)
    }

    @Test fun germanPolishRomanianCommands() {
        assertEquals(VoiceCommandType.START_DRIVING, t("Fahrt starten"))
        assertEquals(VoiceCommandType.START_BREAK, t("Pause beginnen"))
        assertEquals(VoiceCommandType.END_BREAK, t("Pause beenden"))
        assertEquals(VoiceCommandType.START_REST, t("Ruhezeit starten"))
        assertEquals(VoiceCommandType.END_TRIP, t("Tour beenden"))
        assertEquals(VoiceCommandType.TIME_LEFT, t("Wie viel Lenkzeit habe ich noch?"))
        assertEquals(VoiceCommandType.WEEK_TOTAL, t("Wie viel diese Woche?"))
        assertEquals(VoiceCommandType.START_DRIVING, t("Zacznij jazdę"))
        assertEquals(VoiceCommandType.START_BREAK, t("zacznij przerwę"))
        assertEquals(VoiceCommandType.END_BREAK, t("zakończ przerwę"))
        assertEquals(VoiceCommandType.START_REST, t("zacznij odpoczynek"))
        assertEquals(VoiceCommandType.END_TRIP, t("zakończ trasę"))
        assertEquals(VoiceCommandType.TIME_LEFT, t("Ile czasu jazdy zostało?"))
        assertEquals(VoiceCommandType.WEEK_TOTAL, t("Ile zarobiłem w tym tygodniu?"))
        assertEquals(VoiceCommandType.START_DRIVING, t("Începe conducerea"))
        assertEquals(VoiceCommandType.START_BREAK, t("începe pauza"))
        assertEquals(VoiceCommandType.END_BREAK, t("termină pauza"))
        assertEquals(VoiceCommandType.START_REST, t("începe odihna"))
        assertEquals(VoiceCommandType.END_TRIP, t("termină cursa"))
        assertEquals(VoiceCommandType.TIME_LEFT, t("Cât timp de conducere a rămas?"))
        assertEquals(VoiceCommandType.WEEK_TOTAL, t("Cât am câștigat săptămâna aceasta?"))
    }

    @Test fun fuelAmounts() {
        assertEquals(120.0, VoiceCommandParser.parse("add fuel 120").amount!!, 0.0)
        assertEquals(75.5, VoiceCommandParser.parse("add fuel 75.50 euros").amount!!, 0.0)
        assertEquals(50.0, VoiceCommandParser.parse("add fuel fifty").amount!!, 0.0)
        assertEquals(45.0, VoiceCommandParser.parse("ajouter carburant quarante cinq").amount!!, 0.0)
        assertNull(VoiceCommandParser.parse("add fuel").amount)
    }

    @Test fun unknownAndBestHypothesis() {
        assertEquals(VoiceCommandType.UNKNOWN, t("hello there"))
        assertEquals(VoiceCommandType.UNKNOWN, t(""))
        assertEquals(VoiceCommandType.START_BREAK, VoiceCommandParser.parseBest(listOf("blah", "start break")).type)
    }
}
