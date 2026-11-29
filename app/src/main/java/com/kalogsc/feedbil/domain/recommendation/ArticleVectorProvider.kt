package com.kalogsc.feedbil.domain.recommendation

/** Supplies a cached article vector, or null when none is available. */
fun interface ArticleVectorProvider {
    fun vectorFor(articleId: Long): FloatArray?
}
