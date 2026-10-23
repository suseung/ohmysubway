package com.seungsu.ohmysubway.data.repository

import android.content.Context
import com.seungsu.ohmysubway.data.model.FastTransferDto
import com.seungsu.ohmysubway.domain.model.FastTransferEntry
import com.seungsu.ohmysubway.domain.repository.FastTransferRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FastTransferRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) : FastTransferRepository {

    private val mutex = Mutex()
    private var cached: List<FastTransferEntry>? = null

    override suspend fun getEntries(): List<FastTransferEntry> = mutex.withLock {
        cached ?: loadFromAssets().also { cached = it }
    }

    private fun loadFromAssets(): List<FastTransferEntry> {
        val raw = context.assets.open(ASSET_PATH).bufferedReader().use { it.readText() }
        return json.decodeFromString<FastTransferDto>(raw).entries.mapNotNull { row ->
            if (row.size < ROW_SIZE) return@mapNotNull null
            FastTransferEntry(
                line = row[0].content,
                station = row[1].content,
                terminal = row[2].content,
                toLine = row[3].content,
                afterStation = row[4].content,
                origin = row[5].content,
                car = row[6].int,
                door = row[7].int,
            )
        }
    }

    private companion object {
        const val ASSET_PATH = "fast_transfer.json"
        const val ROW_SIZE = 8
    }
}
