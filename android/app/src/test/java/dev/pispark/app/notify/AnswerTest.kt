package dev.pispark.app.notify

import org.junit.Assert.assertEquals
import org.junit.Test

class AnswerTest {
    @Test
    fun aQuestionIsAnsweredByItsDialogWithYesNoOrText() {
        assertEquals(
            """{"commandId":"c","sessionId":"s","type":"answer","dialogId":"d","value":true}""",
            answerCommand("s", "d", Answer.Choice(true), "c").toString(),
        )
        assertEquals(
            """{"commandId":"c","sessionId":"s","type":"answer","dialogId":"d","value":"Postgres"}""",
            answerCommand("s", "d", Answer.Text("Postgres"), "c").toString(),
        )
    }

    @Test
    fun whatWasRaisedIsAnsweredByAMessage() {
        assertEquals(
            """{"commandId":"c","sessionId":"s","type":"start","text":"Use the BOM"}""",
            answerCommand("s", null, Answer.Text("Use the BOM"), "c").toString(),
        )
    }
}
