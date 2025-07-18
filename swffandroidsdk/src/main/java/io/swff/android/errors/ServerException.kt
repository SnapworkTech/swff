package io.swff.android.errors

class ServerException(statusCode: Int) : Exception("Swff responded with $statusCode")
