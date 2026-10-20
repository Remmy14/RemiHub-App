package com.alex.remihub.finance

import com.alex.remihub.common.RetrofitClient
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import retrofit2.HttpException
import java.io.IOException

interface ManualAccountsDataSource {
    suspend fun list(): List<ManualAccount>
    suspend fun get(id: String): ManualAccount
    suspend fun create(request: ManualAccountCreateRequest): ManualAccount
    suspend fun update(id: String, request: JsonObject): ManualAccount
    fun message(error: Throwable): String
}

class ManualAccountsRepository(
    private val service: FinanceService = RetrofitClient.financeService
) : ManualAccountsDataSource {
    override suspend fun list(): List<ManualAccount> = service.getManualAccounts(true).let {
        require(it.success) { "Unable to load manual accounts." }
        it.data
    }

    override suspend fun get(id: String): ManualAccount = service.getManualAccount(id).let {
        require(it.success) { "Unable to load the account." }
        it.data
    }

    override suspend fun create(request: ManualAccountCreateRequest): ManualAccount =
        service.createManualAccount(request).let {
            require(it.success) { "Unable to create the account." }
            it.data
        }

    override suspend fun update(id: String, request: JsonObject): ManualAccount =
        service.updateManualAccount(id, request).let {
            require(it.success) { "Unable to update the account." }
            it.data
        }

    override fun message(error: Throwable): String {
        if (error is HttpException) {
            val detail = runCatching {
                val body = error.response()?.errorBody()?.string() ?: return@runCatching null
                val value = JsonParser.parseString(body).asJsonObject.get("detail")
                when {
                    value == null -> null
                    value.isJsonPrimitive -> value.asString
                    value.isJsonArray -> value.asJsonArray.firstOrNull()
                        ?.asJsonObject?.get("msg")?.asString
                    else -> null
                }
            }.getOrNull()?.takeIf { it.isNotBlank() }?.take(240)
            return detail ?: when (error.code()) {
                401 -> "Sign in again to manage manual accounts."
                403 -> "Administrator access is required."
                404 -> "This account could not be found."
                409 -> "This account conflicts with an existing or protected account."
                422 -> "Check the account details and try again."
                else -> "Manual accounts request failed (${error.code()})."
            }
        }
        return when (error) {
            is IOException -> "Unable to reach RemiHub. Check your connection and try again."
            else -> error.message ?: "Unable to complete the request."
        }
    }
}
