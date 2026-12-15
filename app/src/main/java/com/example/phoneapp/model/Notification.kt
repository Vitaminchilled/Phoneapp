package com.example.phoneapp.model

data class Notification(
    val notificationId: Int,
    val artistId: Int,
    val title: String,
    val message: String,
    val linkUrl: String?,
    val linkLabel: String?,
    val createdAt: String,
    var readStatus: Boolean = false,
    var delivered: Boolean = false,
    val artistName: String? = null,
    val groupName: String? = null,
    val inviteCode: String? = null,
)