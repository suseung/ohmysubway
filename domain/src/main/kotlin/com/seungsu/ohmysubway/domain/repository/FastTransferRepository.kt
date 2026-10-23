package com.seungsu.ohmysubway.domain.repository

import com.seungsu.ohmysubway.domain.model.FastTransferEntry

interface FastTransferRepository {
    suspend fun getEntries(): List<FastTransferEntry>
}
