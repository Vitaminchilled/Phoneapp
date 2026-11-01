package com.example.phoneapp.model

data class FanProfile(
    val fanId: Int,
    val displayName: String,
    val esp32MacAddress: String?,
    val bluetoothName: String?
)