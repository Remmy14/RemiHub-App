package com.alex.remihub.agent

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import java.lang.reflect.Type

/** Check required wire fields before Kotlin constructor defaults can hide an omitted value. */
private object AgentResponseContract {
    fun envelope(json: JsonElement, list: Boolean): JsonElement {
        val root = json.takeIf { it.isJsonObject }?.asJsonObject
            ?: throw JsonParseException("Agent response must be an object")
        val success = root.get("success")
        if (success == null || !success.isJsonPrimitive || !success.asJsonPrimitive.isBoolean || !success.asBoolean) {
            throw JsonParseException("Agent response is missing a successful status")
        }
        val data = root.get("data") ?: throw JsonParseException("Agent response is missing data")
        if (list && !data.isJsonArray || !list && !data.isJsonObject) {
            throw JsonParseException("Agent response data has the wrong type")
        }
        return data
    }

    fun card(element: JsonElement, path: String) {
        val card = element.takeIf { it.isJsonObject }?.asJsonObject
            ?: throw JsonParseException("$path must be an object")
        listOf("id", "title", "description", "status", "repository_scope", "base_branch",
            "created_by", "created_at", "updated_at").forEach { requiredString(card, it, path) }
        requiredInteger(card, "revision", path)
        val latestRun = card.get("latest_run")
        if (latestRun != null && !latestRun.isJsonNull) {
            val run = latestRun.takeIf { it.isJsonObject }?.asJsonObject
                ?: throw JsonParseException("$path.latest_run must be an object or null")
            listOf("id", "phase", "status", "created_at", "updated_at")
                .forEach { requiredString(run, it, "$path.latest_run") }
            listOf("card_revision", "attempt_count")
                .forEach { requiredInteger(run, it, "$path.latest_run") }
        }
    }

    private fun requiredString(value: JsonObject, name: String, path: String) {
        val field = value.get(name)
        if (field == null || !field.isJsonPrimitive || !field.asJsonPrimitive.isString) {
            throw JsonParseException("$path.$name is missing or is not a string")
        }
    }

    private fun requiredInteger(value: JsonObject, name: String, path: String) {
        val field = value.get(name)
        if (field == null || !field.isJsonPrimitive || !field.asJsonPrimitive.isNumber ||
            !field.asString.matches(Regex("-?[0-9]+"))) {
            throw JsonParseException("$path.$name is missing or is not an integer")
        }
    }
}

class AgentCardListResponseAdapter : JsonDeserializer<AgentCardListResponse> {
    override fun deserialize(json: JsonElement, typeOfT: Type, context: JsonDeserializationContext): AgentCardListResponse {
        val data = AgentResponseContract.envelope(json, list = true).asJsonArray
        val cards = data.mapIndexed { index, value ->
            AgentResponseContract.card(value, "data[$index]")
            context.deserialize<AgentCardSummary>(value, AgentCardSummary::class.java)
        }
        return AgentCardListResponse(success = true, data = cards)
    }
}

class AgentCardResponseAdapter : JsonDeserializer<AgentCardResponse> {
    override fun deserialize(json: JsonElement, typeOfT: Type, context: JsonDeserializationContext): AgentCardResponse {
        val data = AgentResponseContract.envelope(json, list = false)
        AgentResponseContract.card(data, "data")
        return AgentCardResponse(success = true,
            data = context.deserialize<AgentCardDetail>(data, AgentCardDetail::class.java))
    }
}
