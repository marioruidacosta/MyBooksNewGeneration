package com.mcosta.mybooks.brainshelf


interface PlayApi {
    suspend fun today(): DayView
    suspend fun day(date: String): DayView
    suspend fun ruleTest(date: String, item: String): ActionResult
    suspend fun ruleClassify(date: String, answers: List<Boolean>): ActionResult
    suspend fun glyphSubmit(date: String, tokens: List<String>): ActionResult
    suspend fun bridgeLink(date: String, from: String, to: String): ActionResult
    suspend fun bridgeSubmit(date: String, chain: List<String>): ActionResult
    suspend fun firstLineGuess(date: String, book: String): ActionResult
    suspend fun shelfSubmit(date: String, order: List<String>): ActionResult
    suspend fun quizNext(date: String): ActionResult
    suspend fun quizAnswer(date: String, index: Int, choice: Int): ActionResult
    suspend fun hint(date: String, kind: Kind): ActionResult
    suspend fun giveUp(date: String, kind: Kind): ActionResult
}
