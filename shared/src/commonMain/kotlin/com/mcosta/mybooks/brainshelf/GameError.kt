package com.mcosta.mybooks.brainshelf

/** Failure of a call to the backend functions, mapped from HTTP status and `{"error": code}`. */
sealed class GameError : Exception() {
    object InvalidItem : GameError()
    object BadRequest : GameError()
    object NoPuzzle : GameError()
    object FutureDay : GameError()
    object Finished : GameError()
    object NotGenerated : GameError()
    object Unauthorized : GameError()
    object AuthUnavailable : GameError()
    object Conflict : GameError()
    object Network : GameError()
    data class Unknown(val status: Int, val code: String?) : GameError()
}
