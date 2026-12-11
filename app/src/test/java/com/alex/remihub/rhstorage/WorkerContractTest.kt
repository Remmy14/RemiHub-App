package com.alex.remihub.rhstorage

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.junit.Assert.*
import org.junit.Test

class WorkerContractTest {
    @Test fun validatesWorkerTargets() {
        assertEquals(1, validWorkerCount("1"))
        assertEquals(16, validWorkerCount("16"))
        listOf("0", "17", "1.5", "-1", "01", "", "abc").forEach { assertNull(it, validWorkerCount(it)) }
    }

    @Test fun parsesObservedCountsSeparatelyFromRequestedTarget() {
        val json = """{"success":true,"data":{"configuration":{"default_workers":3,"effective_workers":5,"boost_workers":5,"boost_active":true,"server_now":"2026-12-11T00:00:00+00:00"},"monitoring_status":"available","counts":{"active":4,"busy":2,"idle":2,"retiring":0,"healthy":4,"unhealthy":0,"observed_gap":1},"workers":[{"worker_id":"w1","state":"copying","retiring":false,"heartbeat_age_seconds":2.0,"job_id":"j1","progress_percent":42.5}]}}"""
        val type = object : TypeToken<WorkerEnvelope<WorkerMonitoring>>() {}.type
        val parsed = (Gson().fromJson<WorkerEnvelope<WorkerMonitoring>>(json, type)).data
        assertEquals(5, parsed.configuration.effectiveWorkers)
        assertEquals(4, parsed.counts!!.active)
        assertEquals(1, parsed.counts!!.observedGap)
        assertEquals(42.5, parsed.workers.single().progressPercent!!, 0.01)
    }
}
