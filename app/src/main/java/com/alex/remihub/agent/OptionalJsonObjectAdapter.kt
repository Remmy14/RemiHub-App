package com.alex.remihub.agent

import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.TypeAdapter
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter
import com.google.gson.JsonParser

/** Only fields whose API contract permits an object or null use this adapter. */
class OptionalJsonObjectAdapter : TypeAdapter<JsonObject>() {
    override fun read(reader: JsonReader): JsonObject? {
        if (reader.peek() == JsonToken.NULL) {
            reader.nextNull()
            return null
        }
        val element = JsonParser.parseReader(reader)
        if (!element.isJsonObject) throw JsonParseException("Expected an object or null at ${reader.path}")
        return element.asJsonObject
    }

    override fun write(writer: JsonWriter, value: JsonObject?) {
        if (value == null) writer.nullValue() else writer.jsonValue(value.toString())
    }
}
