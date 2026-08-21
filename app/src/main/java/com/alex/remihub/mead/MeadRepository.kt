package com.alex.remihub.mead

import com.alex.remihub.common.RetrofitClient
import com.google.gson.Gson
import retrofit2.HttpException
import java.io.IOException

interface MeadDataSource {
    suspend fun listBatches(includeArchived: Boolean): List<MeadBatch>
    suspend fun createBatch(request: MeadBatchCreateRequest): MeadBatch
    suspend fun getBatch(batchId: String): MeadBatch
    suspend fun updateBatch(batchId: String, request: MeadBatchUpdateRequest): MeadBatch
    suspend fun archiveBatch(batchId: String): MeadBatch
    suspend fun replaceRecipeItems(batchId: String, request: MeadRecipeItemsReplaceRequest): List<MeadRecipeItem>
    suspend fun createRecipeItem(batchId: String, request: MeadRecipeItemCreateRequest): MeadRecipeItem
    suspend fun updateRecipeItem(itemId: String, request: MeadRecipeItemUpdateRequest): MeadRecipeItem
    suspend fun deleteRecipeItem(itemId: String): MeadDeletedResult
    suspend fun getTimeline(batchId: String): List<MeadTimelineEvent>
    suspend fun addEvent(batchId: String, request: MeadEventCreateRequest): MeadTimelineEvent
    suspend fun addGravityReading(batchId: String, request: MeadGravityReadingCreateRequest): MeadTimelineEvent
    suspend fun listTasks(batchId: String, status: String? = null): List<MeadTask>
    suspend fun createTask(batchId: String, request: MeadTaskCreateRequest): MeadTask
    suspend fun completeTask(taskId: String, request: MeadTaskCompleteRequest): MeadTask
    suspend fun rescheduleTask(taskId: String, request: MeadTaskRescheduleRequest): MeadTask
    suspend fun cancelTask(taskId: String): MeadTask
    fun userMessage(throwable: Throwable): String
}

class MeadRepository(
    private val service: MeadService = RetrofitClient.meadService,
    private val gson: Gson = Gson()
) : MeadDataSource {
    override suspend fun listBatches(includeArchived: Boolean): List<MeadBatch> {
        return service.listBatches(includeArchived).data
    }

    override suspend fun createBatch(request: MeadBatchCreateRequest): MeadBatch {
        return service.createBatch(request).data
    }

    override suspend fun getBatch(batchId: String): MeadBatch {
        return service.getBatch(batchId).data
    }

    override suspend fun updateBatch(batchId: String, request: MeadBatchUpdateRequest): MeadBatch {
        return service.updateBatch(batchId, request).data
    }

    override suspend fun archiveBatch(batchId: String): MeadBatch {
        return service.archiveBatch(batchId).data
    }

    override suspend fun replaceRecipeItems(
        batchId: String,
        request: MeadRecipeItemsReplaceRequest
    ): List<MeadRecipeItem> {
        return service.replaceRecipeItems(batchId, request).data
    }

    override suspend fun createRecipeItem(
        batchId: String,
        request: MeadRecipeItemCreateRequest
    ): MeadRecipeItem {
        return service.createRecipeItem(batchId, request).data
    }

    override suspend fun updateRecipeItem(
        itemId: String,
        request: MeadRecipeItemUpdateRequest
    ): MeadRecipeItem {
        return service.updateRecipeItem(itemId, request).data
    }

    override suspend fun deleteRecipeItem(itemId: String): MeadDeletedResult {
        return service.deleteRecipeItem(itemId).data
    }

    override suspend fun getTimeline(batchId: String): List<MeadTimelineEvent> {
        return service.getTimeline(batchId).data
    }

    override suspend fun addEvent(batchId: String, request: MeadEventCreateRequest): MeadTimelineEvent {
        return service.addEvent(batchId, request).data
    }

    override suspend fun addGravityReading(
        batchId: String,
        request: MeadGravityReadingCreateRequest
    ): MeadTimelineEvent {
        return service.addGravityReading(batchId, request).data
    }

    override suspend fun listTasks(batchId: String, status: String?): List<MeadTask> {
        return service.listTasks(batchId, status).data
    }

    override suspend fun createTask(batchId: String, request: MeadTaskCreateRequest): MeadTask {
        return service.createTask(batchId, request).data
    }

    override suspend fun completeTask(taskId: String, request: MeadTaskCompleteRequest): MeadTask {
        return service.completeTask(taskId, request).data
    }

    override suspend fun rescheduleTask(
        taskId: String,
        request: MeadTaskRescheduleRequest
    ): MeadTask {
        return service.rescheduleTask(taskId, request).data
    }

    override suspend fun cancelTask(taskId: String): MeadTask {
        return service.cancelTask(taskId).data
    }

    override fun userMessage(throwable: Throwable): String {
        return when (throwable) {
            is HttpException -> {
                val detail = runCatching {
                    throwable.response()
                        ?.errorBody()
                        ?.string()
                        ?.takeIf { it.isNotBlank() }
                        ?.let { gson.fromJson(it, MeadErrorResponse::class.java).detail }
                }.getOrNull()

                detail?.takeIf { it.isNotBlank() }
                    ?: when (throwable.code()) {
                        401 -> "Sign in again to use Mead."
                        403 -> "You do not have access to Mead."
                        404 -> "That Mead record was not found."
                        409 -> "That Mead update conflicts with the current state."
                        else -> "Mead request failed (${throwable.code()})"
                    }
            }

            is IOException -> throwable.message ?: "Unable to reach RemiHub"
            else -> throwable.message ?: "Unexpected Mead error"
        }
    }
}
