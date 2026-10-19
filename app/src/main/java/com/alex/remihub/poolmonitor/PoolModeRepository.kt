package com.alex.remihub.poolmonitor

import com.alex.remihub.common.RetrofitClient

class PoolModeRepository(
    private val service: PoolMonitorService = RetrofitClient.poolMonitorService
) {
    suspend fun getMode(): Boolean = requireMode(service.getMode())

    suspend fun setMode(summerMode: Boolean): Boolean = requireMode(service.setMode(summerMode))

    private fun requireMode(response: PoolModeResponse): Boolean {
        if (!response.success) throw IllegalStateException("Pool mode request failed")
        return response.data?.summerMode
            ?: throw IllegalStateException("Pool mode response was empty")
    }
}
