package com.alex.remihub.rhstorage

import com.google.gson.annotations.SerializedName

data class WorkerEnvelope<T>(val success: Boolean, val data: T)
data class DefaultWorkersUpdate(@SerializedName("default_workers") val defaultWorkers: Int)
data class WorkerBoostRequest(val workers: Int, @SerializedName("duration_minutes") val durationMinutes: Int)

internal fun validWorkerCount(text: String): Int? =
    text.toIntOrNull()?.takeIf { it in 1..16 && text.trim() == it.toString() }

data class WorkerConfiguration(
    @SerializedName("default_workers") val defaultWorkers: Int,
    @SerializedName("boost_workers") val boostWorkers: Int?,
    @SerializedName("boost_until") val boostUntil: String?,
    @SerializedName("boost_active") val boostActive: Boolean,
    @SerializedName("effective_workers") val effectiveWorkers: Int,
    @SerializedName("updated_at") val updatedAt: String?,
    @SerializedName("server_now") val serverNow: String
)

data class WorkerCounts(
    val active: Int, val busy: Int, val idle: Int, val retiring: Int,
    val healthy: Int, val unhealthy: Int,
    @SerializedName("observed_gap") val observedGap: Int
)

data class WorkerMonitoring(
    val configuration: WorkerConfiguration,
    @SerializedName("monitoring_status") val monitoringStatus: String,
    @SerializedName("observed_daemon_pid") val observedDaemonPid: Int?,
    @SerializedName("observed_hostname") val observedHostname: String?,
    @SerializedName("observed_at") val observedAt: String?,
    val counts: WorkerCounts?,
    val workers: List<StorageWorker>
)

data class StorageWorker(
    @SerializedName("worker_id") val workerId: String,
    val hostname: String?, val pid: Int?, val state: String, val retiring: Boolean,
    @SerializedName("last_seen_at") val lastSeenAt: String?,
    @SerializedName("heartbeat_age_seconds") val heartbeatAgeSeconds: Double?,
    @SerializedName("last_error") val lastError: String?,
    @SerializedName("pool_id") val poolId: String?,
    @SerializedName("job_id") val jobId: String?,
    @SerializedName("job_type") val jobType: String?,
    @SerializedName("rel_path") val relPath: String?,
    @SerializedName("pool_name") val poolName: String?,
    @SerializedName("pool_mountpoint") val poolMountpoint: String?,
    @SerializedName("source_branch_id") val sourceBranchId: String?,
    @SerializedName("source_branch_path") val sourceBranchPath: String?,
    @SerializedName("source_branch_registered_path") val sourceBranchRegisteredPath: String?,
    @SerializedName("target_branch_id") val targetBranchId: String?,
    @SerializedName("target_branch_path") val targetBranchPath: String?,
    @SerializedName("target_branch_registered_path") val targetBranchRegisteredPath: String?,
    @SerializedName("bytes_copied") val bytesCopied: Long?,
    @SerializedName("total_bytes") val totalBytes: Long?,
    @SerializedName("progress_percent") val progressPercent: Double?,
    @SerializedName("job_started_at") val jobStartedAt: String?,
    @SerializedName("job_elapsed_seconds") val jobElapsedSeconds: Double?,
    @SerializedName("last_progress_at") val lastProgressAt: String?,
    @SerializedName("last_progress_age_seconds") val lastProgressAgeSeconds: Double?
)
