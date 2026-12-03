package com.maxrave.kotlinytmusicscraper.utils

fun videostatsQuery(
    baseUrl: String,
    params: List<Pair<String, String>>,
): List<Pair<String, String>> {
    val present =
        baseUrl
            .substringAfter('?', "")
            .substringBefore('#')
            .split('&')
            .map { it.substringBefore('=') }
            .filter { it.isNotEmpty() }
            .toMutableSet()
    val query = mutableListOf<Pair<String, String>>()

    fun add(
        key: String,
        value: String,
    ) {
        if (present.add(key)) query += key to value
    }
    add("c", "WEB_REMIX")
    params.forEach { (key, value) -> add(key, value) }
    params.firstOrNull { it.first == "list" }?.let { add("referrer", "https://music.youtube.com/playlist?list=${it.second}") }
    return query
}
