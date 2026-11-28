package com.alex.remihub.agent

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import java.lang.reflect.Type

private object BacklogResponseContract {
    fun root(json: JsonElement): JsonObject {
        val root = json.takeIf { it.isJsonObject }?.asJsonObject
            ?: throw JsonParseException("Backlog response must be an object")
        val success = root.get("success")
        if (success == null || !success.isJsonPrimitive || !success.asJsonPrimitive.isBoolean || !success.asBoolean) {
            throw JsonParseException("Backlog response is missing a successful status")
        }
        return root
    }

    fun objectField(root: JsonObject, field: String): JsonObject =
        root.get(field)?.takeIf { it.isJsonObject }?.asJsonObject
            ?: throw JsonParseException("Backlog response $field must be an object")

    fun string(root: JsonObject, field: String): String {
        val value = root.get(field)
        if (value == null || !value.isJsonPrimitive || !value.asJsonPrimitive.isString || value.asString.isBlank()) {
            throw JsonParseException("Backlog response $field must be a nonblank string")
        }
        return value.asString
    }

    fun integer(root: JsonObject, field: String): Int {
        val value = root.get(field)
        val number = value?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asString
        return number?.takeIf { it.matches(Regex("[0-9]+")) }?.toIntOrNull()
            ?: throw JsonParseException("Backlog response $field must be a nonnegative integer")
    }

    fun item(element: JsonElement) {
        val value = element.takeIf { it.isJsonObject }?.asJsonObject
            ?: throw JsonParseException("Backlog item must be an object")
        listOf("id", "title", "prompt", "priority", "created_by", "created_at", "updated_at")
            .forEach { string(value, it) }
        if (value.get("priority").asString !in BacklogPriority.values) {
            throw JsonParseException("Backlog priority is invalid")
        }
        listOf("sort_order", "promoted_card_id", "promoted_at").forEach { field ->
            if (!value.has(field)) throw JsonParseException("Backlog response $field is missing")
        }
    }
}

class AgentBacklogListResponseAdapter : JsonDeserializer<AgentBacklogListResponse> {
    override fun deserialize(json: JsonElement, typeOfT: Type, context: JsonDeserializationContext): AgentBacklogListResponse {
        val root = BacklogResponseContract.root(json)
        val revision = BacklogResponseContract.integer(root, "revision")
        val data = root.get("data")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: throw JsonParseException("Backlog list data must be an array")
        val items = data.map {
            BacklogResponseContract.item(it)
            context.deserialize<AgentBacklogItem>(it, AgentBacklogItem::class.java)
        }
        return AgentBacklogListResponse(true, items, revision)
    }
}

class AgentBacklogItemResponseAdapter : JsonDeserializer<AgentBacklogItemResponse> {
    override fun deserialize(json: JsonElement, typeOfT: Type, context: JsonDeserializationContext): AgentBacklogItemResponse {
        val data = BacklogResponseContract.root(json).get("data")
            ?: throw JsonParseException("Backlog item data is missing")
        BacklogResponseContract.item(data)
        return AgentBacklogItemResponse(true, context.deserialize(data, AgentBacklogItem::class.java))
    }
}

class AgentBacklogOrderResponseAdapter : JsonDeserializer<AgentBacklogOrderResponse> {
    override fun deserialize(json: JsonElement, typeOfT: Type, context: JsonDeserializationContext): AgentBacklogOrderResponse {
        val root = BacklogResponseContract.root(json)
        return AgentBacklogOrderResponse(true, BacklogResponseContract.integer(root, "revision"))
    }
}

class AgentBacklogPromotionResponseAdapter : JsonDeserializer<AgentBacklogPromotionResponse> {
    override fun deserialize(json: JsonElement, typeOfT: Type, context: JsonDeserializationContext): AgentBacklogPromotionResponse {
        val data = BacklogResponseContract.objectField(BacklogResponseContract.root(json), "data")
        BacklogResponseContract.string(data, "backlog_item_id")
        BacklogResponseContract.string(data, "card_id")
        return AgentBacklogPromotionResponse(true, context.deserialize(data, AgentBacklogPromotion::class.java))
    }
}
