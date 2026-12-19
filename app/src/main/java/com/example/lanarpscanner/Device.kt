package com.example.lanarpscanner

data class Device(
    val ip: String,
    val mac: String,
    val vendor: String,
    val hostname: String,
    val openPorts: List<Int>
)
