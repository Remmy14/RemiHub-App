package com.alex.remihub.rhstorage

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Body
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.DELETE

data class DriftSummary(
    @SerializedName("total")
    val total: Int = 0,
    @SerializedName("needs_repair")
    val needsRepair: Int = 0,
    @SerializedName("repairing")
    val repairing: Int = 0,
    @SerializedName("blocked")
    val blocked: Int = 0
)

data class JobSummary(
    @SerializedName("total")
    val total: Int = 0,
    @SerializedName("queued")
    val queued: Int = 0,
    @SerializedName("running")
    val running: Int = 0,
    @SerializedName("succeeded")
    val succeeded: Int = 0,
    @SerializedName("failed")
    val failed: Int = 0
)

data class BranchSummary(
    @SerializedName("pool_id")
    val poolId: String = "",
    @SerializedName("path")
    val path: String = "",
    @SerializedName("online")
    val online: Boolean = false,
    @SerializedName("total_gb")
    val totalGb: Double? = null,
    @SerializedName("used_gb")
    val usedGb: Double? = null,
    @SerializedName("free_gb")
    val freeGb: Double? = null,
    @SerializedName("used_percent")
    val usedPercent: Double? = null,
    @SerializedName("last_selected_at")
    val lastSelectedAt: String? = null,
    @SerializedName("updated_at")
    val updatedAt: String? = null
)

data class PoolStatus(
    @SerializedName("pool_id")
    val poolId: String = "",
    @SerializedName("name")
    val name: String = "",
    @SerializedName("mountpoint")
    val mountpoint: String = "",
    @SerializedName("replication")
    val replication: Int = 0,
    @SerializedName("min_free_gb")
    val minFreeGb: Double? = null,
    @SerializedName("branch_count")
    val branchCount: Int = 0,
    @SerializedName("online_branch_count")
    val onlineBranchCount: Int = 0,
    @SerializedName("total_gb")
    val totalGb: Double? = null,
    @SerializedName("used_gb")
    val usedGb: Double? = null,
    @SerializedName("free_gb")
    val freeGb: Double? = null,
    @SerializedName("used_percent")
    val usedPercent: Double? = null,
    @SerializedName("drift")
    val drift: DriftSummary = DriftSummary(),
    @SerializedName("jobs")
    val jobs: JobSummary = JobSummary(),
    @SerializedName("branches")
    val branches: List<BranchSummary> = emptyList()
)

data class RecentJob(
    @SerializedName("job_id")
    val jobId: String = "",
    @SerializedName("pool_id")
    val poolId: String = "",
    @SerializedName("type")
    val type: String = "",
    @SerializedName("status")
    val status: String = "",
    @SerializedName("rel_path")
    val relPath: String? = null,
    @SerializedName("attempts")
    val attempts: Int = 0,
    @SerializedName("error")
    val error: String? = null,
    @SerializedName("created_at")
    val createdAt: String? = null,
    @SerializedName("updated_at")
    val updatedAt: String? = null,
    @SerializedName("started_at")
    val startedAt: String? = null,
    @SerializedName("finished_at")
    val finishedAt: String? = null
)

data class ServiceStatus(
    @SerializedName("available")
    val available: Boolean = false,
    @SerializedName("service_name")
    val serviceName: String = "",
    @SerializedName("active")
    val active: Boolean = false,
    @SerializedName("active_state")
    val activeState: String = "",
    @SerializedName("sub_state")
    val subState: String = "",
    @SerializedName("load_state")
    val loadState: String = "",
    @SerializedName("unit_file_state")
    val unitFileState: String = "",
    @SerializedName("pid")
    val pid: Long? = null,
    @SerializedName("active_since")
    val activeSince: String? = null,
    @SerializedName("error")
    val error: String? = null
)

data class RhStorageStatusResponse(
    @SerializedName("success")
    val success: Boolean = false,
    @SerializedName("updated_at")
    val updatedAt: String? = null,
    @SerializedName("service")
    val service: ServiceStatus? = null,
    @SerializedName("pools")
    val pools: List<PoolStatus> = emptyList(),
    @SerializedName("recent_jobs")
    val recentJobs: List<RecentJob> = emptyList()
)

interface RhStorageService {
    @GET("/rh-storage/status")
    suspend fun getStatus(): RhStorageStatusResponse

    @GET("rh-storage/workers/config") suspend fun workerConfig(): WorkerEnvelope<WorkerConfiguration>
    @GET("rh-storage/workers") suspend fun workers(): WorkerEnvelope<WorkerMonitoring>
    @PATCH("rh-storage/workers/config") suspend fun setWorkers(@Body request: DefaultWorkersUpdate): WorkerEnvelope<WorkerConfiguration>
    @POST("rh-storage/workers/boost") suspend fun boostWorkers(@Body request: WorkerBoostRequest): WorkerEnvelope<WorkerConfiguration>
    @DELETE("rh-storage/workers/boost") suspend fun clearBoost(): WorkerEnvelope<WorkerConfiguration>
}
