package com.alpha.spendtracker.data

import com.google.mlkit.genai.schema.annotations.Generable
import com.google.mlkit.genai.schema.annotations.Guide
import com.squareup.moshi.JsonClass

@Generable
@JsonClass(generateAdapter = true)
data class AiParsedTransaction(
    @Guide(description = "The words of the user's sentence this entry came from, copied exactly")
    var src: String = "",

    @Guide(description = "The monetary amount of this expense")
    var amount: Double? = null,

    @Guide(description = "canonical platform name from the mapping, ONLY if the user mentioned one; otherwise empty")
    var appName: String = "",

    @Guide(description = "exact string from the purpose mapping")
    var purpose: String = "",

    @Guide(description = "1-4 Title Case words describing WHAT in ENGLISH")
    var notes: String = "",

    @Guide(description = "ONLY for purpose Lending or Borrowing — the other person's name in Title Case")
    var personName: String = "",

    @Guide(description = "YYYY-MM-DD relative to today")
    var date: String = "",

    @Guide(description = "true only when amount is null")
    var needsAmount: Boolean = false
)

@Generable
@JsonClass(generateAdapter = true)
data class AiParsedTransactionList(
    var transactions: List<AiParsedTransaction> = emptyList()
)
