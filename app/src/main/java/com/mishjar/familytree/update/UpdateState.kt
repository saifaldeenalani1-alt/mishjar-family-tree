package com.mishjar.familytree.update

/** UI state of the update checker. */
data class UpdateState(
    val checking: Boolean = false,
    val release: ReleaseInfo? = null,
    val upToDate: Boolean = false,
    val error: Boolean = false,
    val manual: Boolean = false,
    val lastCheckAt: Long = 0L,
)
