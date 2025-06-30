package com.alex.remihub.race

import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Body

data class Driver(
    val number: String,
    val name: String,
    val starting_position: Int,
    val takenBy: String? = null,
    val car_image_url: String,
)

data class CreatePoolRequest(val name: String, val participantCount: Int)
data class CreatePoolResponse(val success: Boolean, val id: Int, val name: String)
data class PoolSummary(val id: Int, val name: String, val participantCount: Int)

interface PoolService {
    @POST("/race/createPool")
    suspend fun createPool(@Body body: CreatePoolRequest): CreatePoolResponse

    @GET("/race/getPools")
    suspend fun getPools(): List<PoolSummary>
}

// The API returns: Map<String, List<Driver>>
typealias PoolResponse = Map<String, List<Driver>>
