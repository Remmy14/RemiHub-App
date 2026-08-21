package com.alex.remihub.mead

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface MeadService {
    @GET("mead/batches")
    suspend fun listBatches(
        @Query("include_archived") includeArchived: Boolean = false
    ): MeadResponse<List<MeadBatch>>

    @POST("mead/batches")
    suspend fun createBatch(
        @Body request: MeadBatchCreateRequest
    ): MeadResponse<MeadBatch>

    @GET("mead/batches/{batch_id}")
    suspend fun getBatch(
        @Path("batch_id") batchId: String
    ): MeadResponse<MeadBatch>

    @PATCH("mead/batches/{batch_id}")
    suspend fun updateBatch(
        @Path("batch_id") batchId: String,
        @Body request: MeadBatchUpdateRequest
    ): MeadResponse<MeadBatch>

    @POST("mead/batches/{batch_id}/archive")
    suspend fun archiveBatch(
        @Path("batch_id") batchId: String
    ): MeadResponse<MeadBatch>

    @PUT("mead/batches/{batch_id}/recipe-items")
    suspend fun replaceRecipeItems(
        @Path("batch_id") batchId: String,
        @Body request: MeadRecipeItemsReplaceRequest
    ): MeadResponse<List<MeadRecipeItem>>

    @POST("mead/batches/{batch_id}/recipe-items")
    suspend fun createRecipeItem(
        @Path("batch_id") batchId: String,
        @Body request: MeadRecipeItemCreateRequest
    ): MeadResponse<MeadRecipeItem>

    @PATCH("mead/recipe-items/{item_id}")
    suspend fun updateRecipeItem(
        @Path("item_id") itemId: String,
        @Body request: MeadRecipeItemUpdateRequest
    ): MeadResponse<MeadRecipeItem>

    @DELETE("mead/recipe-items/{item_id}")
    suspend fun deleteRecipeItem(
        @Path("item_id") itemId: String
    ): MeadResponse<MeadDeletedResult>

    @GET("mead/batches/{batch_id}/timeline")
    suspend fun getTimeline(
        @Path("batch_id") batchId: String
    ): MeadResponse<List<MeadTimelineEvent>>

    @POST("mead/batches/{batch_id}/events")
    suspend fun addEvent(
        @Path("batch_id") batchId: String,
        @Body request: MeadEventCreateRequest
    ): MeadResponse<MeadTimelineEvent>

    @POST("mead/batches/{batch_id}/gravity-readings")
    suspend fun addGravityReading(
        @Path("batch_id") batchId: String,
        @Body request: MeadGravityReadingCreateRequest
    ): MeadResponse<MeadTimelineEvent>

    @GET("mead/batches/{batch_id}/tasks")
    suspend fun listTasks(
        @Path("batch_id") batchId: String,
        @Query("status") status: String? = null
    ): MeadResponse<List<MeadTask>>

    @POST("mead/batches/{batch_id}/tasks")
    suspend fun createTask(
        @Path("batch_id") batchId: String,
        @Body request: MeadTaskCreateRequest
    ): MeadResponse<MeadTask>

    @POST("mead/tasks/{task_id}/complete")
    suspend fun completeTask(
        @Path("task_id") taskId: String,
        @Body request: MeadTaskCompleteRequest = MeadTaskCompleteRequest()
    ): MeadResponse<MeadTask>

    @POST("mead/tasks/{task_id}/reschedule")
    suspend fun rescheduleTask(
        @Path("task_id") taskId: String,
        @Body request: MeadTaskRescheduleRequest
    ): MeadResponse<MeadTask>

    @POST("mead/tasks/{task_id}/cancel")
    suspend fun cancelTask(
        @Path("task_id") taskId: String
    ): MeadResponse<MeadTask>
}
