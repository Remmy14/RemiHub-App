package com.alex.remihub.finance

import com.alex.remihub.Screen
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ManualAccountsTest {
    private val gson = Gson()
    private val today = LocalDate.of(2026, 10, 19)

    @Test
    fun decodesBackendEnvelopesAndSerializesCreate() {
        val json = """{"success":true,"data":[${accountJson()}]}"""
        val list = gson.fromJson(json, ManualAccountListResponse::class.java)
        val single = gson.fromJson(
            """{"success":true,"data":${accountJson()}}""", ManualAccountResponse::class.java
        )
        assertTrue(list.success)
        assertEquals("12345.67", list.data.single().currentBalance)
        assertEquals("retirement", single.data.assetCategory)
        assertEquals("2026-10-19", single.data.asOfDate)
        val create = gson.toJson(ManualAccountDraft(
            name = "Voya / ADP TotalSource", currentBalance = "12345.67", asOfDate = "2026-10-19"
        ).createRequest())
        assertTrue(create.contains("\"current_balance\":\"12345.67\""))
        assertTrue(create.contains("\"asset_category\":\"retirement\""))
        assertFalse(create.contains("\"active\""))
        assertFalse(create.contains("\"valuation_key\""))
    }

    @Test
    fun validatesBalanceDateCategoryAndName() {
        val valid = ManualAccountDraft(name = "Voya", currentBalance = "0.01", asOfDate = "2026-10-19")
        assertTrue(valid.errors(today).isEmpty())
        for (value in listOf("-1", "NaN", "1.234", "1.", "")) {
            assertTrue(value, valid.copy(currentBalance = value).errors(today).containsKey("currentBalance"))
        }
        assertTrue(valid.copy(asOfDate = "2026-10-20").errors(today).containsKey("asOfDate"))
        assertTrue(valid.copy(name = " Voya").errors(today).containsKey("name"))
        assertTrue(valid.copy(classification = "liability").errors(today).containsKey("assetCategory"))
        assertTrue(valid.copy(notes = "x".repeat(2001)).errors(today).containsKey("notes"))
        assertTrue(valid.copy(classification = "liability", assetCategory = "liability").errors(today).isEmpty())
    }

    @Test
    fun patchChangesBalanceWithoutCreatingDuplicateAndCanClearNotes() {
        val original = account().copy(notes = "old")
        val patch = ManualAccountDraft.from(original).copy(
            currentBalance = "13000.00", notes = ""
        ).patch(original)
        assertEquals("13000.00", patch.get("current_balance").asString)
        assertTrue(patch.get("notes").isJsonNull)
        assertFalse(patch.has("name"))
        assertEquals(2, patch.size())
    }

    @Test
    fun createAndEditRefreshListAndRetainDraftAfterFailure() {
        val repository = RecordingRepository()
        val model = ManualAccountsViewModel(repository, CoroutineScope(Dispatchers.Unconfined))
        model.startCreate()
        model.editDraft { it.copy(name = "Voya", currentBalance = "12345.67") }
        var saved: ManualAccount? = null
        model.save(null) { saved = it }
        assertEquals(1, repository.creates)
        assertEquals(0, repository.updates)
        assertEquals("Voya", saved?.name)
        assertEquals(1, model.state.value.accounts.size)
        assertTrue(repository.listCalls > 0)

        model.startEdit("account-1")
        model.editDraft { it.copy(currentBalance = "13000.00") }
        repository.failUpdate = true
        model.save("account-1") { saved = it }
        assertEquals("13000.00", model.state.value.draft.currentBalance)
        assertTrue(model.state.value.error != null)
        repository.failUpdate = false
        model.save("account-1") { saved = it }
        assertEquals(1, repository.creates)
        assertEquals(2, repository.updates)
        assertEquals("13000.00", saved?.currentBalance)
        assertEquals("13000.00", model.state.value.accounts.single().currentBalance)
    }

    @Test
    fun routesKeepAccountIdAndFinanceEntrySeparate() {
        assertEquals("finance/manual-accounts", Screen.ManualAccounts.route)
        assertEquals("finance/manual-accounts/new", Screen.ManualAccountCreate.route)
        assertEquals("finance/manual-accounts/account-1", Screen.ManualAccountDetail.routeFor("account-1"))
        assertEquals("finance/manual-accounts/account-1/edit", Screen.ManualAccountEdit.routeFor("account-1"))
    }

    private fun account() = ManualAccount(
        id = "account-1", name = "Voya", classification = "asset", assetCategory = "retirement",
        currentBalance = "12345.67", asOfDate = "2026-10-19", updatedAt = "2026-10-19T13:00:00+00:00",
        includeInNetWorth = true, notes = null, active = true
    )

    private fun accountJson() = """{
        "id":"account-1","name":"Voya","classification":"asset","asset_category":"retirement",
        "current_balance":"12345.67","as_of_date":"2026-10-19",
        "updated_at":"2026-10-19T13:00:00+00:00","include_in_net_worth":true,
        "notes":null,"active":true
    }""".trimIndent()

    private inner class RecordingRepository : ManualAccountsDataSource {
        var record = account()
        var creates = 0
        var updates = 0
        var listCalls = 0
        var failUpdate = false

        override suspend fun list(): List<ManualAccount> {
            listCalls++
            return if (creates > 0) listOf(record) else emptyList()
        }
        override suspend fun get(id: String) = record
        override suspend fun create(request: ManualAccountCreateRequest): ManualAccount {
            creates++
            record = record.copy(name = request.name, currentBalance = request.currentBalance)
            return record
        }
        override suspend fun update(id: String, request: JsonObject): ManualAccount {
            updates++
            if (failUpdate) throw IllegalStateException("Try again")
            record = record.copy(currentBalance = request.get("current_balance").asString)
            return record
        }
        override fun message(error: Throwable) = error.message ?: "Error"
    }
}
