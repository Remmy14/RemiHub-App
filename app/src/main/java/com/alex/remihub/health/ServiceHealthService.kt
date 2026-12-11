package com.alex.remihub.health

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET

data class HealthSnapshot(
    val success: Boolean,
    @SerializedName("checked_at") val checkedAt: String,
    val overall: String,
    val components: List<HealthComponent>
)

data class HealthComponent(
    val id: String,
    val name: String,
    val group: String,
    val kind: String,
    val status: String,
    val message: String,
    val required: Boolean,
    val unit: String?,
    @SerializedName("expected_mode") val expectedMode: String?,
    val systemd: HealthSystemd?,
    val dependencies: List<HealthDependency> = emptyList(),
    @SerializedName("checked_at") val checkedAt: String
)

data class HealthDependency(
    val id: String,
    val name: String,
    val kind: String,
    val status: String,
    val message: String,
    val path: String?,
    val expected: String?,
    val observed: String?
)

data class HealthSystemd(
    val unit: String,
    val available: Boolean,
    @SerializedName("load_state") val loadState: String?,
    @SerializedName("active_state") val activeState: String?,
    @SerializedName("sub_state") val subState: String?,
    @SerializedName("unit_file_state") val unitFileState: String?,
    val type: String?,
    val result: String?,
    @SerializedName("exec_main_code") val execMainCode: String?,
    @SerializedName("exec_main_status") val execMainStatus: String?,
    @SerializedName("main_pid") val mainPid: Int?,
    @SerializedName("n_restarts") val restarts: Int?,
    @SerializedName("active_enter_timestamp") val activeEnterTimestamp: String?,
    @SerializedName("inactive_enter_timestamp") val inactiveEnterTimestamp: String?,
    @SerializedName("state_change_timestamp") val stateChangeTimestamp: String?
)

interface ServiceHealthService {
    @GET("health/services")
    suspend fun snapshot(): HealthSnapshot
}
