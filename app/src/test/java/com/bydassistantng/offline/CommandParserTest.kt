package com.bydassistantng.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {
    private fun of(said: String) = CommandParser.parse(said).toString()

    @Test
    fun climateInTheWordsPeopleUse() {
        assertEquals("[CALL ac{setting=power, value=on}]", of("شغل المكيف"))
        assertEquals("[CALL ac{setting=power, value=off}]", of("اطفي التدفئة."))
        assertEquals("[CALL ac{setting=power, value=on}, CALL ac{setting=temperature, value=28}]", of("شغّل التدفئة"))
        assertEquals("[CALL ac{setting=temperature, value=22}]", of("خلي الحرارة على اثنين وعشرين"))
        assertEquals("[TEMP_STEP 2]", of("ارفع الحرارة."))
        assertEquals("[TEMP_STEP -2]", of("نزل الحرارة درجتين"))
        assertEquals("[CALL ac{setting=fan, value=3}]", of("اجعل المروحة ثلاثة."))
    }

    @Test
    fun aWindowThatGoesUpCloses() {
        assertEquals("[CALL window{setting=passenger, value=close}]", of("ارفع جام الراكب"))
        assertEquals("[CALL window{setting=driver, value=open}]", of("افتح شباك السائق."))
        assertEquals("[CALL window{setting=driver, value=half}, CALL window{setting=passenger, value=half}]", of("افتح الشبابيك الامامية الى النصف."))
    }

    @Test
    fun severalThingsAtOnceAndQuestions() {
        assertEquals("[CALL cabin{setting=light, value=on}, CALL ac{setting=power, value=off}]", of("شغل الإنارة الداخلية وطفي المكيف"))
        assertEquals("[READ battery]", of("شكد البطارية"))
        assertEquals("[READ fuel]", of("ايش قد عداد البنزين في السيارة؟"))
        assertEquals("[APP Waze]", of("افتح ويز."))
    }

    @Test
    fun talkIsNotACommandAndNothingMovesOnAGuess() {
        assertEquals("[]", of("صباح الخير شلونك"))
        assertEquals("[]", of("أريد أروح للدكتور باجر"))
        assertNull(CommandParser.nearest("أرقة الشمسية"))
        assertTrue(CommandParser.needsVerb("المكيف"))
        assertEquals("طفي", CommandParser.onlyVerb("طفيه"))
    }

    @Test
    fun theVoiceIsChangedByAskingForIt() {
        assertEquals("[VOICE female]", of("اجعل صوتك أنثى وليس ذكر"))
        assertEquals("[VOICE male]", of("رجع صوتك رجل"))
        assertEquals("[VOICE male]", of("خلي صوتك مو بنت رجال رجل"))
        assertEquals("[CALL ambient{setting=color, value=red}]", of("غير الإنار المحيطية الي الأحمر."))
    }
}
