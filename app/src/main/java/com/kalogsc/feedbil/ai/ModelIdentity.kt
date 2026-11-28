package com.kalogsc.feedbil.ai

/**
 * The file to load plus a key that changes whenever a different model file is
 * installed. The key matters when two files reuse the same path.
 */
data class ModelIdentity(val path: String, val key: String)
