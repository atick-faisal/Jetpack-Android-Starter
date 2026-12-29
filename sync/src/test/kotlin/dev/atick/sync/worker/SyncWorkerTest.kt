/*
 * Copyright 2026 Atick Faisal
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.atick.sync.worker

import android.annotation.SuppressLint
import android.app.ForegroundServiceStartNotAllowedException
import android.content.ComponentName
import android.content.Context
import android.content.pm.ServiceInfo
import androidx.test.core.app.ApplicationProvider
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.ForegroundUpdater
import androidx.work.ListenableWorker
import androidx.work.ListenableWorker.Result
import androidx.work.ProgressUpdater
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.impl.utils.SerialExecutorImpl
import androidx.work.impl.utils.taskexecutor.SerialExecutor
import androidx.work.impl.utils.taskexecutor.TaskExecutor
import com.google.common.truth.Truth.assertThat
import com.google.common.util.concurrent.Futures
import dev.atick.data.model.home.Jetpack
import dev.atick.data.repository.home.HomeRepository
import dev.atick.data.utils.SyncProgress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.UUID
import java.util.concurrent.Executor

/**
 * Covers what the worker asks of the foreground service, and that sync survives being refused one.
 * The fake updater stands in for WorkManager, so this does not start a real service.
 */
@RunWith(RobolectricTestRunner::class)
class SyncWorkerTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val repository = FakeHomeRepository()
    private val foregroundRequests = mutableListOf<ForegroundInfo>()

    @Test
    fun `foreground requests use a valid id and the data sync type`() = runTest {
        val result = syncWorker().doWork()

        assertThat(result).isEqualTo(Result.success())
        // One before collection, then one per progress item.
        assertThat(foregroundRequests).hasSize(3)
        foregroundRequests.forEach { request ->
            assertThat(request.notificationId).isNotEqualTo(0)
            assertThat(request.foregroundServiceType)
                .isEqualTo(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        }
    }

    @Test
    fun `merged manifest declares the data sync type on the WorkManager service`() {
        val service = context.packageManager.getServiceInfo(
            ComponentName(context, "androidx.work.impl.foreground.SystemForegroundService"),
            0,
        )

        assertThat(service.foregroundServiceType)
            .isEqualTo(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    @Test
    fun `sync completes when foreground execution is refused`() = runTest {
        val refusal = ForegroundServiceStartNotAllowedException("app is in the background")

        val result = syncWorker(foregroundError = refusal).doWork()

        assertThat(result).isEqualTo(Result.success())
        assertThat(repository.completedSyncs).isEqualTo(1)
    }

    // Built by hand because work-testing's TestListenableWorkerBuilder is not a dependency here.
    @SuppressLint("RestrictedApi")
    private fun syncWorker(foregroundError: Throwable? = null): SyncWorker {
        val directExecutor = Executor { it.run() }
        val parameters = WorkerParameters(
            UUID.randomUUID(),
            Data.EMPTY,
            emptyList(),
            WorkerParameters.RuntimeExtras(),
            0,
            0,
            directExecutor,
            Dispatchers.Unconfined,
            object : TaskExecutor {
                override fun getMainThreadExecutor(): Executor = directExecutor
                override fun getSerialTaskExecutor(): SerialExecutor =
                    SerialExecutorImpl(directExecutor)
                override fun getCoroutineScope() = CoroutineScope(Dispatchers.Unconfined)
            },
            object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ): ListenableWorker? = null
            },
            ProgressUpdater { _, _, _ -> Futures.immediateVoidFuture() },
            ForegroundUpdater { _, _, info ->
                foregroundRequests += info
                foregroundError?.let { Futures.immediateFailedFuture(it) }
                    ?: Futures.immediateVoidFuture()
            },
        )
        return SyncWorker(context, parameters, Dispatchers.Unconfined, repository)
    }

    private class FakeHomeRepository : HomeRepository {
        var completedSyncs = 0
            private set

        override suspend fun sync(): Flow<SyncProgress> = flow {
            emit(SyncProgress(total = 2, current = 1))
            emit(SyncProgress(total = 2, current = 2))
            completedSyncs++
        }

        override fun getJetpacks(): Flow<List<Jetpack>> = error("Not used by SyncWorker")
        override fun getJetpack(id: String): Flow<Jetpack> = error("Not used by SyncWorker")
        override suspend fun createOrUpdateJetpack(jetpack: Jetpack): kotlin.Result<Unit> =
            error("Not used by SyncWorker")
        override suspend fun markJetpackAsDeleted(jetpack: Jetpack): kotlin.Result<Unit> =
            error("Not used by SyncWorker")
    }
}
