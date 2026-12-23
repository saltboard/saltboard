// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.data.repository.PrefetchItem
import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.QaState
import io.github.saltboard.qa.SyntheticAccount
import io.github.saltboard.qa.SyntheticGarminRepository
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.Executors
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TmpStressTest {
    @Test
    fun stress() {
        val main = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        Dispatchers.setMain(main)
        val bad = mutableListOf<String>()
        try {
            runBlocking(main) {
                repeat(150) { i ->
                    val account =
                        SyntheticAccount(
                            QaDataSet.TypicalDay,
                            LocalDateTime.now(),
                            ZoneId.systemDefault(),
                        )
                    val a = Random.nextLong(0, 30)
                    val b = Random.nextLong(0, 30)
                    val vm = TodayViewModel(
                        SyntheticGarminRepository(account, QaState.ColdStart),
                        prefetched = flow {
                            delay(b)
                            emit(PrefetchItem.Day(account.today))
                        },
                        compute = Dispatchers.Default,
                        showWeight = flow {
                            delay(a)
                            emit(true)
                        },
                    )
                    delay(450)
                    val s = vm.state.value
                    if (!s.content.isRefreshing) {
                        bad += "#$i a=$a b=$b data=${s.content.data != null} hero=" +
                            "${s.content.data?.heroLoading} loading=${s.content.isLoading} " +
                            "updated=${s.updatedAtMillis} error=${s.content.error} weight=" +
                            "${s.content.data?.weight}"
                    }
                }
            }
        } finally {
            Dispatchers.resetMain()
            main.close()
        }
        assertEquals("", bad.joinToString("\n"))
    }
}
